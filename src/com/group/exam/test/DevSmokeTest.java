package com.group.exam.test;

import com.group.exam.common.BizException;
import com.group.exam.common.Constants;
import com.group.exam.common.DBUtil;
import com.group.exam.dao.DaoFactory;
import com.group.exam.console.ExamConsole;
import com.group.exam.entity.PaperItem;
import com.group.exam.entity.Question;
import com.group.exam.entity.QuestionFactory;
import com.group.exam.entity.User;
import com.group.exam.service.ExamService;
import com.group.exam.service.PaperService;
import com.group.exam.service.QuestionService;
import com.group.exam.service.StatService;
import com.group.exam.service.UserService;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 开发自检程序：不经过控制台，直接调用 Service 层验证核心业务逻辑。
 * 运行方式：java -cp "classes;lib\\mysql-connector-java-8.0.33.jar;." com.group.exam.test.DevSmokeTest
 *
 * <p>覆盖场景：登录、新增题目、随机组卷、发布、引用删除保护、
 * 全对/全错判分、重复交卷、解析与导入、密码重置、次数限制、错题本、乱序及交卷确认。
 * 共 24 项断言，在独立测试库运行，结束后清理本次测试数据。</p>
 */
public class DevSmokeTest {

    private static final String PREFIX = "SMOKE_" + Long.toHexString(System.nanoTime()) + "_";
    private static String originalPassword;
    private static int resetUserId;
    private static int passed = 0;
    private static int failed = 0;

    public static void main(String[] args) {
        System.out.println("========== DevSmokeTest 开始 ==========");
        try {
            testAll();
        } catch (Exception e) {
            e.printStackTrace();
            failed++;
        } finally {
            cleanup();
        }
        System.out.println("========== 结果：通过 " + passed + " 项，失败 " + failed + " 项 ==========");
        if (failed > 0) {
            System.exit(1);
        }
    }

