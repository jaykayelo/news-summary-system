package com.summary.config;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import com.summary.common.JwtUtil;
//import com.summary.interceptor.JwtInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Web MVC配置类
 *
 * <p>配置跨域、JWT拦截器注册等
 * <p>对应论文§5.3节：接口访问控制
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    @Autowired
    private JwtInterceptor jwtInterceptor;  // 🌟 注入 JWT 拦截器

    /**
     * 初始化JWT工具类的密钥
     */
    public void init() {
        JwtUtil.init(jwtSecret, jwtExpiration);
    }

    /**
     * 跨域配置（允许前端Vue项目访问）
     */
    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    /**
     * 注册JWT拦截器
     *
     * <p>白名单路径不需要认证：
     * <ul>
     *   <li>/api/auth/* - 登录/注册</li>
     *   <li>/api/history/** - 历史记录（已放行）</li>
     *   <li>/api/core/summarize - 摘要生成（已放行）</li>
     *   <li>API文档相关 - 放行</li>
     * </ul>
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 🌟 注册 JWT 拦截器
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/api/**")                    // 拦截所有 API
                .excludePathPatterns(
                        "/api/auth/login",                     // 登录接口
                        "/api/auth/register",                  // 注册接口
                        "/api/auth/captcha",                   // 验证码
                        "/api/doc.html",                       // Knife4j文档
                        "/api/swagger-resources/**",
                        "/api/webjars/**",
                        "/api/v2/api-docs",
                        "/api/v2/api-docs-ext",
                        "/api/favicon.ico",
                        "/api/druid/**",                       // Druid监控
                        "/api/history/**",                     // 历史记录接口
                        "/api/core/summarize"                  // 摘要生成接口
                );
    }
}
