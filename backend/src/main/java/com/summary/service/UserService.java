package com.summary.service;

import com.summary.dto.LoginRequest;
import com.summary.dto.RegisterDTO;
import com.summary.entity.User;

import java.util.Map;

/**
 * 用户服务（论文§5.1.1 登录与注册、个人中心）
 */
public interface UserService {

    /** 登录成功返回 JWT（不含 Bearer 前缀） */
    String login(LoginRequest request);

    /** 普通用户注册，角色固定为普通用户 */
    Long register(RegisterDTO dto);

    User getById(Long id);

    User getByUsername(String username);

    /** 修改密码：校验旧密码、新密码长度且不能与旧密码相同 */
    void updatePassword(Long userId, String oldPassword, String newPassword);

    /** 个人资料（不含密码） */
    Map<String, Object> profile(Long userId);

    /** 更新昵称、头像、手机号、邮箱、姓名 */
    Map<String, Object> updateProfile(Long userId, Map<String, String> body);
}
