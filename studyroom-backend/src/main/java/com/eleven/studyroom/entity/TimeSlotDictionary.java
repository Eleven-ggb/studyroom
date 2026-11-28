package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalTime;

/**
 * 时段字典 time_slot_dictionary（系统内置 3 条，后台不可编辑）。
 *
 * <p>前端时段控件、取消截止判定、结单基准全部以此表为准，<b>禁止硬编码起止时间</b>。</p>
 *
 * <p>主键与 code 均为 TINYINT UNSIGNED，故用 Integer。</p>
 */
@Data
@TableName("time_slot_dictionary")
public class TimeSlotDictionary {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Integer id;

    /** 时段编码：1 上午 / 2 下午 / 3 晚间（uk_code） */
    private Integer code;

    /** 时段名称 */
    private String name;

    /** 开始时刻 HH:mm，用于取消截止判定 */
    private LocalTime startTime;

    /** 结束时刻 HH:mm，用于结单判定 */
    private LocalTime endTime;
}
