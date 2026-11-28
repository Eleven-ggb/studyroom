package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增管理员请求（契约 B06）。
 *
 * <p>长度上限对齐 {@code admin} 表 DDL（username 20 / name 50），密码规则与 C 端注册、
 * 改密保持一致（6-20）。新增账号的 {@code pwdChangeRequired} 由服务端强制置 1，
 * <b>不接受客户端传入</b> —— 否则可以创建一个永不强制改密的账号。</p>
 */
@Data
public class AdminCreateDTO {

    @NotBlank(message = "请输入用户名")
    @Size(min = 3, max = 20, message = "用户名需为 3-20 个字符")
    private String username;

    @NotBlank(message = "请输入密码")
    @Size(min = 6, max = 20, message = "密码需为 6-20 个字符")
    private String password;

    @NotBlank(message = "请输入姓名")
    @Size(max = 50, message = "姓名不能超过 50 个字符")
    private String name;
}
