package com.eleven.studyroom.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 登录成功响应（契约 C02）。
 *
 * <p>accessToken 有效期 2 小时，载荷含 aud=c / uid / tokenVersion / exp；
 * refreshToken 有效期 7 天。前端展示用 id，<b>鉴权一律以 token 里的 uid 为准</b>。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class LoginVO {

    private Long id;

    private String username;

    private String name;

    private String accessToken;

    private String refreshToken;
}
