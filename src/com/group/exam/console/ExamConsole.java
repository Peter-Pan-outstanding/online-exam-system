package com.group.exam.console;

import com.group.exam.common.ConsoleKit;
import com.group.exam.entity.AnswerRecord;
import com.group.exam.entity.MultipleChoiceQuestion;
import com.group.exam.entity.PaperItem;
import com.group.exam.entity.Question;
import com.group.exam.entity.SingleChoiceQuestion;
import com.group.exam.entity.User;
import com.group.exam.service.ExamService;

import java.sql.Timestamp;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 在线考试控制台：逐题作答、答题卡总览、跳题修改、交卷二次确认、
 * 乱序题目/选项展示与答案映射、成绩单与解析展示。
 */
public final class ExamConsole {

    private static final ExamService EXAM_SERVICE = new ExamService();

    private ExamConsole() {
    }

    /**
     * 开始并完成一场考试。
     */
    public static void start(User student, int paperId) {
        ExamService.ExamContext ctx = EXAM_SERVICE.startExam(student, paperId);
        int sessionId = ctx.session.getSessionId();
        Timestamp endTime = Timestamp.valueOf(ctx.session.getEndTime());

        System.out.println("\n========== 考试开始 ==========");
        System.out.println("试卷：" + ctx.paperName + " | 共 " + ctx.items.size()
                + " 题 | 时长 " + ctx.durationMinutes + " 分钟");
        if (ctx.optionPermutation != null) {
            System.out.println("本场考试已启用乱序：题目顺序与选择题选项顺序均已打乱。");
        }
        System.out.println("会话编号：" + sessionId + "，请在结束时间前完成作答，超时将自动收卷。");
        System.out.println("作答提示：输入答案直接作答；输入 V 查看答题卡；输入 J 跳题修改；输入 S 交卷。");

        Map<Integer, String> answers = ctx.answers;
        int total = ctx.items.size();
        int current = 0;

        while (true) {
            if (ctx.timeout) {
                System.out.println("【系统】考试时间已到，停止作答，正在自动收卷……");
                break;
            }
            long remainingMillis = endTime.getTime() - System.currentTimeMillis();
            if (remainingMillis <= 0) {
                ctx.timeout = true;
                System.out.println("【系统】考试时间已到，停止作答，正在自动收卷……");
                break;
            }
            long remainingSeconds = remainingMillis / 1000;
            System.out.println("\n剩余时间：" + remainingSeconds / 60 + " 分 " + remainingSeconds % 60 + " 秒");

            PaperItem item = ctx.items.get(current);
            Question q = item.getQuestion();
            int[] perm = ctx.optionPermutation == null ? null : ctx.optionPermutation.get(q.getQuestionId());
            System.out.println("第 " + (current + 1) + " / " + total + " 题（"
                    + item.getPaperQuestion().getScore() + " 分）");
            printQuestion(q, perm);

            String input = readExamLine(ctx, "作答（或 V/J/S）：");
            if (input == null) {
                break;
            }
            if (input.isEmpty()) {
                // 空输入视为跳过本题（可稍后通过答题卡/跳题补充）
                answers.remove(q.getQuestionId());
                current = moveNext(ctx, answers, current, total);
                if (current < 0) {
                    return;
                }
                continue;
            }
            String cmd = input.toUpperCase();
            if ("V".equals(cmd)) {
                showAnswerSheet(ctx, answers);
                continue;
            }
            if ("J".equals(cmd)) {
                String target = readExamLine(ctx, "跳转到第几题（1-" + total + "）：");
                if (target == null) {
                    break;
                }
                try {
                    int number = Integer.parseInt(target);
                    if (number < 1 || number > total) {
                        throw new NumberFormatException();
                    }
                    current = number - 1;
                } catch (NumberFormatException e) {
                    System.out.println("【提示】请输入有效题号。");
                }
                continue;
            }
            if ("S".equals(cmd)) {
                showAnswerSheet(ctx, answers);
                if (confirmSubmit(ctx)) {
                    submitAndBreak(ctx, answers, sessionId);
                    return;
                }
                continue;
            }
            if (!q.isValidAnswer(input)) {
                System.out.println("【提示】答案格式不正确：" + q.answerTip());
                continue;
            }
            // 乱序时把打乱字母映射回原始答案字母后再保存
            answers.put(q.getQuestionId(), mapToOriginal(input, perm));
            current = moveNext(ctx, answers, current, total);
            if (current < 0) {
                return;
            }
        }

        submitAndBreak(ctx, answers, sessionId);
    }

    /**
     * 进入下一题；到达末尾时提示交卷或返回修改。
     *
     * @return 下一题下标；-1 表示已交卷退出
     */
    private static int moveNext(ExamService.ExamContext ctx, Map<Integer, String> answers,
                                int current, int total) {
        if (current + 1 < total) {
            return current + 1;
        }
        showAnswerSheet(ctx, answers);
        System.out.println("您已浏览完全部题目。");
        if (confirmSubmit(ctx)) {
            submitAndBreak(ctx, answers, ctx.session.getSessionId());
            return -1;
        }
        return firstUnanswered(ctx, answers);
    }

