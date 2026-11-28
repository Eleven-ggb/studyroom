package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 编辑座位请求体（契约 B24）。
 *
 * <p><b>没有 seatId 字段</b>：seatId 由路径参数决定且不可变 —— 历史预约的外键指向它，
 * 一旦允许改，等于把别人的预约挪到另一个座位上。这里刻意不接收 id，
 * 即使前端多传也会被 Jackson 忽略（未知字段不报错）。</p>
 *
 * <p><b>也没有座位类型字段</b>：契约明确「无座位类型字段」，landmark 只有
 * 0 无 / 1 靠讲台 / 2 靠入口 三态。</p>
 */
@Data
public class SeatUpdateDTO {

    @NotBlank(message = "座位编号不能为空")
    @Size(max = 20, message = "座位编号最多 20 个字符")
    private String seatNo;

    @NotNull(message = "行不能为空")
    @Min(value = 1, message = "行号至少为 1")
    @Max(value = 200, message = "行号最多 200")
    private Integer row;

    @NotNull(message = "列不能为空")
    @Min(value = 1, message = "列号至少为 1")
    @Max(value = 200, message = "列号最多 200")
    private Integer col;

    /** 0 无 / 1 靠讲台 / 2 靠入口 */
    @NotNull(message = "landmark 不能为空")
    @Min(value = 0, message = "landmark 只能为 0 / 1 / 2")
    @Max(value = 2, message = "landmark 只能为 0 / 1 / 2")
    private Integer landmark;
}
