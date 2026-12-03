package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 摘要记录实体（对应论文 表4-2：t_summary_record）
 *
 * <p>系统唯一的摘要记录表：生成、历史列表、详情回放、评分、导出都读写这张表。
 * 原先另有一张 history 表，两边数据会对不上，已合并（见 docs/migrations）。
 */
@Data
@TableName("t_summary_record")
public class SummaryRecord implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String title;

    private String originalText;

    private Integer originalLength;

    private String summaryText;

    private Integer summaryLength;

    private Integer sentenceCount;

    /** 算法参数 JSON */
    private String algorithmParams;

    /** 关键词，逗号分隔（列表展示用） */
    private String keywords;

    private Long processTime;

    /** 压缩率（百分比，如 32.5 表示 32.5%） */
    private Double compressionRatio;

    private String category;

    /** 用户评分 1-5，未评分为 null */
    private Integer score;

    /** 算法完整输出 JSON（句子得分、关键词、相似度矩阵），详情页据此回放可视化 */
    @JsonIgnore
    private String resultJson;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
