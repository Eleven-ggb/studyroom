package com.eleven.studyroom.security;

import com.eleven.studyroom.common.Result;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 鉴权失败响应的统一输出（过滤器链内使用，绕过 @RestControllerAdvice）。
 *
 * <p>必须显式设置 UTF-8：Windows 平台默认 GBK，不设会导致中文 msg 乱码。</p>
 */
final class SecurityResponseWriter {

    private SecurityResponseWriter() {
    }

    static void write(ObjectMapper objectMapper, HttpServletResponse response, AuthFailure failure) throws IOException {
        response.setStatus(failure.status().value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        // 401/403 不允许被缓存，避免代理把「已封禁」的响应缓存后影响解封后的请求
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getWriter().write(objectMapper.writeValueAsString(
                Result.error(failure.code(), failure.msg())));
        response.getWriter().flush();
    }
}
