package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改密码请求（契约 C05）。
 *
 * <p>长度规则与注册保持一致（6-20），否则会出现「注册能设、改密设不回去」的割裂。
 * 校验失败统一 400 + code=0；旧密码不匹配才是业务码 1004（HTTP 200）。</p>
 */
@Data
public class ChangePasswordDTO {

    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    @NotBlank(message = "请输入新密码")
    @Size(min = 6, max = 20, message = "新密码需为 6-20 个字符")
    private String newPassword;
}
