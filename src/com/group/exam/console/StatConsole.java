package com.group.exam.console;

import com.group.exam.common.BizException;
import com.group.exam.common.Constants;
import com.group.exam.common.ConsoleKit;
import com.group.exam.common.GlobalExceptionHandler;
import com.group.exam.entity.ExamSession;
import com.group.exam.entity.QuestionStat;
import com.group.exam.service.StatService;

import java.util.List;
import java.util.Map;

/**
 * 成绩统计控制台：汇总指标、明细列表、单题正确率、导出 CSV。
 */
public final class StatConsole {

    private static final StatService STAT_SERVICE = new StatService();

    private StatConsole() {
    }

    public static void showMenu() {
        while (true) {
            System.out.println("\n---------- 成绩统计与导出 ----------");
            System.out.println(" 1. 汇总统计与明细");
            System.out.println(" 2. 单题正确率");
            System.out.println(" 3. 导出成绩 CSV");
            System.out.println(" 0. 返回上级");
            int choice = ConsoleKit.readIntRange("请选择：", 0, 3);
            try {
                switch (choice) {
                    case 1:
                        showSummary();
                        break;
                    case 2:
                        showQuestionAccuracy();
                        break;
                    case 3:
                        exportCsv();
                        break;
                    case 0:
                        return;
                    default:
                        break;
                }
            } catch (BizException e) {
                GlobalExceptionHandler.handle(e);
            }
        }
    }

    public static void showSummary() {
        Map<String, Object> stat = STAT_SERVICE.summary();
        System.out.println("\n========== 成绩统计 ==========");
        System.out.println("已结束考试人次：" + stat.get("count"));
        if ((Integer) stat.get("count") == 0) {
            System.out.println("暂无已结束的考试记录。");
            return;
        }
        System.out.println("平均分：" + stat.get("avg")
                + " | 最高分：" + stat.get("max")
                + " | 最低分：" + stat.get("min")
                + " | 及格率：" + stat.get("passRate") + "%");
        @SuppressWarnings("unchecked")
        Map<String, Integer> dist = (Map<String, Integer>) stat.get("dist");
        System.out.print("分数段分布：");
        for (Map.Entry<String, Integer> entry : dist.entrySet()) {
            System.out.print(entry.getKey() + "分: " + entry.getValue() + "人  ");
        }
        System.out.println();

        List<ExamSession> records = STAT_SERVICE.allFinished();
        System.out.println("---------- 明细 ----------");
        System.out.println("会话号  学生    试卷名称                    总分   及格  状态        交卷时间");
        for (ExamSession s : records) {
            System.out.printf(" %-6d %-6s %-24s %-6.1f %-4s %-8s %s%n",
                    s.getSessionId(), s.getStudentName(), s.getPaperName(),
                    s.getTotalScore(), s.getPassed() == 1 ? "是" : "否",
                    statusName(s.getStatus()),
                    s.getSubmitTime() == null ? "-" : s.getSubmitTime().substring(0, 19));
        }
    }

    /** 单题正确率（按试卷） */
    private static void showQuestionAccuracy() {
        int paperId = ConsoleKit.readInt("请输入试卷编号：");
        List<QuestionStat> list = STAT_SERVICE.questionAccuracy(paperId);
        if (list.isEmpty()) {
            System.out.println("该试卷暂无作答记录。");
            return;
        }
        System.out.println("题号  题干                        答对/作答   正确率   正确答案");
        for (QuestionStat st : list) {
            String content = st.getContent();
            if (content.length() > 24) {
                content = content.substring(0, 24) + "…";
            }
            System.out.printf(" %-4d %-26s %-10s %5.1f%%   %s%n",
                    st.getQuestionId(), content,
                    st.getCorrectCount() + "/" + st.getAnswerCount(),
                    st.getAccuracy(), st.getCorrectAnswer());
        }
    }

    /** 导出成绩 CSV */
    private static void exportCsv() {
        System.out.println("导出范围：1. 全部试卷  2. 指定试卷");
        int scope = ConsoleKit.readIntRange("请选择：", 1, 2);
        Integer paperId = null;
        if (scope == 2) {
            paperId = ConsoleKit.readInt("请输入试卷编号：");
        }
        String filePath = ConsoleKit.readLine("导出路径（直接回车自动生成到 export 目录）：");
        String path = STAT_SERVICE.exportScoresCsv(paperId, filePath);
        System.out.println("导出成功：" + path);
    }

    private static String statusName(String status) {
        if (Constants.SESSION_SUBMITTED.equals(status)) {
            return "正常交卷";
        }
        if (Constants.SESSION_TIMEOUT.equals(status)) {
            return "超时收卷";
        }
        return status;
    }
}
