package com.eleven.studyroom.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 管理员登录响应（契约 B01）。
 *
 * 注意：B 端不签发 refreshToken，过期只能重新登录，故这里只有 accessToken。
 * 前端依据 pwdChangeRequired 决定是否跳强制改密页。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminLoginVO {

    private Long id;

    private String username;

    private String name;

    /** 1 启用 / 0 停用 */
    private Integer adminStatus;

    /** 1 需强制改密 / 0 正常 */
    private Integer pwdChangeRequired;

    private String accessToken;
}
