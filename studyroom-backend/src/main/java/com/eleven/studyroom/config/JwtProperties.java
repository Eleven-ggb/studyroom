package com.eleven.studyroom.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * JWT 配置项（application.yml 的 {@code jwt.*}）。
 *
 * <p>有效期口径对齐接口文档 C02/C03：<b>accessToken 2 小时、refreshToken 7 天</b>。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "jwt")
public class JwtProperties {

    /**
     * 签名密钥。HS256 要求 ≥ 256 bit（32 字节），否则启动即失败。
     * 生产环境通过环境变量注入（JWT_SECRET），不入仓。
     */
    private String secret;

    /** accessToken 有效期（毫秒），默认 2 小时 */
    private long accessExpiration = 2 * 60 * 60 * 1000L;

    /** refreshToken 有效期（毫秒），默认 7 天 */
    private long refreshExpiration = 7 * 24 * 60 * 60 * 1000L;

    /** 携带 token 的请求头名 */
    private String header = "Authorization";

    /** token 前缀，注意末尾有一个空格 */
    private String tokenPrefix = "Bearer ";
}
