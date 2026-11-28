package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

/**
 * 趋势图上的一个点（契约 B49）。
 *
 * <p>字段名刻意与 Mapper 里 {@code SELECT DATE(...) AS date, COUNT(*) AS count} 的别名一致，
 * 这样 MyBatis 不需要额外的 resultMap —— 少一层映射就少一处会写错的地方。</p>
 *
 * <p>没有数据的那天也要有点位（count=0），由 Service 补零，否则前端折线图会把 7 天
 * 压成 3 天，视觉上误导运营。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TrendPointVO {

    /** 日期，yyyy-MM-dd */
    private LocalDate date;

    /** 当日数量 */
    private Integer count;
}
