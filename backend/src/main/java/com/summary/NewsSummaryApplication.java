package com.summary;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 新闻摘要系统 - 应用启动类
 * 
 * <p>基于改进TextRank算法的新闻摘要自动生成系统
 * <p>对应论文：第3章 系统设计、第5章 系统实现
 * 
 * <h2>技术架构（论文§4.1 系统总体架构）：</h2>
 * <ul>
 *   <li>前端：Vue 3 + Element Plus + ECharts 5</li>
 *   <li>后端：Spring Boot 2.7 + MyBatis-Plus + MySQL 8.0</li>
 *   <li>算法：Python TextRank（位置权重+TF-IDF加权）</li>
 * </ul>
 *
 * @author 毕业设计
 * @version 1.0.0
 */
@SpringBootApplication(exclude = {org.springframework.boot.autoconfigure.security.servlet.SecurityAutoConfiguration.class})
@MapperScan("com.summary.mapper")  // MyBatis Mapper接口扫描路径
public class NewsSummaryApplication {

    public static void main(String[] args) {
        SpringApplication.run(NewsSummaryApplication.class, args);
        System.out.println("========================================");
        System.out.println("  新闻摘要系统启动成功！");
        System.out.println("  地址: http://localhost:8080/api");
        System.out.println("  API文档: http://localhost:8080/api/doc.html");
        System.out.println("========================================");
    }
}
