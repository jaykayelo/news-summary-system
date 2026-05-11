package com.summary.controller;

import com.summary.common.JwtUtil;
import com.summary.common.Result;
import com.summary.dto.LoginRequest;
import com.summary.entity.User;
import com.summary.service.UserService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;
import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器
 *
 * <p>对应论文§5.1.1节：用户登录与注册功能
 * <p>提供登录、注册、Token验证等接口
 */
@RestController
@RequestMapping("/auth")
@Api(tags = "用户认证接口")
public class AuthController {

    @Autowired
    private UserService userService;

    /**
     * 用户登录
     *
     * <p>对应论文§5.1.1：登录流程
     * <p>POST /api/auth/login
     *
     * @param request 登录请求（username + password）
     * @return JWT Token + 用户信息
     */
    @PostMapping("/login")
    @ApiOperation("用户登录")
    public Result<Map<String, Object>> login(@Validated @RequestBody LoginRequest request) {
        try {
            String token = userService.login(request);
            User user = userService.getByUsername(request.getUsername());

            Map<String, Object> data = new HashMap<>();
            data.put("token", JwtUtil.TOKEN_PREFIX + token);
            data.put("userId", user.getId());
            data.put("username", user.getUsername());
            data.put("realName", user.getRealName());
            data.put("role", user.getRole() != null && user.getRole() == 1 ? "admin" : "user");

            return Result.success("登录成功", data);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 用户注册
     *
     * <p>POST /api/auth/register
     */
    @PostMapping("/register")
    @ApiOperation("用户注册")
    public Result<?> register(@Validated @RequestBody User user) {
        try {
            Long userId = userService.register(user);
            return Result.success("注册成功，请登录", userId);
        } catch (RuntimeException e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取当前用户信息
     *
     * <p>GET /api/auth/info
     * <p>从JWT中解析用户信息（无需查库）
     */
    @GetMapping("/info")
    @ApiOperation("获取当前用户信息")
    public Result<Map<String, Object>> getUserInfo(HttpServletRequest request) {
        Map<String, Object> data = new HashMap<>();
        data.put("userId", request.getAttribute("currentUserId"));
        data.put("username", request.getAttribute("currentUsername"));
        data.put("role", request.getAttribute("currentUserRole"));
        return Result.success(data);
    }

    /**
     * 修改密码
     *
     * <p>PUT /api/auth/password
     * <p>校验旧密码正确性后更新为新密码
     */
    @PutMapping("/password")
    @ApiOperation("修改密码")
    public Result<?> updatePassword(@RequestBody Map<String, String> body, HttpServletRequest request) {
        try {
            Long userId = (Long) request.getAttribute("currentUserId");
            if (userId == null) {
                return Result.error("请先登录");
            }
            String oldPwd = body.getOrDefault("oldPassword", "");
            String newPwd = body.getOrDefault("newPassword", "");
            if (oldPwd.isEmpty() || newPwd.isEmpty()) {
                return Result.error("密码不能为空");
            }
            boolean ok = userService.updatePassword(userId, oldPwd, newPwd);
            if (ok) {
                return Result.success("密码修改成功");
            } else {
                return Result.error("旧密码错误");
            }
        } catch (Exception e) {
            return Result.error("密码修改失败：" + e.getMessage());
        }
    }
}
