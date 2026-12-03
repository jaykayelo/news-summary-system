package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 用户实体类（对应论文 表4-1：用户信息表 t_user）
 */
@Data
@TableName("t_user")
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名（唯一，登录账号） */
    private String username;

    /** 密码（BCrypt加密存储）；只允许写入，任何接口都不会把它返回给前端 */
    @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
    private String password;

    private String realName;

    private String email;

    /** 昵称（个人中心可改） */
    private String nickname;

    /** 头像地址（个人中心可改） */
    private String avatarUrl;

    /** 手机号（个人中心可改，可为空） */
    private String phone;

    /** 用户角色：0=普通用户，1=管理员 */
    private Integer role;

    /** 账户状态：0=正常，1=禁用 */
    private Integer status;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /** 逻辑删除：0=未删除，1=已删除 */
    @TableLogic
    @JsonProperty(access = JsonProperty.Access.READ_ONLY)
    private Integer deleted;
}
