package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * 座位图 VO（契约 C14 的 data，注意是<b>对象</b>不是数组，且不分页）。
 *
 * <pre>
 * {
 *   "roomId": 12, "roomName": "第一自习室",
 *   "reserveDate": "2026-11-22", "timeSlot": 1,
 *   "slotName": "上午", "startTime": "08:00", "endTime": "12:00",
 *   "seats": [ ... ]
 * }
 * </pre>
 *
 * <p>时段名与起止时刻全部取自 {@code time_slot_dictionary}（BR-028：时段字典不硬编码），
 * 后端把三项一起下发，前端渲染「上午 08:00-12:00」时不用再查字典。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class SeatMapVO {

    /** 自习室 id */
    private Long roomId;

    /** 自习室名 */
    private String roomName;

    /** 预约日期 */
    private LocalDate reserveDate;

    /** 时段编码 1/2/3 */
    private Integer timeSlot;

    /** 时段名（取自字典） */
    private String slotName;

    /** 时段开始 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime startTime;

    /** 时段结束 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime endTime;

    /** 全部未软删除座位（他人已约的标 reserved，仍然返回） */
    private List<SeatVO> seats;
}
