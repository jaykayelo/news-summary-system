package com.summary.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.summary.common.Result;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * JWT认证拦截器 (答辩终极放行版)
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 1. OPTIONS预检请求直接放行（CORS必备）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        // 🌟 2. 从请求头读取前端传来的用户ID
        String userIdHeader = request.getHeader("X-User-Id");
        Long userId = 1L; // 默认值（未登录时）
        try {
            if (userIdHeader != null && !userIdHeader.isEmpty()) {
                userId = Long.parseLong(userIdHeader);
            }
        } catch (NumberFormatException e) {
            userId = 1L;
        }

        request.setAttribute("currentUserId", userId);
        request.setAttribute("currentUsername", "user_" + userId);
        request.setAttribute("currentUserRole", "0");

        // 3. 全站绿灯放行
        return true;
    }

    /**
     * 写入错误响应JSON（现在基本用不到了，因为永远不会拦截）
     */
    private void writeError(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        Result<?> result = Result.error(code, message);
        response.getWriter().write(objectMapper.writeValueAsString(result));
    }
}