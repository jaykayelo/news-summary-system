package com.summary.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.summary.common.AuthContext;
import com.summary.common.JwtUtil;
import com.summary.common.Result;
import com.summary.entity.User;
import com.summary.mapper.UserMapper;
import io.jsonwebtoken.Claims;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;

/**
 * JWT认证拦截器（对应论文§5.3节：接口访问控制）
 *
 * <ol>
 *   <li>只认 {@code Authorization: Bearer <token>}，签名或过期不通过返回 401</li>
 *   <li>按 Token 中的用户ID回查数据库：账号被删除或禁用立即失效，角色以数据库为准</li>
 *   <li>管理接口（见 {@link #ADMIN_PATTERNS}）要求管理员角色，否则返回 403</li>
 * </ol>
 */
@Component
public class JwtInterceptor implements HandlerInterceptor {

    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final AntPathMatcher MATCHER = new AntPathMatcher();

    /** 仅管理员可访问的接口（路径不含 context-path /api） */
    static final List<String> ADMIN_PATTERNS = Arrays.asList(
            "/admin/**",
            "/admin-apply/page",
            "/admin-apply/review/**",
            "/operation-log/**"
    );

    @Autowired
    private UserMapper userMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String header = request.getHeader(JwtUtil.HEADER_NAME);
        if (header == null || !header.startsWith(JwtUtil.TOKEN_PREFIX)) {
            writeError(response, 401, "请先登录");
            return false;
        }
        String token = header.substring(JwtUtil.TOKEN_PREFIX.length()).trim();
        Claims claims = JwtUtil.parseToken(token);
        if (claims == null || claims.getExpiration() == null || !JwtUtil.validateToken(token)) {
            writeError(response, 401, "登录状态已失效，请重新登录");
            return false;
        }

        Object rawId = claims.get("userId");
        if (!(rawId instanceof Number)) {
            writeError(response, 401, "登录状态已失效，请重新登录");
            return false;
        }
        Long userId = ((Number) rawId).longValue();

        // 回查数据库：删除/禁用/改角色立即生效
        User user = userMapper.selectById(userId);
        if (user == null || (user.getStatus() != null && user.getStatus() == 1)) {
            writeError(response, 401, "账号不存在或已被禁用");
            return false;
        }
        String role = user.getRole() != null && user.getRole() == 1 ? AuthContext.ROLE_ADMIN : AuthContext.ROLE_USER;

        request.setAttribute(AuthContext.ATTR_USER_ID, userId);
        request.setAttribute(AuthContext.ATTR_USERNAME, user.getUsername());
        request.setAttribute(AuthContext.ATTR_ROLE, role);

        if (isAdminPath(request) && !AuthContext.ROLE_ADMIN.equals(role)) {
            writeError(response, 403, "需要管理员权限");
            return false;
        }
        return true;
    }

    /** 管理接口判定；违禁词的增删查也归管理员，检测接口 /banned-word/check 对普通用户开放 */
    static boolean isAdminPath(HttpServletRequest request) {
        String path = pathWithinApp(request);
        for (String p : ADMIN_PATTERNS) {
            if (MATCHER.match(p, path)) return true;
        }
        // /admin-apply/{id} 的查看与删除
        if (MATCHER.match("/admin-apply/{id}", path) && !"/admin-apply/apply".equals(path)) return true;
        // 违禁词管理（除检测外）
        if (path.startsWith("/banned-word") && !"/banned-word/check".equals(path)) return true;
        return false;
    }

    private static String pathWithinApp(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        return (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) ? uri.substring(ctx.length()) : uri;
    }

    private void writeError(HttpServletResponse response, int code, String message) throws Exception {
        response.setStatus(code);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(objectMapper.writeValueAsString(Result.error(code, message)));
    }
}
