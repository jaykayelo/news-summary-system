package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 公告实体类
 *
 * <p>对应论文 表4-5：系统公告表（t_announcement）
 */
@Data
@TableName("t_announcement")
public class Announcement implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 公告标题 */
    private String title;

    /** 公告内容（支持HTML） */
    private String content;

    /** 发布者ID */
    private Long publisherId;

    /** 发布者名称 */
    private String publisherName;

    /** 状态：0=草稿，1=已发布，2=已撤回 */
    private Integer status;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