    private static void testAll() throws Exception {
        UserService userService = new UserService();
        QuestionService questionService = new QuestionService();
        PaperService paperService = new PaperService();
        ExamService examService = new ExamService();
        StatService statService = new StatService();

        // 1. 登录
        User admin = userService.login("admin", "123456");
        check(admin != null && admin.isTeacher(), "管理员登录");
        User stu1 = userService.login("stu001", "123456");
        User stu2 = userService.login("stu002", "123456");
        check(stu1 != null && !stu1.isTeacher(), "学生登录");

        // 2. 登录失败场景
        boolean loginRejected = false;
        try {
            userService.login("admin", "wrong-password");
        } catch (BizException e) {
            loginRejected = true;
        }
        check(loginRejected, "错误密码被拒绝");

        // 3. 新增一道带 SMOKE 标记的题目（用于验证引用删除保护）
        Question smokeQuestion = QuestionFactory.create(Constants.TYPE_SINGLE,
                PREFIX + "SMOKE测试题目：Java 源文件扩展名是？",
                Arrays.asList(".class", ".java", ".exe", ".jar"), "B", 5, 1);
        int smokeQid = questionService.add(smokeQuestion, admin.getUserId());
        check(smokeQid > 0, "新增题目返回自增主键");

        // 4. 创建试卷并组卷（单选2 + 多选1 + 判断1）
        com.group.exam.entity.ExamPaper paper = paperService.create(
                PREFIX + "SMOKE测试试卷", "Java程序设计", 30, admin.getUserId());
        Map<String, Integer> rules = new LinkedHashMap<String, Integer>();
        rules.put(Constants.TYPE_SINGLE, 2);
        rules.put(Constants.TYPE_MULTIPLE, 1);
        rules.put(Constants.TYPE_JUDGE, 1);
        List<PaperItem> items = paperService.generateRandom(paper.getPaperId(), rules);
        check(items.size() == 4, "随机组卷生成 4 题");
        double paperTotal = paperService.detail(paper.getPaperId()).getPaper().getTotalScore();
        check(paperTotal == 25.0, "组卷总分 = 25 分");

        // 5. 引用删除保护：试卷已引用题库题目，删除应被拒绝
        int referencedQid = items.get(0).getQuestion().getQuestionId();
        boolean deleteRejected = false;
        try {
            questionService.delete(referencedQid);
        } catch (BizException e) {
            deleteRejected = true;
        }
        check(deleteRejected, "被引用的题目禁止删除");

        // 5.1 未引用的题目应可删除（在组卷之后新建，保证不会被抽入试卷）
        int smokeQid2 = questionService.add(QuestionFactory.create(Constants.TYPE_MULTIPLE,
                PREFIX + "SMOKE未引用题目：Java 是编译型语言吗？",
                Arrays.asList("是", "否", "不确定", "以上都对"), "A", 10, 1), admin.getUserId());
        boolean deletedOk = false;
        try {
            questionService.delete(smokeQid2);
            try {
                questionService.findById(smokeQid2);
            } catch (BizException e) {
                deletedOk = true;
            }
        } catch (BizException ignored) {
        }
        check(deletedOk, "未引用的题目可以删除");

        // 6. 发布试卷
        paperService.publish(paper.getPaperId());
        check("PUBLISHED".equals(paperService.list(Constants.PAPER_PUBLISHED)
                .stream().filter(p -> p.getPaperId() == paper.getPaperId()).findFirst()
                .map(p -> p.getStatus()).orElse("")), "试卷发布成功");

        // 7. 学生全对作答：得分应等于试卷总分
        Map<Integer, String> correctAnswers = new LinkedHashMap<Integer, String>();
        for (PaperItem item : items) {
            correctAnswers.put(item.getQuestion().getQuestionId(),
                    item.getQuestion().getCorrectAnswer());
        }
        ExamService.ExamContext ctx = examService.startExam(stu1, paper.getPaperId());
        ExamService.SubmitResult good = examService.submitExam(ctx.session.getSessionId(), correctAnswers, false);
        check(good.totalScore == paperTotal && !good.timeout, "全对作答得分 = " + paperTotal);

        // 8. 学生全错作答：得分应为 0
        Map<Integer, String> wrongAnswers = new LinkedHashMap<Integer, String>();
        for (PaperItem item : items) {
            wrongAnswers.put(item.getQuestion().getQuestionId(),
                    item.getQuestion().getQuestionType().equals(Constants.TYPE_JUDGE) ? "X" : "Z");
        }
        ExamService.ExamContext ctx2 = examService.startExam(stu2, paper.getPaperId());
        ExamService.SubmitResult bad = examService.submitExam(ctx2.session.getSessionId(), wrongAnswers, false);
        check(bad.totalScore == 0, "全错作答得分 = 0");

        // 9. 重复交卷拒绝
        boolean dupRejected = false;
        try {
            examService.submitExam(ctx.session.getSessionId(), correctAnswers, false);
        } catch (BizException e) {
            dupRejected = true;
        }
        check(dupRejected, "重复交卷被拒绝");

        // 10. 未发布试卷拒绝考试
        com.group.exam.entity.ExamPaper draft = paperService.create(
                PREFIX + "SMOKE未发布试卷", "Java程序设计", 10, admin.getUserId());
        boolean draftRejected = false;
        try {
            examService.startExam(stu1, draft.getPaperId());
        } catch (BizException e) {
            draftRejected = true;
        }
        check(draftRejected, "未发布试卷禁止考试");

        // 11. 答案解析字段：新增带解析的题目并可回读
        int smokeAnalysisQid = questionService.add(QuestionFactory.create(Constants.TYPE_SINGLE,
                PREFIX + "SMOKE解析题目：Java 中 String 属于基本类型吗？",
                Arrays.asList("是", "否", "不确定", "以上都对"), "B", 5, 1,
                "String 是引用类型而非基本类型。"), admin.getUserId());
        Question analysisQ = questionService.findById(smokeAnalysisQid);
        check(analysisQ.getAnalysis() != null && analysisQ.getAnalysis().contains("引用类型"),
                "答案解析字段读写");

        // 批量导入：BOM 文件、2 条合法记录及 7 条边界错误。
        java.nio.file.Path importFile = java.nio.file.Paths.get(PREFIX + "SMOKE_import.txt");
        java.nio.file.Files.write(importFile,
                Arrays.asList(
                        "\uFEFF# SMOKE 批量导入测试文件",
                        "SINGLE|" + PREFIX + "SMOKE导入单选：Java 中 main 方法的返回值类型是？|int|void|String|boolean|B|5|1|main 方法返回 void。",
                        "JUDGE|" + PREFIX + "SMOKE导入判断：Java 是面向对象语言。| | | | |T|5|1|Java 支持面向对象。",
                        "SINGLE|" + PREFIX + "SMOKE导入错误行：缺少选项列|A|B|C|D|A|5",
                        "SINGLE|NaN分值|a|b|c|d|A|NaN|1|",
                        "SINGLE|无限分值|a|b|c|d|A|Infinity|1|",
                        "SINGLE|超限分值|a|b|c|d|A|10000|1|",
                        "SINGLE|" + repeated(501) + "|a|b|c|d|A|5|1|",
                        "SINGLE|超长选项|" + repeated(201) + "|b|c|d|A|5|1|",
                        "SINGLE|超长解析|a|b|c|d|A|5|1|" + repeated(501)),
                java.nio.charset.StandardCharsets.UTF_8);
        QuestionService.ImportResult importResult =
                questionService.importFromFile(PREFIX + "SMOKE_import.txt", admin.getUserId());
        check(importResult.getSuccess() == 2, "批量导入成功 2 条");
        check(importResult.getErrors().size() == 7, "批量导入汇总 7 条格式、数值和长度错误");

        // 密码重置与边界校验，结束时恢复原摘要。
        originalPassword = stu1.getPassword();
        resetUserId = stu1.getUserId();
        userService.resetStudentPassword("stu001", "654321");
        boolean shortRejected = false;
        try {
            userService.resetStudentPassword("stu001", "123");
        } catch (BizException e) {
            shortRejected = true;
        }
        check(shortRejected && userService.login("stu001", "654321") != null,
                "重置密码后可登录，短密码被拒绝且保留原密码");
        userService.resetStudentPassword("stu001", null);
        boolean teacherRejected = false;
        try {
            userService.resetStudentPassword("admin", "654321");
        } catch (BizException e) {
            teacherRejected = true;
        }
        check(teacherRejected && userService.login("stu001", "123456") != null,
                "留空重置为默认密码，教师账号不可被重置");

        // 14. 重考限制：maxAttempts=1 的试卷第二次开始考试被拒绝
        com.group.exam.entity.ExamPaper retakePaper = paperService.create(
                PREFIX + "SMOKE重考限制试卷", "Java程序设计", 20, 1, 0, admin.getUserId());
        Map<String, Integer> retakeRules = new LinkedHashMap<String, Integer>();
        retakeRules.put(Constants.TYPE_SINGLE, 1);
        paperService.generateRandom(retakePaper.getPaperId(), retakeRules);
        paperService.publish(retakePaper.getPaperId());
        ExamService.ExamContext retakeCtx = examService.startExam(stu1, retakePaper.getPaperId());
        Map<Integer, String> retakeAnswer = new LinkedHashMap<Integer, String>();
        retakeAnswer.put(retakeCtx.items.get(0).getQuestion().getQuestionId(),
                retakeCtx.items.get(0).getQuestion().getCorrectAnswer());
        examService.submitExam(retakeCtx.session.getSessionId(), retakeAnswer, false);
        boolean retakeRejected = false;
        try {
            examService.startExam(stu1, retakePaper.getPaperId());
        } catch (BizException e) {
            retakeRejected = true;
        }
        check(retakeRejected, "超过最大考试次数被拒绝");

        // 15. 单题正确率统计：每题 2 人作答（stu1 全对、stu2 全错）
        List<com.group.exam.entity.QuestionStat> accuracy =
                statService.questionAccuracy(paper.getPaperId());
        check(!accuracy.isEmpty() && accuracy.get(0).getAnswerCount() == 2, "单题正确率统计（每题 2 人作答）");

        // 16. 错题本：stu2 全错，错题应为 4 道
        check(statService.wrongQuestions(stu2.getUserId()).size() == 4, "学生错题本 4 道错题");

        // 17. 题目与选项乱序：启用乱序的试卷生成选项置换，判分不受影响
        com.group.exam.entity.ExamPaper shufflePaper = paperService.create(
                PREFIX + "SMOKE乱序试卷", "Java程序设计", 20, 1, 1, admin.getUserId());
        Map<String, Integer> shuffleRules = new LinkedHashMap<String, Integer>();
        shuffleRules.put(Constants.TYPE_SINGLE, 1);
        List<PaperItem> shuffleItems = paperService.generateRandom(shufflePaper.getPaperId(), shuffleRules);
        paperService.publish(shufflePaper.getPaperId());
        ExamService.ExamContext shuffleCtx = examService.startExam(stu1, shufflePaper.getPaperId());
        boolean hasPerm = shuffleCtx.optionPermutation != null
                && shuffleCtx.optionPermutation.containsKey(shuffleItems.get(0).getQuestion().getQuestionId());
        check(hasPerm, "乱序试卷生成选项置换");
        Map<Integer, String> shuffleAnswer = new LinkedHashMap<Integer, String>();
        Question shuffled = shuffleItems.get(0).getQuestion();
        int[] permutation = shuffleCtx.optionPermutation.get(shuffled.getQuestionId());
        StringBuilder displayed = new StringBuilder();
        for (char answer : shuffled.getCorrectAnswer().toCharArray()) {
            for (int i = 0; i < permutation.length; i++) {
                if (permutation[i] == answer - 'A') {
                    displayed.append((char) ('A' + i));
                }
            }
        }
        java.lang.reflect.Method mapping = ExamConsole.class.getDeclaredMethod(
                "mapToOriginal", String.class, int[].class);
        mapping.setAccessible(true);
        shuffleAnswer.put(shuffled.getQuestionId(),
                (String) mapping.invoke(null, displayed.toString(), permutation));
        ExamService.SubmitResult shuffleResult = examService.submitExam(
                shuffleCtx.session.getSessionId(), shuffleAnswer, false);
        check(shuffleResult.totalScore == shuffleItems.get(0).getPaperQuestion().getScore(),
                "乱序试卷判分正确");

        // 经正常控制台入口验证取消确认、答题卡、跳题和两次确认后的交卷。
        String commands = String.join(String.valueOf((char) 10),
                "S", "y", "n", "V", "J", "1", "S", "y", "y", "");
        System.setIn(new java.io.ByteArrayInputStream(
                commands.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        ExamConsole.start(stu2, shufflePaper.getPaperId());
        List<com.group.exam.entity.ExamSession> consoleRecords = statService.myScores(stu2.getUserId());
        int submitted = 0;
        for (com.group.exam.entity.ExamSession session : consoleRecords) {
            if (session.getPaperId() == shufflePaper.getPaperId()
                    && Constants.SESSION_SUBMITTED.equals(session.getStatus())) {
                submitted++;
            }
        }
        check(submitted == 1, "取消交卷后可查看答题卡和跳题，二次确认只交卷一次");

        System.out.println(PREFIX + "SMOKE 测试题 id=" + smokeQid + "，引用测试题 id=" + referencedQid);
    }

    private static String repeated(int length) {
        char[] chars = new char[length];
        Arrays.fill(chars, 'x');
        return new String(chars);
    }

    private static void check(boolean condition, String name) {
        if (condition) {
            passed++;
            System.out.println("[PASS] " + name);
        } else {
            failed++;
            System.out.println("[FAIL] " + name);
        }
    }

    /** 清理 SMOKE_ 标记的测试数据（保持 exam_db 干净） */
    private static void cleanup() {
        try (Connection conn = DBUtil.getConnection(); Statement st = conn.createStatement()) {
            if (originalPassword != null) {
                DaoFactory.userDao().updatePassword(resetUserId, originalPassword);
            }
            st.executeUpdate("DELETE FROM answer_record WHERE session_id IN ("
                    + "SELECT session_id FROM exam_session WHERE paper_id IN ("
                    + "SELECT paper_id FROM exam_paper WHERE paper_name LIKE '" + PREFIX + "%'))");
            st.executeUpdate("DELETE FROM exam_session WHERE paper_id IN ("
                    + "SELECT paper_id FROM exam_paper WHERE paper_name LIKE '" + PREFIX + "%')");
            st.executeUpdate("DELETE FROM paper_question WHERE paper_id IN ("
                    + "SELECT paper_id FROM exam_paper WHERE paper_name LIKE '" + PREFIX + "%')");
            st.executeUpdate("DELETE FROM exam_paper WHERE paper_name LIKE '" + PREFIX + "%'");
            st.executeUpdate("DELETE FROM question WHERE content LIKE '" + PREFIX + "%'");
            try {
                java.nio.file.Files.deleteIfExists(java.nio.file.Paths.get(PREFIX + "SMOKE_import.txt"));
            } catch (Exception ignored) {
            }
            System.out.println("测试数据已清理。");
        } catch (SQLException e) {
            System.out.println("测试数据清理失败：" + e.getMessage());
        }
    }
}
