package com.eleven.studyroom.vo;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 令牌对（契约 C03 续期响应：新 accessToken + 新 refreshToken，载荷版本均为 N+1）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TokenPairVO {

    private String accessToken;

    private String refreshToken;
}
