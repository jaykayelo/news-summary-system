package com.summary.controller;

import com.summary.dto.LoginRequest;
import com.summary.entity.User;
import com.summary.service.UserService;
import com.summary.common.Result;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;

/**
 * 用户管理控制器
 *
 * <p>对应前端登录注册页面
 * <p>路由：/api/user/*
 *
 * <h2>接口列表：</h2>
 * <table>
 *   <tr><th>方法</th><th>路径</th><th>说明</th></tr>
 *   <tr><td>POST</td><td>/api/user/login</td><td>用户登录</td></tr>
 *   <tr><td>POST</td><td>/api/user/register</td><td>用户注册</td></tr>
 * </table>
 */
@RestController
@RequestMapping("/api/user")  // 注意：有 /api 前缀
public class UserController {

    @Autowired
    private UserService userService;

    /**
     * 用户登录
     * 前端请求：POST /api/user/login
     *
     * @param request 登录请求（username, password, role 可选）
     * @return 登录结果（包含 token、用户信息）
     */
    @PostMapping("/login")
    public Result<?> login(@RequestBody LoginRequest request) {
        // 1. 调用 Service 处理登录逻辑（返回 JWT token）
        String token = userService.login(request);
        
        // 2. 查询用户信息（用于返回给前端）
        User user = userService.getByUsername(request.getUsername());
        
        // 3. 构造返回数据
        java.util.Map<String, Object> data = new java.util.HashMap<>();
        data.put("token", token);
        data.put("user", user);
        
        return Result.success(data);
    }

    /**
     * 用户注册
     * 前端请求：POST /api/user/register
     *
     * @param user 用户注册信息
     * @return 注册结果
     */
    @PostMapping("/register")
    public Result<?> register(@RequestBody User user) {
        // 调用 Service 处理注册逻辑
        Long userId = userService.register(user);
        return Result.success("注册成功，用户ID：" + userId);
    }
}
