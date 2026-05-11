package com.summary.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;
import java.time.LocalDateTime;

/**
 * 操作日志实体类
 */
@Data
@TableName("t_operation_log")
public class OperationLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人ID */
    private Long operatorId;

    /** 操作人名称 */
    private String operatorName;

    /** 操作类型: LOGIN/LOGOUT/SUMMARIZE/USER_MGMT/CONTENT_MGMT/SYSTEM */
    private String action;

    /** 操作描述 */
    private String description;

    /** IP地址 */
    private String ipAddress;

    /** 请求方法 */
    private String method;

    /** 请求URL */
    private String url;

    /** 请求参数 */
    private String params;

    /** 创建时间 */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
