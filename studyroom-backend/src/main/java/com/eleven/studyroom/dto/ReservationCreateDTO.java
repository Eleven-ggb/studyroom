package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 提交预约请求体（契约 C15）。
 *
 * { "roomId": 12, "seatId": 101, "reserveDate": "2026-11-22", "timeSlot": 1 }
 *
 * 校验分层（很关键，错误码不一样）：
 * - @NotNull 只负责「有没有传」，缺失 → HTTP 400 + code=0（参数校验类不占业务码）；
 * - timeSlot 故意不加 @Min/@Max：契约要求「时段编码非法 → 200 + 2006」，
 *   若加了范围注解，timeSlot=4 会变成 400，与契约冲突。取值范围在 Service 里判。
 * - reserveDate 用 LocalDate：JacksonConfig 已注册 yyyy-MM-dd 反序列化器，
 *   格式错会抛 HttpMessageNotReadableException → 400 + code=0，正是契约要求。
 *
 * 不要在这里放 userId：身份一律取 JWT 的 uid（契约 2.5），
 * 请求体里即使传了也不会被使用。
 */
@Data
public class ReservationCreateDTO {

    /** 自习室 id */
    @NotNull(message = "自习室 id 不能为空")
    private Long roomId;

    /** 座位 id（来自座位图返回的 id，不是 seatNo） */
    @NotNull(message = "座位 id 不能为空")
    private Long seatId;

    /** 预约日期 yyyy-MM-dd */
    @NotNull(message = "预约日期不能为空")
    private LocalDate reserveDate;

    /** 时段编码 1/2/3（范围由 Service 判定 → 2006） */
    @NotNull(message = "时段不能为空")
    private Integer timeSlot;
}
