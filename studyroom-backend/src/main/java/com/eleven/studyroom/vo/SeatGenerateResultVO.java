package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 批量生成座位结果（契约 B22，data 为 {@code { "generated": 40 }}）。
 *
 * <p>{@code generated} 的口径：本次真正落库的座位数 = 新插入 + 复活（此前被软删、
 * 编号相同而被恢复）的数量。已存在且未删除的座位会跳过，不计入。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class SeatGenerateResultVO {

    private Integer generated;
}
