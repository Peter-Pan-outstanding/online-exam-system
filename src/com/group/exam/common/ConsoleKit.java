package com.group.exam.common;

import java.util.Scanner;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

/**
 * 控制台输入输出辅助工具：统一管理 Scanner，提供带提示的读取方法。
 */
public final class ConsoleKit {

    private static final BlockingQueue<Object> INPUT = new LinkedBlockingQueue<Object>();
    private static final Object END = new Object();

    static {
        Thread reader = new Thread(() -> {
            Scanner scanner = new Scanner(System.in);
            try {
                while (scanner.hasNextLine()) {
                    INPUT.add(scanner.nextLine());
                }
            } finally {
                INPUT.add(END);
            }
        }, "console-input");
        reader.setDaemon(true);
        reader.start();
    }

    private ConsoleKit() {
    }

    /**
     * 读取一行文本（去除首尾空格）。
     *
     * @param tip 输入提示
     * @return 用户输入
     */
    public static String readLine(String tip) {
        System.out.print(tip);
        return takeLine(0);
    }

    /**
     * 读取一行文本；输入为空时返回默认值。
     *
     * @param tip         输入提示
     * @param defaultValue 默认值（可为 null）
     * @return 用户输入或默认值
     */
    public static String readLineOrDefault(String tip, String defaultValue) {
        String input = readLine(tip);
        return input.isEmpty() ? defaultValue : input;
    }

    /**
     * 读取整数，非法输入时循环重试。
     */
    public static int readInt(String tip) {
        while (true) {
            try {
                return Integer.parseInt(readLine(tip));
            } catch (NumberFormatException e) {
                System.out.println("【提示】请输入整数。");
            }
        }
    }

    /**
     * 读取 [min, max] 范围内的整数。
     */
    public static int readIntRange(String tip, int min, int max) {
        while (true) {
            int value = readInt(tip);
            if (value >= min && value <= max) {
                return value;
            }
            System.out.println("【提示】请输入 " + min + " 到 " + max + " 之间的数字。");
        }
    }

    /**
     * 读取整数；输入为空时返回默认值。
     */
    public static int readIntOrDefault(String tip, int defaultValue) {
        String input = readLine(tip);
        if (input.isEmpty()) {
            return defaultValue;
        }
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException e) {
            System.out.println("【提示】输入的不是整数，已使用默认值 " + defaultValue);
            return defaultValue;
        }
    }

    /**
     * 读取 [min, max] 范围内的整数；输入为空时返回默认值（默认值须在范围内）。
     */
    public static int readIntRangeOrDefault(String tip, int defaultValue) {
        while (true) {
            int value = readIntOrDefault(tip, defaultValue);
            if (value >= 1 && value <= 3) {
                return value;
            }
            System.out.println("【提示】请输入 1 到 3 之间的数字。");
        }
    }

    /** 在考试截止时间前读取一行，超时返回 null。 */
    public static String readLineUntil(String tip, long deadlineMillis) {
        System.out.print(tip);
        return takeLine(deadlineMillis);
    }

    private static String takeLine(long deadlineMillis) {
        try {
            Object line;
            if (deadlineMillis == 0) {
                line = INPUT.take();
            } else {
                long remaining = deadlineMillis - System.currentTimeMillis();
                if (remaining <= 0) {
                    return null;
                }
                line = INPUT.poll(remaining, TimeUnit.MILLISECONDS);
            }
            if (line == END) {
                INPUT.offer(END);
                return "";
            }
            return line == null ? null : ((String) line).trim();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BizException("控制台输入被中断", e);
        }
    }
}
