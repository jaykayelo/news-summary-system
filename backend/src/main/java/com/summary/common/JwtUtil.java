package com.summary.common;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * JWT工具类 - Token生成与解析
 *
 * <p>基于JWT（JSON Web Token）实现无状态用户认证
 * <p>对应论文§5.1.1节：用户登录认证流程
 *
 * <h2>认证流程：</h2>
 * <ol>
 *   <li>用户提交账号密码 → 后端验证 → 生成JWT返回</li>
 *   <li>后续请求携带Token → Filter拦截验证 → 放行/拒绝</li>
 *   <li>Token过期需重新登录获取新Token</li>
 * </ol>
 */
public class JwtUtil {

    /** JWT密钥（从配置文件读取，此处为默认值） */
    private static String SECRET = "NewsSummarySystemJwtSecretKey2026ForTextRankAlgorithmBasedNewsSummaryGeneration";

    /** Token有效期：24小时（毫秒） */
    private static long EXPIRATION = 86400000L;

    /** Token前缀 */
    public static final String TOKEN_PREFIX = "Bearer ";

    /** Header名称 */
    public static final String HEADER_NAME = "Authorization";

    /**
     * 设置密钥和过期时间
     */
    public static void init(String secret, long expiration) {
        SECRET = secret;
        EXPIRATION = expiration;
    }

    /**
     * 生成Token
     *
     * @param userId   用户ID
     * @param username 用户名
     * @param role     用户角色
     * @return JWT Token字符串
     */
    public static String generateToken(Long userId, String username, String role) {
        Map<String, Object> claims = new HashMap<>();
        claims.put("userId", userId);
        claims.put("username", username);
        claims.put("role", role);

        return Jwts.builder()
                .setClaims(claims)
                .setSubject(username)
                .setIssuedAt(new Date())
                .setExpiration(new Date(System.currentTimeMillis() + EXPIRATION))
                .signWith(SignatureAlgorithm.HS256, SECRET)
                .compact();
    }

    /**
     * 解析Token获取Claims
     *
     * @param token JWT Token
     * @return Claims对象，包含用户信息
     */
    public static Claims parseToken(String token) {
        try {
            return Jwts.parser()
                    .setSigningKey(SECRET)
                    .parseClaimsJws(token)
                    .getBody();
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * 从Token中获取用户ID
     */
    public static Long getUserId(String token) {
        Claims claims = parseToken(token);
        if (claims != null) {
            return claims.get("userId", Long.class);
        }
        return null;
    }

    /**
     * 从Token中获取用户名
     */
    public static String getUsername(String token) {
        Claims claims = parseToken(token);
        if (claims != null) {
            return claims.getSubject();
        }
        return null;
    }

    /**
     * 从Token中获取用户角色
     */
    public static String getRole(String token) {
        Claims claims = parseToken(token);
        if (claims != null) {
            return claims.get("role", String.class);
        }
        return null;
    }

    /**
     * 验证Token是否有效（未过期且签名正确）
     *
     * @param token JWT Token
     * @return true=有效，false=无效或已过期
     */
    public static boolean validateToken(String token) {
        try {
            Claims claims = parseToken(token);
            return claims != null && !claims.getExpiration().before(new Date());
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * 检查Token是否即将过期（剩余时间<1小时）
     */
    public static boolean isTokenExpiringSoon(String token) {
        Claims claims = parseToken(token);
        if (claims == null) return true;
        long remaining = claims.getExpiration().getTime() - System.currentTimeMillis();
        return remaining < 3600000; // 小于1小时
    }
}
