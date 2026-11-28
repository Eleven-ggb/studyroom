package com.eleven.studyroom.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 401 处理器：未认证（token 缺失 / 无效 / 过期 / 版本不符 / 账号已不存在）。
 *
 * <p>触发场景：</p>
 * <ul>
 *   <li>过滤器解析 token 失败后通过 request attribute 传入 {@link AuthFailure}；</li>
 *   <li>未携带 token 访问需登录接口 → 由 Spring Security 授权阶段抛出，attribute 为空，走默认文案。</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AuthenticationEntryPointImpl implements AuthenticationEntryPoint {

    /** 默认文案：与契约 2.3「401 → 前端清 token 跳登录」配套 */
    private static final String DEFAULT_MSG = "登录状态已失效，请重新登录";

    private final ObjectMapper objectMapper;

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        AuthFailure failure = (AuthFailure) request.getAttribute(AuthFailure.ATTR);
        if (failure == null) {
            failure = AuthFailure.unauthorized(DEFAULT_MSG);
        }
        log.info("[401] {} {} code={} msg={}", request.getMethod(), request.getRequestURI(),
                failure.code(), failure.msg());
        SecurityResponseWriter.write(objectMapper, response, failure);
    }
}
