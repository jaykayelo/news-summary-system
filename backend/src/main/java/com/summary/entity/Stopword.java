package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 停用词实体类
 *
 * <p>对应论文 表4-3：停用词表（t_stopword）
 * <p>存储中文分词时需要过滤的停用词，支持自定义扩展
 */
@Data
@TableName("t_stopword")
public class Stopword implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 停用词ID（主键，自增） */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 停用词内容 */
    private String word;

    /** 词性标注（可选：名词/动词/助词等） */
    private String pos;

    /** 来源：0=系统默认，1=用户自定义 */
    private Integer source;

    /** 状态：0=启用，1=禁用 */
    private Integer status;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
