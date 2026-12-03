package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 管理员注册申请实体类
 *
 * <p>对应数据库表 t_admin_apply
 * <p>存储管理员注册申请信息，支持审核流程
 */
@Data
@TableName("t_admin_apply")
public class AdminApply implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 申请ID（主键，自增） */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名（唯一） */
    private String username;
    /** 密码（BCrypt）；只写不读 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    /** 真实姓名 */
    private String realName;

    /** 邮箱 */
    private String email;

    /** 申请理由 */
    private String reason;

    /** 状态：0=待审核，1=已通过，2=已拒绝 */
    private Integer status;

    /** 审核人ID */
    private Long reviewerId;

    /** 审核备注 */
    private String reviewNote;

    /** 申请时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime applyTime;

    /** 审核时间 */
    private LocalDateTime reviewTime;
}
