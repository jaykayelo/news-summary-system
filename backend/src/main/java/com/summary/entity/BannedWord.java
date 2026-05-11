package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 违禁词实体类
 *
 * <p>对应数据库表：t_banned_word
 */
@Data
@TableName("t_banned_word")
public class BannedWord implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 主键ID（自增）
     */
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;

    /**
     * 违禁词内容（唯一）
     */
    @TableField("word")
    private String word;

    /**
     * 创建时间
     */
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    @TableField(value = "create_time", fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间（数据库暂无此列，标记为不存在）
     */
    @TableField(exist = false)
    private LocalDateTime updateTime;
}
