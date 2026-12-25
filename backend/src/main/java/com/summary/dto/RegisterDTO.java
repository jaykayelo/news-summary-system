package com.summary.dto;

import lombok.Data;

import javax.validation.constraints.Email;
import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;

/**
 * 注册 / 管理员申请请求
 *
 * <p>只接收这几个字段；角色、状态由后端决定，前端传 role=1 无效。
 * 管理员需走 /admin-apply/apply 提交申请，由已有管理员审核。
 */
@Data
public class RegisterDTO {

    @NotBlank(message = "用户名不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_\\u4e00-\\u9fa5]{3,20}$", message = "用户名为3-20位字母、数字、下划线或汉字")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 32, message = "密码长度为6-32位")
    private String password;

    @Size(max = 50, message = "姓名不能超过50字")
    private String realName;

    @Email(message = "邮箱格式不正确")
    @Size(max = 100)
    private String email;

    /** 仅管理员申请使用 */
    @Size(max = 500, message = "申请理由不能超过500字")
    private String reason;
}
