package com.eleven.studyroom.util;

import com.eleven.studyroom.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 签发与解析工具。
 *
 * <p><b>载荷口径（接口文档 2.5，必须严格遵守）：</b></p>
 * <ul>
 *   <li>{@code aud}：端类型，C 端 {@code c} / B 端 {@code b}，用于跨端隔离</li>
 *   <li>{@code uid}：C 端用户 id（管理员用 {@code aid}）—— <b>禁止用通用 id 承载身份</b></li>
 *   <li>{@code tokenVersion}：与库中 user.token_version 比对，实现「改密/登出/封禁即全端失效」</li>
 *   <li>{@code exp}：过期时间</li>
 *   <li>{@code typ}：access / refresh（本实现额外加的自定义声明，用于拒绝「拿 refreshToken 当 accessToken 用」）</li>
 * </ul>
 *
 * <p><b>注意：</b>本类只负责签发/解析，不负责拦截。鉴权过滤器在下一阶段实现，
 * 届时按 2.5 的顺序判定：验签+有效期(401) → 实时查状态(403+1003/1005/1006) → tokenVersion(401)。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtUtil {

    /** C 端 aud */
    public static final String AUD_USER = "c";
    /** B 端 aud */
    public static final String AUD_ADMIN = "b";

    /** 用户 id 声明 */
    public static final String CLAIM_UID = "uid";
    /** 管理员 id 声明 */
    public static final String CLAIM_AID = "aid";
    /** 令牌版本声明 */
    public static final String CLAIM_TOKEN_VERSION = "tokenVersion";
    /** 令牌类型声明（自定义） */
    public static final String CLAIM_TYPE = "typ";
    /** accessToken 类型值 */
    public static final String TYPE_ACCESS = "access";
    /** refreshToken 类型值 */
    public static final String TYPE_REFRESH = "refresh";

    /** HS256 最小密钥长度（字节） */
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties jwtProperties;

    /** 由 secret 派生的 HMAC 密钥，初始化一次复用 */
    private SecretKey secretKey;

    @PostConstruct
    public void init() {
        String secret = jwtProperties.getSecret();
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("jwt.secret 未配置，请检查 application.yml");
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < MIN_SECRET_BYTES) {
            throw new IllegalStateException(
                    "jwt.secret 长度不足：HS256 要求至少 " + MIN_SECRET_BYTES + " 字节，当前 " + keyBytes.length + " 字节");
        }
        this.secretKey = Keys.hmacShaKeyFor(keyBytes);
    }

    // ==================== 签发 ====================

    /**
     * 签发 C 端 accessToken（2 小时）。
     *
     * @param userId       用户 id
     * @param tokenVersion 库中当前令牌版本
     */
    public String createAccessToken(Long userId, int tokenVersion) {
        return buildToken(userId, CLAIM_UID, AUD_USER, tokenVersion, TYPE_ACCESS, jwtProperties.getAccessExpiration());
    }

    /**
     * 签发 C 端 refreshToken（7 天）。
     *
     * @param userId       用户 id
     * @param tokenVersion 库中当前令牌版本
     */
    public String createRefreshToken(Long userId, int tokenVersion) {
        return buildToken(userId, CLAIM_UID, AUD_USER, tokenVersion, TYPE_REFRESH, jwtProperties.getRefreshExpiration());
    }

    /**
     * 签发 B 端 accessToken（2 小时）。
     *
     * <p>契约 B01：<b>B 端没有 refreshToken</b>，过期只能重新登录，故此处只提供 access。</p>
     *
     * @param adminId      管理员 id（载荷字段为 aid，不是 uid）
     * @param tokenVersion 库中当前令牌版本
     */
    public String createAdminAccessToken(Long adminId, int tokenVersion) {
        return buildToken(adminId, CLAIM_AID, AUD_ADMIN, tokenVersion, TYPE_ACCESS, jwtProperties.getAccessExpiration());
    }

    private String buildToken(Long id, String idClaim, String aud, int tokenVersion, String type, long ttlMillis) {
        if (ttlMillis <= 0) {
            throw new IllegalArgumentException("token 有效期必须大于 0，当前=" + ttlMillis);
        }
        Date now = new Date();
        Date expiration = new Date(now.getTime() + ttlMillis);

        return Jwts.builder()
                // sub 放 id 的字符串形式，便于排查；业务取值一律用 uid/aid 声明
                .subject(String.valueOf(id))
                // aud 用 claim 直接写入，序列化为 JSON 字符串 "aud":"c"（而非数组），与契约字面一致
                .claim("aud", aud)
                .claim(idClaim, id)
                .claim(CLAIM_TOKEN_VERSION, tokenVersion)
                .claim(CLAIM_TYPE, type)
                .issuedAt(now)
                .expiration(expiration)
                // 显式锁定 HS256：若不指定，jjwt 会按密钥长度自动选择
                // （32~47 字节→HS256、48~63→HS384、≥64→HS512），
                // 一旦以后换了个更长的 secret，算法就悄悄变了，客户端若锁定算法会直接验签失败
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    // ==================== 解析 ====================

    /**
     * 解析并验签，同时校验有效期。
     *
     * @param token 原始 token（不含 Bearer 前缀）
     * @return 载荷
     * @throws JwtException 签名不合法、格式错误、已过期等
     */
    public Claims parse(String token) throws JwtException {
        return Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** 从请求头值中剥离前缀，取纯 token；无前缀时原样返回 */
    public String resolveToken(String headerValue) {
        if (headerValue == null || headerValue.isBlank()) {
            return null;
        }
        String prefix = jwtProperties.getTokenPrefix();
        if (prefix != null && !prefix.isEmpty() && headerValue.startsWith(prefix)) {
            return headerValue.substring(prefix.length()).trim();
        }
        return headerValue.trim();
    }

    /** 读取 uid（数字声明在 JSON 中可能是 Integer 或 Long，统一按 Number 处理） */
    public static Long readUid(Claims claims) {
        return readLong(claims, CLAIM_UID);
    }

    /** 读取 aid（B 端管理员 id） */
    public static Long readAid(Claims claims) {
        return readLong(claims, CLAIM_AID);
    }

    /** 读取 tokenVersion */
    public static Integer readTokenVersion(Claims claims) {
        Long value = readLong(claims, CLAIM_TOKEN_VERSION);
        return value == null ? null : value.intValue();
    }

    /** 读取令牌类型（access/refresh） */
    public static String readType(Claims claims) {
        Object value = claims.get(CLAIM_TYPE);
        return value == null ? null : value.toString();
    }

    /** 读取 aud（端类型 c/b） */
    public static String readAud(Claims claims) {
        Object value = claims.get("aud");
        if (value == null) {
            return null;
        }
        // 兼容 aud 被写成数组的情况
        if (value instanceof java.util.Collection<?> collection) {
            return collection.isEmpty() ? null : String.valueOf(collection.iterator().next());
        }
        return value.toString();
    }

    private static Long readLong(Claims claims, String name) {
        Object value = claims.get(name);
        if (value == null) {
            return null;
        }
        if (value instanceof Number number) {
            return number.longValue();
        }
        try {
            return Long.valueOf(value.toString());
        } catch (NumberFormatException e) {
            log.warn("[JWT] 声明 {} 不是合法数字：{}", name, value);
            return null;
        }
    }
}
