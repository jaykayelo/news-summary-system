package com.summary.common;

import javax.servlet.http.HttpServletRequest;

/**
 * 当前登录用户上下文（由 JwtInterceptor 校验 Token 后写入 request attribute）
 *
 * <p>业务代码只从这里取身份，不再信任前端传来的 X-User-Id 之类的请求头。
 */
public final class AuthContext {

    public static final String ATTR_USER_ID = "currentUserId";
    public static final String ATTR_USERNAME = "currentUsername";
    public static final String ATTR_ROLE = "currentUserRole";

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_USER = "USER";

    private AuthContext() {}

    /** 当前用户ID；拦截器已保证受保护接口一定有值 */
    public static Long userId(HttpServletRequest request) {
        Object v = request.getAttribute(ATTR_USER_ID);
        if (v == null) {
            throw new UnauthorizedException("请先登录");
        }
        return (Long) v;
    }

    public static String username(HttpServletRequest request) {
        Object v = request.getAttribute(ATTR_USERNAME);
        return v == null ? null : v.toString();
    }

    public static boolean isAdmin(HttpServletRequest request) {
        return ROLE_ADMIN.equals(request.getAttribute(ATTR_ROLE));
    }

    /** 未登录异常，由全局异常处理器转成 HTTP 401 */
    public static class UnauthorizedException extends RuntimeException {
        public UnauthorizedException(String message) { super(message); }
    }
}
