package com.summary.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("history") // 对应 MySQL 里的 history 表
public class History {
    @TableId(type = IdType.AUTO)
    private Integer id;

    private Long userId;            // 用户ID（用于数据隔离）
    private String originalText;    // 原文
    private String summaryText;     // 摘要
    private Double compressionRatio; // 压缩率
    private LocalDateTime createTime; // 生成时间
    private String category;         // 新闻类别（时政/科技/财经/体育/娱乐）
    private Integer score;           // 摘要评分（1-5星）
}
