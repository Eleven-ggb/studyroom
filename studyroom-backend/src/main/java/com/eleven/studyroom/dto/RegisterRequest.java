package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 用户注册请求（契约 C01：POST /api/users/register）。
 *
 * <p>校验失败统一走 HTTP 400 + code=0（参数校验类错误不占用业务码），
 * message 直接作为前端 toast 文案，所以写得可直接展示。</p>
 */
@Data
public class RegisterRequest {

    /** 用户名：3-20 字符，全表唯一 */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名需为 3-20 个字符")
    private String username;

    /** 密码：6-20 字符，后端 bcrypt(cost=12) 存储 */
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 20, message = "密码需为 6-20 个字符")
    private String password;

    /**
     * 手机号：可空；填则必须 11 位。
     * 正则允许空串，避免前端传 "" 时被判定为格式错误。
     */
    @Pattern(regexp = "^$|^1\\d{10}$", message = "手机号格式不正确")
    private String phone;
}
