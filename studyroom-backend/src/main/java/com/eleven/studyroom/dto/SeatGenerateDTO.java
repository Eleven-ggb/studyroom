package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 批量生成座位请求体（契约 B22，派生字段）。
 *
 * 序号口径：座位按「先行后列」编号，index = (row-1) * cols + col，
 * 取值 1 ~ rows*cols。skipSeats / lectureArea / entranceArea
 * 里传的都是这个序号，不是 seatId。
 *
 * 行列上限 50：单次最多 2500 个座位，既够用又能防止一次请求把库写爆
 * （INSERT 是一条条发的，超大批量会拖长事务持锁时间）。
 */
@Data
public class SeatGenerateDTO {

    @NotNull(message = "行数不能为空")
    @Min(value = 1, message = "行数至少为 1")
    @Max(value = 50, message = "行数最多 50")
    private Integer rows;

    @NotNull(message = "列数不能为空")
    @Min(value = 1, message = "列数至少为 1")
    @Max(value = 50, message = "列数最多 50")
    private Integer cols;

    /** 编号前缀，如 A → A01；为空则只出数字 */
    @Size(max = 10, message = "前缀最多 10 个字符")
    private String prefix;

    /** 跳过的序号（该位置不生成座位） */
    private List<Integer> skipSeats;

    /** 靠讲台区序号 → landmark=1 */
    private List<Integer> lectureArea;

    /** 靠入口区序号 → landmark=2 */
    private List<Integer> entranceArea;
}
