package com.eleven.studyroom.security;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.exception.BusinessException;
import org.springframework.http.HttpStatus;

/**
 * 鉴权失败载体 —— 过滤器与 EntryPoint / AccessDeniedHandler 之间传递「HTTP 状态 + 业务码 + 提示」的契约。
 *
 * <p><b>为什么需要它：</b>Spring Security 的过滤器链在 MVC 之外，
 * 过滤器里抛出的异常<b>不会</b>进入 {@code @RestControllerAdvice}。
 * 若在过滤器里直接写响应，401/403 的输出逻辑就散落到各处；
 * 统一做法是把失败信息塞进 request attribute，由
 * {@link AuthenticationEntryPointImpl} / {@link AccessDeniedHandlerImpl} 统一渲染。</p>
 *
 * <p>这样 403 才能带上 1003（封禁）/1005（管理员停用）/1006（强改密）这些专属业务码，
 * 前端拦截器才分得清「该清 token 跳登录」还是「该跳改密页」。</p>
 */
public record AuthFailure(HttpStatus status, int code, String msg) {

    /** request attribute 的 key，用全限定名避免与其他组件冲突 */
    public static final String ATTR = AuthFailure.class.getName() + ".FAILURE";

    /** 401 未认证 */
    public static AuthFailure unauthorized(String msg) {
        return new AuthFailure(HttpStatus.UNAUTHORIZED, BizCode.FAIL.getCode(), msg);
    }

    /** 403 + code=0（普通越权、跨端调用） */
    public static AuthFailure forbidden(String msg) {
        return new AuthFailure(HttpStatus.FORBIDDEN, BizCode.FAIL.getCode(), msg);
    }

    /** 403 + 专属业务码（1003/1005/1006） */
    public static AuthFailure forbidden(int code, String msg) {
        return new AuthFailure(HttpStatus.FORBIDDEN, code, msg);
    }

    /** 由业务异常转换（账号状态校验失败时使用） */
    public static AuthFailure from(BusinessException ex) {
        return new AuthFailure(ex.getHttpStatus(), ex.getCode(), ex.getMessage());
    }
}
