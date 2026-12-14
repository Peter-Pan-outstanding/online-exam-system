package com.group.exam.console;

import com.group.exam.common.BizException;
import com.group.exam.common.Constants;
import com.group.exam.common.ConsoleKit;
import com.group.exam.common.GlobalExceptionHandler;
import com.group.exam.entity.ExamSession;
import com.group.exam.entity.RetakeStudent;
import com.group.exam.service.StatService;

import java.util.List;

/**
 * 考试记录与补考名单控制台：查看全部/按试卷考试记录，生成补考名单。
 */
public final class RecordConsole {

    private static final StatService STAT_SERVICE = new StatService();

    private RecordConsole() {
    }

    public static void showMenu() {
        while (true) {
            System.out.println("\n---------- 考试记录与补考名单 ----------");
            System.out.println(" 1. 全部考试记录");
            System.out.println(" 2. 按试卷查看");
            System.out.println(" 3. 补考名单");
            System.out.println(" 0. 返回上级");
            int choice = ConsoleKit.readIntRange("请选择：", 0, 3);
            try {
                switch (choice) {
                    case 1:
                        printRecords(STAT_SERVICE.examRecords(null));
                        break;
                    case 2:
                        int paperId = ConsoleKit.readInt("请输入试卷编号：");
                        printRecords(STAT_SERVICE.examRecords(paperId));
                        break;
                    case 3:
                        showRetakeList();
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

    private static void printRecords(List<ExamSession> records) {
        if (records.isEmpty()) {
            System.out.println("没有符合条件的考试记录。");
            return;
        }
        System.out.println("会话号  学号     学生    试卷名称                    总分   及格  状态        交卷时间");
        for (ExamSession s : records) {
            System.out.printf(" %-6d %-7s %-5s %-24s %-6.1f %-4s %-8s %s%n",
                    s.getSessionId(),
                    s.getStudentNo() == null ? "-" : s.getStudentNo(),
                    s.getStudentName(), s.getPaperName(),
                    s.getTotalScore(), s.getPassed() == 1 ? "是" : "否",
                    statusName(s.getStatus()),
                    s.getSubmitTime() == null ? "-" : s.getSubmitTime().substring(0, 19));
        }
    }

    /** 补考名单：未及格学生及其剩余可考次数 */
    private static void showRetakeList() {
        int paperId = ConsoleKit.readInt("请输入试卷编号：");
        List<RetakeStudent> list = STAT_SERVICE.retakeList(paperId);
        if (list.isEmpty()) {
            System.out.println("该试卷没有需要补考的学生（参加者均已及格，或暂无人参加）。");
            return;
        }
        System.out.println("学号     学生    已考次数  剩余可考次数");
        for (RetakeStudent r : list) {
            System.out.printf(" %-7s %-6s %-8d %d%n",
                    r.getStudentNo() == null ? "-" : r.getStudentNo(),
                    r.getRealName(), r.getAttempts(), r.getRemaining());
        }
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