    /** 返回第一个未答题号；全部已答返回 0 */
    private static int firstUnanswered(ExamService.ExamContext ctx, Map<Integer, String> answers) {
        for (int i = 0; i < ctx.items.size(); i++) {
            int qid = ctx.items.get(i).getQuestion().getQuestionId();
            String ans = answers.get(qid);
            if (ans == null || ans.isEmpty()) {
                return i;
            }
        }
        return 0;
    }

    /** 答题卡总览 */
    private static void showAnswerSheet(ExamService.ExamContext ctx, Map<Integer, String> answers) {
        int total = ctx.items.size();
        int answered = 0;
        StringBuilder unanswered = new StringBuilder();
        for (int i = 0; i < total; i++) {
            int qid = ctx.items.get(i).getQuestion().getQuestionId();
            String ans = answers.get(qid);
            if (ans == null || ans.isEmpty()) {
                if (unanswered.length() > 0) {
                    unanswered.append(", ");
                }
                unanswered.append(i + 1);
            } else {
                answered++;
            }
        }
        System.out.println("\n---------- 答题卡 ----------");
        System.out.println("已答 " + answered + " / " + total + " 题。");
        if (unanswered.length() == 0) {
            System.out.println("所有题目均已作答。");
        } else {
            System.out.println("未答题号：" + unanswered);
        }
        System.out.println("提示：输入 J 跳转到指定题目修改，输入 S 交卷。");
        System.out.println("--------------------------");
    }

    /** 交卷二次确认 */
    private static boolean confirmSubmit(ExamService.ExamContext ctx) {
        String first = readExamLine(ctx, "确认交卷？(y/n)：");
        if (!"y".equalsIgnoreCase(first)) {
            System.out.println("已取消交卷，继续作答。");
            return false;
        }
        String second = readExamLine(ctx, "再次确认，交卷后不可修改！(y/n)：");
        if (!"y".equalsIgnoreCase(second)) {
            System.out.println("已取消交卷，继续作答。");
            return false;
        }
        return true;
    }

    /** 提交并打印成绩单 */
    private static void submitAndBreak(ExamService.ExamContext ctx, Map<Integer, String> answers, int sessionId) {
        synchronized (ExamService.class) {
            ExamService.SubmitResult result = ctx.result;
            if (result == null) {
                result = EXAM_SERVICE.submitExam(sessionId, answers, ctx.timeout);
            }
            printReport(ctx, result);
        }
    }

    /** 展示题目；启用乱序时按置换顺序展示选择题选项 */
    private static void printQuestion(Question q, int[] perm) {
        if (perm == null || (!(q instanceof SingleChoiceQuestion) && !(q instanceof MultipleChoiceQuestion))) {
            System.out.println(q.toDisplay());
            return;
        }
        List<String> options;
        if (q instanceof SingleChoiceQuestion) {
            options = ((SingleChoiceQuestion) q).getOptions();
        } else {
            options = ((MultipleChoiceQuestion) q).getOptions();
        }
        String suffix = q instanceof MultipleChoiceQuestion ? "（多选题，少选不得分）" : "";
        System.out.println("[" + q.typeName() + "] " + q.getContent() + suffix);
        for (int i = 0; i < 4; i++) {
            System.out.println("  " + (char) ('A' + i) + ". " + options.get(perm[i]));
        }
    }

    /** 乱序时把学生作答的打乱字母映射回原始答案字母 */
    private static String mapToOriginal(String displayedAnswer, int[] perm) {
        if (perm == null) {
            return displayedAnswer;
        }
        StringBuilder sb = new StringBuilder();
        for (char c : displayedAnswer.toUpperCase().toCharArray()) {
            int pos = c - 'A';
            if (pos >= 0 && pos < 4) {
                sb.append((char) ('A' + perm[pos]));
            }
        }
        return sb.toString();
    }

    /** 打印成绩单（含每题解析） */
    private static void printReport(ExamService.ExamContext ctx, ExamService.SubmitResult result) {
        System.out.println("\n========== 成绩单 ==========");
        System.out.println("试卷：" + ctx.paperName
                + (result.timeout ? "（超时自动收卷）" : "（已交卷）"));
        System.out.println("本次得分：" + result.totalScore + " 分"
                + "（满分 " + ctx.items.stream()
                .mapToDouble(item -> item.getPaperQuestion().getScore()).sum() + " 分）");
        System.out.println("判定：" + (result.passed ? "及格" : "不及格") + "（及格线 60 分）");

        List<AnswerRecord> records = EXAM_SERVICE.answerRecords(ctx.session.getSessionId());
        if (!records.isEmpty()) {
            System.out.println("---------- 逐题结果 ----------");
            for (AnswerRecord r : records) {
                System.out.println(r.getQuestionContent()
                        + " | 你的答案：" + (r.getUserAnswer().isEmpty() ? "（未作答）" : r.getUserAnswer())
                        + " | 正确答案：" + r.getCorrectAnswer()
                        + " | " + (r.getCorrect() == 1 ? "√ " : "× ")
                        + r.getScore() + " 分");
                if (r.getAnalysis() != null && !r.getAnalysis().isEmpty()) {
                    System.out.println("    解析：" + r.getAnalysis());
                }
            }
        }
        System.out.println("============================");
    }

    private static String readExamLine(ExamService.ExamContext ctx, String tip) {
        if (ctx.timeout || ctx.result != null) {
            return null;
        }
        return ConsoleKit.readLineUntil(tip, Timestamp.valueOf(ctx.session.getEndTime()).getTime());
    }
}
