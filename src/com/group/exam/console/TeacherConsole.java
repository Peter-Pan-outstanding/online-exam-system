package com.group.exam.console;

import com.group.exam.common.BizException;
import com.group.exam.common.ConsoleKit;
import com.group.exam.common.GlobalExceptionHandler;
import com.group.exam.entity.User;
import com.group.exam.service.UserService;

/**
 * 教师端控制台：题库管理、试卷管理、成绩统计、考试记录、学生管理与密码。
 */
public final class TeacherConsole {

    private static final UserService USER_SERVICE = new UserService();

    private TeacherConsole() {
    }

    /**
     * 教师主菜单。
     *
     * @return false 表示退出登录
     */
    public static boolean showMenu(User teacher) {
        while (true) {
            System.out.println("\n========== 教师端 ==========");
            System.out.println(" 1. 题库管理");
            System.out.println(" 2. 试卷管理");
            System.out.println(" 3. 成绩统计与导出");
            System.out.println(" 4. 考试记录与补考名单");
            System.out.println(" 5. 学生密码重置");
            System.out.println(" 6. 修改密码");
            System.out.println(" 0. 退出登录");
            int choice = ConsoleKit.readIntRange("请选择：", 0, 6);
            try {
                switch (choice) {
                    case 1:
                        QuestionConsole.showMenu(teacher);
                        break;
                    case 2:
                        PaperConsole.showMenu(teacher);
                        break;
                    case 3:
                        StatConsole.showMenu();
                        break;
                    case 4:
                        RecordConsole.showMenu();
                        break;
                    case 5:
                        resetStudentPassword();
                        break;
                    case 6:
                        changePassword(teacher);
                        break;
                    case 0:
                        System.out.println("已退出登录。");
                        return false;
                    default:
                        break;
                }
            } catch (BizException e) {
                GlobalExceptionHandler.handle(e);
            }
        }
    }

    /** 重置学生密码（留空则重置为默认 123456） */
    private static void resetStudentPassword() {
        System.out.println("---------- 学生密码重置 ----------");
        String username = ConsoleKit.readLine("学生用户名：");
        String newPassword = ConsoleKit.readLine("新密码（直接回车重置为默认 123456）：");
        USER_SERVICE.resetStudentPassword(username, newPassword);
        System.out.println("密码重置成功。");
    }

    /** 教师修改本人密码 */
    private static void changePassword(User teacher) {
        System.out.println("---------- 修改密码 ----------");
        String oldPassword = ConsoleKit.readLine("原密码：");
        String newPassword = ConsoleKit.readLine("新密码（不少于 6 位）：");
        String confirm = ConsoleKit.readLine("确认新密码：");
        if (!newPassword.equals(confirm)) {
            throw new BizException("两次输入的新密码不一致");
        }
        USER_SERVICE.changePassword(teacher.getUserId(), oldPassword, newPassword);
        System.out.println("密码修改成功，下次登录请使用新密码。");
    }
}
