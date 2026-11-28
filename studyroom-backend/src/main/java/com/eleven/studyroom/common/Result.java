package com.eleven.studyroom.common;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 统一响应体外层包装。
 *
 * <p>契约见接口文档 2.2：{@code { "code": 1, "msg": "success", "data": null }}</p>
 * <ul>
 *   <li>code：业务状态码，1 = 成功，非 1 = 业务失败（取值见 {@link BizCode}）</li>
 *   <li>msg：可直接展示给用户的提示</li>
 *   <li>data：业务数据；失败/无数据时为 {@code null}</li>
 * </ul>
 *
 * <p><b>为什么类上要加 {@code @JsonInclude(ALWAYS)}：</b>
 * application.yml 里全局配置了 {@code spring.jackson.default-property-inclusion: non_null}，
 * 它会把值为 null 的字段整个从 JSON 中剔除。但契约要求失败时 {@code data} 字段仍然存在（显式 null），
 * 前端拦截器也依赖 code/msg/data 三字段恒定出现，故在此类覆盖为 ALWAYS。</p>
 *
 * @param <T> 业务数据类型
 */
@Data
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /** 成功业务码 */
    public static final int SUCCESS_CODE = 1;
    /** 成功提示语 */
    public static final String SUCCESS_MSG = "success";

    /** 业务状态码：1 成功，非 1 业务失败 */
    private int code;
    /** 提示信息，可直接展示 */
    private String msg;
    /** 业务数据，失败时通常为 null */
    private T data;

    private Result(int code, String msg, T data) {
        this.code = code;
        this.msg = msg;
        this.data = data;
    }

    // ==================== 成功 ====================

    /** 成功且无数据（data = null） */
    public static <T> Result<T> success() {
        return new Result<>(SUCCESS_CODE, SUCCESS_MSG, null);
    }

    /** 成功并携带数据 */
    public static <T> Result<T> success(T data) {
        return new Result<>(SUCCESS_CODE, SUCCESS_MSG, data);
    }

    // ==================== 失败 ====================

    /**
     * 业务失败（HTTP 状态码由调用方/异常处理器决定，这里只表达业务码）。
     *
     * @param code 业务码，非 1
     * @param msg  提示语
     */
    public static <T> Result<T> error(int code, String msg) {
        return new Result<>(code, msg, null);
    }

    /** 按错误码枚举返回失败 */
    public static <T> Result<T> error(BizCode bizCode) {
        return new Result<>(bizCode.getCode(), bizCode.getMsg(), null);
    }

    /** 通用失败兜底（code = 0） */
    public static <T> Result<T> fail(String msg) {
        return error(BizCode.FAIL.getCode(), msg);
    }

    /**
     * 是否成功，便于 filter/单测中判断。
     *
     * <p>必须加 {@code @JsonIgnore}：Jackson 会把 {@code isSuccess()} 当成名为 success 的属性
     * 一并序列化，导致响应体多出一个契约外的 {@code "success": true} 字段。</p>
     */
    @JsonIgnore
    public boolean isSuccess() {
        return this.code == SUCCESS_CODE;
    }
}
