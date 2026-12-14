package com.group.exam;

import com.group.exam.common.ConsoleKit;
import com.group.exam.common.GlobalExceptionHandler;
import com.group.exam.console.AppController;
import com.group.exam.entity.User;
import com.group.exam.service.UserService;

import java.util.NoSuchElementException;

/**
 * 在线考试系统（控制台版）程序入口。
 *
 * <p>启动方式：java -cp "classes;lib\\mysql-connector-java-8.0.33.jar;." com.group.exam.Main</p>
 */
public class Main {

    private static final UserService USER_SERVICE = new UserService();

    public static void main(String[] args) {
        System.out.println("========================================");
        System.out.println("        在线考试系统");
        System.out.println("========================================");
        while (true) {
            try {
                System.out.println("\n---------- 主菜单 ----------");
                System.out.println(" 1. 登录");
                System.out.println(" 2. 学生注册");
                System.out.println(" 0. 退出系统");
                int choice = ConsoleKit.readIntRange("请选择：", 0, 2);
                if (choice == 0) {
                    System.out.println("系统已关闭，再见！");
                    return;
                }
                if (choice == 2) {
                    registerStudent();
                    continue;
                }
                String username = ConsoleKit.readLine("用户名：");
                String password = ConsoleKit.readLine("密码：");
                User user = USER_SERVICE.login(username, password);
                AppController.run(user);
            } catch (NoSuchElementException e) {
                return;
            } catch (Exception e) {
                GlobalExceptionHandler.handle(e);
            }
        }
    }

    private static void registerStudent() {
        System.out.println("---------- 学生注册 ----------");
        System.out.println("（用户名、学号只能由数字和字母组成，4-20 位；密码不少于 6 位且不能含汉字）");
        String username = ConsoleKit.readLine("用户名：");
        String password = ConsoleKit.readLine("密码（不少于 6 位，不能含汉字）：");
        String confirm = ConsoleKit.readLine("确认密码：");
        if (!password.equals(confirm)) {
            System.out.println("【提示】两次输入的密码不一致。");
            return;
        }
        String realName = ConsoleKit.readLine("真实姓名：");
        String studentNo = ConsoleKit.readLine("学号（只能由数字和字母组成）：");
        USER_SERVICE.register(username, password, realName, studentNo);
        System.out.println("注册成功，请使用新账号登录。");
    }
}
