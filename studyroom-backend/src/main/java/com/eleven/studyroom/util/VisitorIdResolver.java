package com.eleven.studyroom.util;

import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.security.UserContext;
import jakarta.servlet.http.HttpServletRequest;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 访客标识解析 —— 浏览去重键（契约 2.8）。
 *
 * <p><b>规则：</b>登录取 uid；未登录取 IP + UA 摘要。</p>
 *
 * <p><b>为什么未登录要用摘要而不是直接拼明文：</b>{@code view_record.visitor_id} 是
 * varchar(64)，而「IP + UA」动辄两三百字符，直接拼会超长被 MySQL 严格模式拒绝；
 * 摘要还能顺带避免把用户 UA 明文落库（属于可识别信息）。这里取 SHA-256 前 32 位十六进制，
 * 碰撞概率对「单站日活级别的去重」完全够用。</p>
 *
 * <p><b>为什么加 {@code a:} 前缀：</b>登录态写的是纯数字 uid，未登录写 {@code a:xxxx}。
 * 不区分的话，理论上存在「摘要恰好是纯数字」与某个 uid 撞车的可能，加前缀后两个空间永久隔离。</p>
 *
 * <p><b>已知局限：</b>同一 NAT 出口 + 同一浏览器版本的多个匿名用户会被算作同一访客，
 * 当天只计一次阅读量。这是契约选定的口径（不引入 cookie 指纹），宁可少计也不重复计。</p>
 */
public final class VisitorIdResolver {

    /** 匿名访客前缀 */
    private static final String ANONYMOUS_PREFIX = "a:";
    /** 摘要保留长度（hex 字符数），16 字节足够且不超过列宽 */
    private static final int DIGEST_LENGTH = 32;

    private VisitorIdResolver() {
    }

    /**
     * 解析当前请求的访客标识。
     *
     * @param request 当前请求（用于取 IP / User-Agent）
     * @return 登录用户为 uid 字符串，匿名为 {@code a:<sha256 前 32 位>}
     */
    public static String resolve(HttpServletRequest request) {
        LoginUser loginUser = UserContext.get();
        if (loginUser != null && !loginUser.isAdmin() && loginUser.getId() != null) {
            return String.valueOf(loginUser.getId());
        }
        String ip = WebUtils.getClientIp(request);
        String userAgent = request.getHeader("User-Agent");
        String raw = (ip == null ? "" : ip) + "|" + (userAgent == null ? "" : userAgent);
        return ANONYMOUS_PREFIX + sha256Hex(raw).substring(0, DIGEST_LENGTH);
    }

    /**
     * SHA-256 转十六进制小写。
     *
     * <p>JDK 保证 SHA-256 一定存在，{@code NoSuchAlgorithmException} 属于理论不可达；
     * 真发生也只能降级成明文（长度会超列宽），所以直接抛 {@link IllegalStateException}
     * 让问题暴露在启动期而不是悄悄写脏数据。</p>
     */
    private static String sha256Hex(String raw) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(bytes.length * 2);
            for (byte b : bytes) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JVM 不支持 SHA-256", e);
        }
    }
}
