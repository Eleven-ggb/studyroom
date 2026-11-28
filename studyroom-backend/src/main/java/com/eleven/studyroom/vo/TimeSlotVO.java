package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalTime;

/**
 * 时段字典 VO（契约 C09 的 data 数组元素）。
 *
 * <pre>[ { "code": 1, "name": "上午", "startTime": "08:00", "endTime": "12:00" } ]</pre>
 *
 * <p>{@code @JsonFormat(pattern = "HH:mm")} 必须保留：契约要求时分格式，
 * 默认的 LocalTime 序列化会多出秒（08:00:00）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TimeSlotVO {

    /** 时段编码 1/2/3 */
    private Integer code;

    /** 时段名称 */
    private String name;

    /** 开始时刻 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime startTime;

    /** 结束时刻 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime endTime;
}
