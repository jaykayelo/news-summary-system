package com.summary.service;

import com.summary.dto.LoginRequest;
import com.summary.entity.User;

/**
 * 用户服务接口
 *
 * <p>对应论文§5.1.1节：用户登录与注册功能
 */
public interface UserService {

    /**
     * 用户登录
     *
     * @param request 登录请求（用户名+密码）
     * @return JWT Token
     */
    String login(LoginRequest request);

    /**
     * 用户注册
     *
     * @param user 用户信息
     * @return 注册成功后的用户ID
     */
    Long register(User user);

    /**
     * 根据ID查询用户
     */
    User getById(Long id);

    /**
     * 根据用户名查询
     */
    User getByUsername(String username);

    /**
     * 修改密码
     */
    boolean updatePassword(Long userId, String oldPassword, String newPassword);
}
