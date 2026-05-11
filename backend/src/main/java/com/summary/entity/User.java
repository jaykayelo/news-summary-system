package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户实体类
 *
 * <p>对应论文 表4-1：用户信息表（t_user）
 * <p>存储系统用户信息，支持管理员和普通用户两种角色
 */
@Data
@TableName("t_user")
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 用户ID（主键，自增） */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名（唯一，登录账号） */
    private String username;

    /** 密码（BCrypt加密存储） */
    private String password;

    /** 真实姓名 */
    private String realName;

    /** 邮箱 */
    private String email;

    /** 用户角色：0=普通用户，1=管理员 */
    private Integer role;

    /** 账户状态：0=正常，1=禁用 */
    private Integer status;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 更新时间（数据库暂无此列） */
    @TableField(exist = false)
    private LocalDateTime updateTime;

    /** 逻辑删除：0=未删除，1=已删除 */
    @TableLogic
    private Integer deleted;

    /** 管理员注册密钥（非数据库字段，仅用于注册接口传参） */
    @TableField(exist = false)
    private String adminKey;
}
