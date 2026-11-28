package com.eleven.studyroom.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 注册成功响应（契约 C01：{@code { id, username, name }}，未登录态）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RegisterVO {

    private Long id;

    private String username;

    private String name;
}
