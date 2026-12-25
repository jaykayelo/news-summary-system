package com.summary.config;

import com.summary.common.JwtUtil;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import javax.annotation.PostConstruct;

/**
 * Web MVC配置类：跨域、JWT拦截器注册（对应论文§5.3节：接口访问控制）
 *
 * <p>注意：拦截路径是相对 context-path（/api）之后的路径。
 * 旧版写的 "/api/**" 永远匹配不到，导致拦截器从未生效。
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${jwt.secret}")
    private String jwtSecret;

    @Value("${jwt.expiration}")
    private long jwtExpiration;

    /** 允许跨域的前端来源，逗号分隔（默认本机 Vite 开发端口） */
    @Value("${app.cors.allowed-origins:http://localhost:8089,http://127.0.0.1:8089,http://localhost:5173}")
    private String[] allowedOrigins;

    @Autowired
    private JwtInterceptor jwtInterceptor;

    /** 启动时把配置文件里的密钥注入 JwtUtil（旧版缺少 @PostConstruct，从未执行） */
    @PostConstruct
    public void init() {
        JwtUtil.init(jwtSecret, jwtExpiration);
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins(allowedOrigins)
                .allowedMethods("GET", "POST", "PUT", "DELETE", "OPTIONS")
                .allowedHeaders("*")
                .allowCredentials(true)
                .maxAge(3600);
    }

    /**
     * 白名单只保留：登录、注册、管理员申请提交、已发布公告、错误页。
     * 摘要生成、历史记录、抓取等全部需要登录。
     */
    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(jwtInterceptor)
                .addPathPatterns("/**")
                .excludePathPatterns(
                        "/auth/login",
                        "/auth/register",
                        "/admin-apply/apply",
                        "/announcement/list",
                        "/error"
                );
    }
}
