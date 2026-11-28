package com.eleven.studyroom.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 403 处理器：越权访问 / 跨端调用 / 封禁 / 管理员停用 / 首登强改密。
 *
 * <p><b>业务码透传：</b>优先读取 request 中的 {@link AuthFailure}，
 * 因此 1003/1005/1006 能原样返回给前端；只有纯粹的角色不匹配（如 C 端用户带着
 * ROLE_USER 去调 {@code /api/admin/**}）才落到默认的 code=0。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AccessDeniedHandlerImpl implements AccessDeniedHandler {

    /** 默认文案：契约 2.3「403 且 code 非 1003/1005/1006 → 提示无权限，不清 token」 */
    private static final String DEFAULT_MSG = "无权限访问";

    private final ObjectMapper objectMapper;

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException {
        AuthFailure failure = (AuthFailure) request.getAttribute(AuthFailure.ATTR);
        if (failure == null) {
            failure = AuthFailure.forbidden(DEFAULT_MSG);
        }
        log.warn("[403] {} {} code={} msg={}", request.getMethod(), request.getRequestURI(),
                failure.code(), failure.msg());
        SecurityResponseWriter.write(objectMapper, response, failure);
    }
}
