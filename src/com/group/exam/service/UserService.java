package com.group.exam.service;

import com.group.exam.common.BizException;
import com.group.exam.common.PasswordUtil;
import com.group.exam.common.Constants;
import com.group.exam.common.InputRules;
import com.group.exam.dao.DaoFactory;
import com.group.exam.dao.UserDao;
import com.group.exam.entity.User;

import java.sql.SQLException;

/**
 * 用户服务：登录与注册。
 */
public class UserService {

    private final UserDao userDao = DaoFactory.userDao();

    /**
     * 学生注册。
     *
     * @param username   登录名
     * @param password   密码
     * @param realName   真实姓名
     * @param studentNo  学号
     * @return 注册成功的用户
     */
    public User register(String username, String password, String realName, String studentNo) {
        // 格式规则集中在校验类里：用户名与学号只能是数字和字母，密码不能含汉字
        InputRules.checkUsername(username);
        InputRules.checkPassword(password);
        if (realName == null || realName.trim().isEmpty()) {
            throw new BizException("真实姓名不能为空");
        }
        InputRules.checkStudentNo(studentNo);
        try {
            if (userDao.findByUsername(username.trim()) != null) {
                throw new BizException("用户名已被占用，请更换");
            }
            User user = new User(username.trim(), PasswordUtil.encrypt(password.trim()),
                    realName.trim(), Constants.ROLE_STUDENT, studentNo.trim());
            int userId = userDao.insert(user);
            user.setUserId(userId);
            return user;
        } catch (SQLException e) {
            throw new BizException("注册失败：" + e.getMessage(), e);
        }
    }

    /**
     * 登录校验。
     *
     * @return 登录成功的用户
     */
    public User login(String username, String password) {
        if (username == null || username.trim().isEmpty()) {
            throw new BizException("用户名不能为空");
        }
        try {
            User user = userDao.findByUsername(username.trim());
            if (user == null || !PasswordUtil.verify(password == null ? "" : password, user.getPassword())) {
                throw new BizException("用户名或密码错误");
            }
            return user;
        } catch (SQLException e) {
            throw new BizException("登录失败：" + e.getMessage(), e);
        }
    }

    /**
     * 修改本人密码：校验原密码正确后更新为新密码。
     */
    public void changePassword(int userId, String oldPassword, String newPassword) {
        InputRules.checkPassword(newPassword);
        try {
            User user = userDao.findById(userId);
            if (user == null) {
                throw new BizException("用户不存在");
            }
            if (!PasswordUtil.verify(oldPassword == null ? "" : oldPassword, user.getPassword())) {
                throw new BizException("原密码不正确");
            }
            userDao.updatePassword(userId, PasswordUtil.encrypt(newPassword.trim()));
        } catch (SQLException e) {
            throw new BizException("修改密码失败：" + e.getMessage(), e);
        }
    }

    /**
     * 教师重置学生密码：仅允许重置学生账号，新密码为空时重置为默认密码 123456。
     */
    public void resetStudentPassword(String username, String newPassword) {
        if (username == null || username.trim().isEmpty()) {
            throw new BizException("请输入学生用户名");
        }
        try {
            User user = userDao.findByUsername(username.trim());
            if (user == null) {
                throw new BizException("用户不存在，请检查用户名");
            }
            if (!Constants.ROLE_STUDENT.equals(user.getRole())) {
                throw new BizException("只能重置学生账号的密码");
            }
            String pwd = (newPassword == null || newPassword.trim().isEmpty()) ? "123456" : newPassword.trim();
            InputRules.checkPassword(pwd);
            userDao.updatePassword(user.getUserId(), PasswordUtil.encrypt(pwd));
        } catch (SQLException e) {
            throw new BizException("重置密码失败：" + e.getMessage(), e);
        }
    }
}
