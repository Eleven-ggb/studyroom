package com.eleven.studyroom.exception;

import com.eleven.studyroom.common.BizCode;
import org.springframework.http.HttpStatus;

/**
 * 业务异常 —— 携带业务码 + 提示语 + HTTP 状态码，由 {@link GlobalExceptionHandler} 统一转换为响应。
 *
 * <p>契约要点（接口文档 2.3）：<b>可预见的业务失败一律 HTTP 200 + 非 1 的 code</b>，
 * 只有未认证(401)、越权/封禁/停用/强改密(403)、参数错误(400)、路由不存在(404)、服务异常(500)
 * 才使用非 200 的 HTTP 状态。</p>
 *
 * <p>因此默认构造出的 httpStatus 是 {@link HttpStatus#OK}；
 * 需要 403 时请用 {@link #of(BizCode, HttpStatus)} 或 {@link #forbidden(BizCode)} 显式指定。</p>
 *
 * <p><b>用法示例：</b></p>
 * <pre>{@code
 * throw new BusinessException(BizCode.USERNAME_EXISTS);            // 200 + 1001
 * throw BusinessException.of(BizCode.ACCOUNT_BANNED, HttpStatus.FORBIDDEN); // 403 + 1003
 * throw new BusinessException(0, "无权限访问", HttpStatus.FORBIDDEN);        // 403 + 0
 * }</pre>
 */
public class BusinessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** 业务码，非 1 */
    private final int code;
    /** 期望的 HTTP 状态码 */
    private final HttpStatus httpStatus;

    // ==================== 构造器 ====================

    /** HTTP 200 + 指定业务码（最常用：可预见的业务失败） */
    public BusinessException(int code, String msg) {
        this(code, msg, HttpStatus.OK);
    }

    /** HTTP 200 + 枚举业务码 */
    public BusinessException(BizCode bizCode) {
        this(bizCode.getCode(), bizCode.getMsg(), bizCode.getHttpStatus());
    }

    /** 显式指定 HTTP 状态（如 403 / 401） */
    public BusinessException(int code, String msg, HttpStatus httpStatus) {
        super(msg);
        this.code = code;
        this.httpStatus = httpStatus == null ? HttpStatus.OK : httpStatus;
    }

    /**
     * 业务异常不需要调用栈（高频、非程序缺陷），关闭栈填充以降低开销。
     * 排查问题请依赖日志中记录的业务码与提示。
     */
    @Override
    public synchronized Throwable fillInStackTrace() {
        return this;
    }

    // ==================== 静态工厂 ====================

    /** 200 + 枚举码 */
    public static BusinessException of(BizCode bizCode) {
        return new BusinessException(bizCode.getCode(), bizCode.getMsg(), bizCode.getHttpStatus());
    }

    /** 指定 HTTP 状态 + 枚举码（如 403 + 1003） */
    public static BusinessException of(BizCode bizCode, HttpStatus httpStatus) {
        return new BusinessException(bizCode.getCode(), bizCode.getMsg(), httpStatus);
    }

    /** 403 越权 / 封禁 / 停用 / 强改密 */
    public static BusinessException forbidden(BizCode bizCode) {
        return new BusinessException(bizCode.getCode(), bizCode.getMsg(), HttpStatus.FORBIDDEN);
    }

    /** 403 + code=0（普通用户越权、跨端调用 B 端接口） */
    public static BusinessException forbidden(String msg) {
        return new BusinessException(BizCode.FAIL.getCode(), msg, HttpStatus.FORBIDDEN);
    }

    /** 401 未认证（token 缺失/无效/过期、refreshToken 失效或重用） */
    public static BusinessException unauthorized(String msg) {
        return new BusinessException(BizCode.FAIL.getCode(), msg, HttpStatus.UNAUTHORIZED);
    }

    /** 200 + code=0 的通用业务失败 */
    public static BusinessException fail(String msg) {
        return new BusinessException(BizCode.FAIL.getCode(), msg);
    }

    // ==================== Getter ====================

    public int getCode() {
        return code;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }
}
