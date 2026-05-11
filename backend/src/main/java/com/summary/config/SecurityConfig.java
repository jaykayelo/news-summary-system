package com.summary.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

/**
 * 安全配置类
 *
 * <p>目标：提供 BCrypt 密码编码器，但关闭所有请求拦截
 * <p>因为咱们有自己的 JwtInterceptor 做认证，不需要 Spring Security 的拦截
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig extends WebSecurityConfigurerAdapter {

    /**
     * 🌟 核心配置：彻底关闭 Spring Security 的所有拦截功能
     * 这样 Spring Security 就只是个"工具人"，只提供 BCryptPasswordEncoder
     */
    @Override
    protected void configure(HttpSecurity http) throws Exception {
        http.cors().and()  // 🌟 必须开启跨域支持
            .csrf().disable()  // 禁用 CSRF（前后端分离不需要）
            .authorizeRequests()
                .antMatchers("/**").permitAll()  // 🌟 彻底放行所有路径
            .and()
            .sessionManagement().disable();  // 禁用 session 管理
    }

    /**
     * 🌟 这个 Bean 必须留着！
     * UserServiceImpl 里的 BCryptPasswordEncoder 就靠它注入
     */
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
