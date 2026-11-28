package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * 近 7 天趋势（契约 B49）。
 *
 * <p>契约的 data 是 {@code { "points": [...] }}，所以这里必须包一层对象 ——
 * 直接返回数组会与文档不符（前端按 {@code data.points} 取值会拿到 undefined）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TrendVO {

    /** 固定 7 个点，按日期升序，最早在前、今天在后 */
    private List<TrendPointVO> points;
}
