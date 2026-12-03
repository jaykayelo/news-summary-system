package com.summary.controller;

import com.summary.common.AuthContext;
import com.summary.common.Result;
import com.summary.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.util.Map;

/**
 * 个人中心（Profile.vue）：读取与修改自己的资料
 */
@RestController
@RequestMapping("/user")
public class ProfileController {

    @Autowired
    private UserService userService;

    @GetMapping("/profile")
    public Result<Map<String, Object>> get(HttpServletRequest request) {
        return Result.success(userService.profile(AuthContext.userId(request)));
    }

    @PutMapping("/profile")
    public Result<Map<String, Object>> update(@RequestBody Map<String, String> body, HttpServletRequest request) {
        return Result.success("资料已保存", userService.updateProfile(AuthContext.userId(request), body));
    }
}
