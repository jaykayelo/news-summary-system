package com.summary.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.summary.common.JwtUtil;
import com.summary.dto.LoginRequest;
import com.summary.entity.User;
import com.summary.mapper.UserMapper;
import com.summary.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 用户服务实现
 *
 * <p>对应论文§5.1.1节：用户登录与注册
 */
@Service
public class UserServiceImpl implements UserService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private BCryptPasswordEncoder passwordEncoder;

    @Override
    public String login(LoginRequest request) {
        // 1. 查询用户
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>()
                        .eq(User::getUsername, request.getUsername())
                        .eq(User::getDeleted, 0)
        );

        if (user == null) {
            throw new RuntimeException("用户不存在");
        }

        // 2. 验证密码
        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new RuntimeException("密码错误");
        }

        // 3. 检查状态
        if (user.getStatus() != null && user.getStatus() == 1) {
            throw new RuntimeException("账号已被禁用，请联系管理员");
        }

        // 4. 生成JWT Token
        String role = user.getRole() != null && user.getRole() == 1 ? "ADMIN" : "USER";
        return JwtUtil.generateToken(user.getId(), user.getUsername(), role);
    }

    @Override
    public Long register(User user) {
        // 检查用户名是否已存在
        User exist = getByUsername(user.getUsername());
        if (exist != null) {
            throw new RuntimeException("用户名已存在");
        }

        // 密码加密
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        // 管理员注册：校验注册密钥，role=1；普通用户默认 role=0
        if (user.getRole() != null && user.getRole() == 1) {
            String adminKey = user.getAdminKey();
            if (adminKey == null || !adminKey.equals("admin2026")) {
                throw new RuntimeException("管理员注册密钥错误");
            }
            user.setRole(1);
        } else {
            user.setRole(0);
        }
        user.setStatus(0);

        userMapper.insert(user);
        return user.getId();
    }

    @Override
    public User getById(Long id) {
        return userMapper.selectById(id);
    }

    @Override
    public User getByUsername(String username) {
        return userMapper.selectOne(
                new LambdaQueryWrapper<User>()
                        .eq(User::getUsername, username)
                        .eq(User::getDeleted, 0)
        );
    }

    @Override
    public boolean updatePassword(Long userId, String oldPassword, String newPassword) {
        User user = userMapper.selectById(userId);
        if (user == null) throw new RuntimeException("用户不存在");
        if (!passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new RuntimeException("原密码错误");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        return userMapper.updateById(user) > 0;
    }
}
