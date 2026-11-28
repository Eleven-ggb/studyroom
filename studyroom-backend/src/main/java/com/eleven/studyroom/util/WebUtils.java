package com.eleven.studyroom.util;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;

/**
 * Web 层小工具。
 */
public final class WebUtils {

    /** audit_log.ip 列宽上限 */
    private static final int IP_MAX_LENGTH = 64;

    private WebUtils() {
    }

    /**
     * 取真实客户端 IP。
     *
     * <p>生产环境经 Nginx 反代后 {@code getRemoteAddr()} 恒为 127.0.0.1，必须优先读代理头。
     * {@code X-Forwarded-For} 是逗号分隔的链路，第一段为客户端真实 IP。</p>
     *
     * <p><b>注意：</b>这些头可被伪造，仅用于审计展示，不可用于安全判定。</p>
     */
    public static String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(ip) && !"unknown".equalsIgnoreCase(ip)) {
            int comma = ip.indexOf(',');
            ip = comma > 0 ? ip.substring(0, comma) : ip;
        } else {
            ip = request.getHeader("X-Real-IP");
            if (!StringUtils.hasText(ip) || "unknown".equalsIgnoreCase(ip)) {
                ip = request.getRemoteAddr();
            }
        }
        if (!StringUtils.hasText(ip)) {
            return null;
        }
        ip = ip.trim();
        // 超长直接截断，避免 INSERT 时被 MySQL 严格模式拒绝
        return ip.length() > IP_MAX_LENGTH ? ip.substring(0, IP_MAX_LENGTH) : ip;
    }
}
