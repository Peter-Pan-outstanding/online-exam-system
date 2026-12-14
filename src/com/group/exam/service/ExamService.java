package com.group.exam.service;

import com.group.exam.common.BizException;
import com.group.exam.common.Constants;
import com.group.exam.dao.DaoFactory;
import com.group.exam.dao.AnswerRecordDao;
import com.group.exam.dao.ExamSessionDao;
import com.group.exam.entity.AnswerRecord;
import com.group.exam.entity.ExamSession;
import com.group.exam.entity.MultipleChoiceQuestion;
import com.group.exam.entity.PaperItem;
import com.group.exam.entity.Question;
import com.group.exam.entity.SingleChoiceQuestion;
import com.group.exam.entity.User;
import com.group.exam.service.grading.GradingContext;

import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 考试服务：开始考试、交卷判分、超时自动收卷。
 *
 * <p>多线程技术的落实：</p>
 * <ol>
 *   <li>判分阶段使用固定线程池并行判分（Executors + Future）；</li>
 *   <li>考试开始时用调度线程池注册超时自动收卷任务（ScheduledExecutorService）；</li>
 *   <li>成绩写库使用 synchronized 保证并发场景下的数据一致。</li>
 * </ol>
 */
public class ExamService {

    private static final GradingContext GRADING_CONTEXT = new GradingContext();
    private static final ScheduledExecutorService WATCHDOG =
            Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "exam-watchdog");
                t.setDaemon(true);
                return t;
            });

    private final ExamSessionDao sessionDao = DaoFactory.examSessionDao();
    private final AnswerRecordDao answerRecordDao = DaoFactory.answerRecordDao();
    private final PaperService paperService = new PaperService();

    /**
     * 一场考试的运行时上下文：会话、题目、是否已超时。
     */
    public static class ExamContext {
        public ExamSession session;
        public List<PaperItem> items;
        public String paperName;
        public int durationMinutes;
        /** 题目 ID -> 选项乱序置换（启用乱序时为选择题生成，未启用为 null） */
        public Map<Integer, int[]> optionPermutation;
        /** volatile 保证超时标志对考试线程可见 */
        public volatile boolean timeout = false;
        private ScheduledFuture<?> timeoutTask;

        public void stopTimer() {
            timeoutTask.cancel(false);
        }
    }

    /**
     * 交卷结果：总分、是否及格、是否超时、答题明细。
     */
    public static class SubmitResult {
        public double totalScore;
        public boolean passed;
        public boolean timeout;
        public List<AnswerRecord> records;
    }

    /**
     * 开始考试：校验试卷已发布、无未完成会话、未超过最大考试次数，创建会话并注册超时监视器。
     * 若试卷启用乱序，会对题目顺序与选择题选项顺序按本次考试打乱（每个学生一套顺序）。
     */
    public ExamContext startExam(User student, int paperId) {
        PaperService.PaperDetail detail = paperService.detail(paperId);
        if (!Constants.PAPER_PUBLISHED.equals(detail.getPaper().getStatus())) {
            throw new BizException("该试卷尚未发布，不能参加考试");
        }
        if (detail.getItems().isEmpty()) {
            throw new BizException("该试卷没有题目，请联系教师处理");
        }
        try {
            ExamSession active = sessionDao.findActiveByStudentAndPaper(student.getUserId(), paperId);
            if (active != null) {
                throw new BizException("您有一场未完成的考试（会话编号 " + active.getSessionId()
                        + "），请先完成它");
            }
            int finished = sessionDao.countFinishedByStudentAndPaper(student.getUserId(), paperId);
            int maxAttempts = detail.getPaper().getMaxAttempts();
            if (finished >= maxAttempts) {
                throw new BizException("您已参加该试卷 " + finished + " 次考试，达到最大考试次数 "
                        + maxAttempts + " 次，不能再次参加");
            }
            ExamSession session = new ExamSession();
            session.setPaperId(paperId);
            session.setStudentId(student.getUserId());
            Timestamp now = new Timestamp(System.currentTimeMillis());
            session.setStartTime(now.toString());
            session.setEndTime(new Timestamp(now.getTime()
                    + detail.getPaper().getDurationMinutes() * 60L * 1000L).toString());
            session.setStatus(Constants.SESSION_IN_PROGRESS);
            int sessionId = sessionDao.insert(session);
            session.setSessionId(sessionId);

            ExamContext ctx = new ExamContext();
            ctx.session = session;
            ctx.items = detail.getItems();
            ctx.paperName = detail.getPaper().getPaperName();
            ctx.durationMinutes = detail.getPaper().getDurationMinutes();

            // 乱序：打乱题目顺序，并为选择题生成选项置换（学生作答时按打乱后的字母展示）
            if (detail.getPaper().getShuffle() == 1) {
                Collections.shuffle(ctx.items);
                ctx.optionPermutation = new HashMap<Integer, int[]>();
                for (PaperItem item : ctx.items) {
                    Question q = item.getQuestion();
                    if (q instanceof SingleChoiceQuestion || q instanceof MultipleChoiceQuestion) {
                        ctx.optionPermutation.put(q.getQuestionId(), randomPermutation());
                    }
                }
            }

            long delayMillis = Timestamp.valueOf(session.getEndTime()).getTime() - System.currentTimeMillis();
            ctx.timeoutTask = WATCHDOG.schedule(() -> {
                ctx.timeout = true;
                System.out.println("\n【系统提示】考试时间到，将自动收卷。");
            }, delayMillis, TimeUnit.MILLISECONDS);
            return ctx;
        } catch (SQLException e) {
            throw new BizException("创建考试会话失败：" + e.getMessage(), e);
        }
    }

    /** 生成 0-3 的一个随机置换 */
    private int[] randomPermutation() {
        List<Integer> list = new ArrayList<Integer>();
        list.add(0);
        list.add(1);
        list.add(2);
        list.add(3);
        Collections.shuffle(list);
        int[] perm = new int[4];
        for (int i = 0; i < 4; i++) {
            perm[i] = list.get(i);
        }
        return perm;
    }

    /**
     * 交卷：并行判分 -> 汇总成绩 -> 事务化写入答题明细与成绩。
     *
     * @param sessionId 会话编号
     * @param answers   题目ID -> 学生答案
     * @param timeout   是否超时交卷
     */
    public SubmitResult submitExam(int sessionId, Map<Integer, String> answers, boolean timeout) {
        try {
            ExamSession session = sessionDao.findById(sessionId);
            if (session == null) {
                throw new BizException("考试会话不存在");
            }
            if (!Constants.SESSION_IN_PROGRESS.equals(session.getStatus())) {
                throw new BizException("该考试已交卷，不能重复提交");
            }
            List<PaperItem> items = paperService.detail(session.getPaperId()).getItems();

            // 并行判分：固定线程池 + Future
            ExecutorService pool = Executors.newFixedThreadPool(
                    Math.max(1, Math.min(4, items.size())));
            List<Future<AnswerRecord>> futures = new ArrayList<Future<AnswerRecord>>();
            for (final PaperItem item : items) {
                futures.add(pool.submit(() -> {
                    int questionId = item.getQuestion().getQuestionId();
                    String userAnswer = answers.get(questionId) == null ? "" : answers.get(questionId);
                    double gained = GRADING_CONTEXT.grade(item.getQuestion(), userAnswer);
                    AnswerRecord record = new AnswerRecord();
                    record.setSessionId(sessionId);
                    record.setQuestionId(questionId);
                    record.setUserAnswer(userAnswer);
                    record.setCorrect(gained > 0 ? 1 : 0);
                    record.setScore(gained > 0 ? item.getPaperQuestion().getScore() : 0);
                    return record;
                }));
            }
            pool.shutdown();

            double total = 0;
            List<AnswerRecord> records = new ArrayList<AnswerRecord>();
            for (Future<AnswerRecord> future : futures) {
                try {
                    AnswerRecord record = future.get();
                    total += record.getScore();
                    records.add(record);
                } catch (Exception e) {
                    throw new BizException("判分过程出现异常", e);
                }
            }

            // 同步写库：synchronized 保证并发交卷时成绩计算与写入一致
            int passed = 0;
            synchronized (ExamService.class) {
                answerRecordDao.batchInsert(records);
                String status = timeout ? Constants.SESSION_TIMEOUT : Constants.SESSION_SUBMITTED;
                String submitTime = new Timestamp(System.currentTimeMillis()).toString();
                passed = total >= Constants.PASS_SCORE ? 1 : 0;
                sessionDao.updateSubmitResult(sessionId, status, total, passed, submitTime);
            }

            SubmitResult result = new SubmitResult();
            result.totalScore = total;
            result.passed = passed == 1;
            result.timeout = timeout;
            result.records = records;
            return result;
        } catch (SQLException e) {
            throw new BizException("交卷失败：" + e.getMessage(), e);
        }
    }

    /**
     * 查询某次考试的逐题判分结果（联表带出题干与正确答案）。
     */
    public List<AnswerRecord> answerRecords(int sessionId) {
        try {
            return answerRecordDao.findBySessionId(sessionId);
        } catch (SQLException e) {
            throw new BizException("查询答题明细失败：" + e.getMessage(), e);
        }
    }
}
