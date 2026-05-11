package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 摘要记录实体类
 *
 * <p>对应论文 表4-2：摘要生成记录表（t_summary_record）
 * <p>存储每次摘要生成的完整记录，包括输入文本、参数配置、结果等
 */
@Data
@TableName("t_summary_record")
public class SummaryRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 记录ID（主键，自增） */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户ID（外键→t_user.id） */
    private Long userId;

    /** 新闻标题（可选，用户手动输入） */
    private String title;

    /** 原始新闻文本内容（完整存储） */
    private String originalText;

    /** 原文字数 */
    private Integer originalLength;

    /** 生成的摘要文本 */
    private String summaryText;

    /** 摘要字数 */
    private Integer summaryLength;

    /** 提取的句子数量（2/3/5句模式） */
    private Integer sentenceCount;

    /** 算法参数JSON（相似度阈值、阻尼系数、位置权重等） */
    private String algorithmParams;

    /** 关键词列表（逗号分隔） */
    private String keywords;

    /** 处理耗时（毫秒） */
    private Long processTime;

    /** 压缩率（百分比） */
    private Double compressionRatio;

    /** 新闻类别（时政/科技/财经/体育/娱乐） */
    private String category;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
