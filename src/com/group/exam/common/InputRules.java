package com.group.exam.common;

/**
 * 账号与注册输入的格式校验。
 *
 * <p>把“用户名 / 学号 / 密码”的格式规则集中在一个类里，控制台与业务层共用同一套判断：
 * 控制台只负责提示，真正的拦截在 UserService 调用这些方法时生效。</p>
 */
public final class InputRules {

    /** 用户名与学号：4-20 位，只允许数字或英文字母 */
    private static final String PATTERN_ALPHANUMERIC = "^[A-Za-z0-9]{4,20}$";
    /** 密码最短长度 */
    private static final int PASSWORD_MIN = 6;
    /** 密码最长长度（库中存的是 32 位摘要，明文限长便于输入与展示） */
    private static final int PASSWORD_MAX = 32;

    private InputRules() {
    }

    /**
     * 校验用户名（登录名）：不能为空，且只能由数字和字母组成。
     */
    public static void checkUsername(String username) {
        if (username == null || username.trim().isEmpty()) {
            throw new BizException("用户名不能为空");
        }
        if (!username.trim().matches(PATTERN_ALPHANUMERIC)) {
            throw new BizException("用户名只能由数字和字母组成，长度 4-20 位");
        }
    }

    /**
     * 校验学号：不能为空，且只能由数字和字母组成。
     */
    public static void checkStudentNo(String studentNo) {
        if (studentNo == null || studentNo.trim().isEmpty()) {
            throw new BizException("学号不能为空");
        }
        if (!studentNo.trim().matches(PATTERN_ALPHANUMERIC)) {
            throw new BizException("学号只能由数字和字母组成，长度 4-20 位");
        }
    }

    /**
     * 校验密码：不能为空、不能包含汉字，长度 6-32 位。
     *
     * <p>先判汉字再判长度，避免把“密码密码”这类完全由汉字组成的输入
     * 报成“位数不足”，提示语更贴近用户真正的问题。</p>
     */
    public static void checkPassword(String password) {
        String pwd = password == null ? "" : password.trim();
        if (pwd.isEmpty()) {
            throw new BizException("密码不能为空");
        }
        if (containsHan(pwd)) {
            throw new BizException("密码不能包含汉字，请改用字母、数字或符号");
        }
        if (pwd.length() < PASSWORD_MIN) {
            throw new BizException("密码不能少于 6 位");
        }
        if (pwd.length() > PASSWORD_MAX) {
            throw new BizException("密码不能超过 32 位");
        }
    }

    /**
     * 是否包含汉字（按 Unicode 脚本判断，覆盖常用与扩展汉字）。
     */
    public static boolean containsHan(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            if (Character.UnicodeScript.of(codePoint) == Character.UnicodeScript.HAN) {
                return true;
            }
            i += Character.charCount(codePoint);
        }
        return false;
    }
}
