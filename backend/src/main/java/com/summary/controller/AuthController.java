package com.summary.controller;

import com.summary.common.AuthContext;
import com.summary.common.JwtUtil;
import com.summary.common.Result;
import com.summary.dto.LoginRequest;
import com.summary.dto.RegisterDTO;
import com.summary.entity.User;
import com.summary.service.UserService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.HashMap;
import java.util.Map;

/**
 * 认证控制器（论文§5.1.1）
 *
 * <ul>
 *   <li>POST /auth/login     登录（白名单）</li>
 *   <li>POST /auth/register  普通用户注册（白名单）；管理员走 /admin-apply/apply</li>
 *   <li>GET  /auth/info      当前用户（以数据库为准）</li>
 *   <li>PUT  /auth/password  修改密码</li>
 * </ul>
 */
@RestController
@RequestMapping("/auth")
@Api(tags = "用户认证接口")
public class AuthController {

    @Autowired
    private UserService userService;

    @PostMapping("/login")
    @ApiOperation("用户登录")
    public Result<Map<String, Object>> login(@Validated @RequestBody LoginRequest request) {
        String token = userService.login(request);
        User user = userService.getByUsername(request.getUsername());
        Map<String, Object> data = new HashMap<>();
        data.put("token", JwtUtil.TOKEN_PREFIX + token);
        data.put("userId", user.getId());
        data.put("username", user.getUsername());
        data.put("realName", user.getRealName());
        data.put("nickname", user.getNickname());
        data.put("role", user.getRole() != null && user.getRole() == 1 ? "admin" : "user");
        return Result.success("登录成功", data);
    }

    @PostMapping("/register")
    @ApiOperation("用户注册")
    public Result<Long> register(@Validated @RequestBody RegisterDTO dto) {
        return Result.success("注册成功，请登录", userService.register(dto));
    }

    @GetMapping("/info")
    @ApiOperation("获取当前用户信息")
    public Result<Map<String, Object>> info(HttpServletRequest request) {
        return Result.success(userService.profile(AuthContext.userId(request)));
    }

    @PutMapping("/password")
    @ApiOperation("修改密码")
    public Result<?> updatePassword(@RequestBody Map<String, String> body, HttpServletRequest request) {
        userService.updatePassword(AuthContext.userId(request),
                body.getOrDefault("oldPassword", ""), body.getOrDefault("newPassword", ""));
        return Result.success("密码修改成功", null);
    }
}
