package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 关键词实体类
 *
 * <p>对应论文 表4-6：关键词表（t_keyword）
 * <p>存储每次摘要生成提取的关键词及权重
 */
@Data
@TableName("t_keyword")
public class Keyword implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联的摘要记录ID */
    private Long recordId;

    /** 关键词文本 */
    private String word;

    /** 关键词权重（TF-IDF权重值） */
    private Double weight;

    /** 排名 */
    private Integer rank;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
