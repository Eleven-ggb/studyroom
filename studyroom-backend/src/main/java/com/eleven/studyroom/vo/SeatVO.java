package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

/**
 * 座位 VO（契约三章 SeatVO，C14 座位图的 seats 数组元素）。
 *
 * <pre>{ "id": 101, "seatNo": "A01", "row": 1, "col": 1, "landmark": 1, "seatVisualStatus": "available" }</pre>
 *
 * <p><b>id 即 seatId</b>：这是提交预约时唯一合法的座位标识，前端不得用 seatNo 代替
 * （seatNo 允许后台改编号，改了不影响历史预约关联，用 seatNo 会直接约错座位）。</p>
 *
 * <p>{@code seatVisualStatus} 只下发 {@code available} / {@code reserved} 两种：
 * {@code selected} 是纯前端交互态，后端如果也下发会让「谁选中了」泄漏给其他用户。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class SeatVO {

    /** 可选：座位空闲 */
    public static final String AVAILABLE = "available";
    /** 已预约：他人有效预约占用 */
    public static final String RESERVED = "reserved";

    /** 座位 id（即 seatId） */
    private Long id;

    /** 所属自习室 id */
    private Long roomId;

    /** 展示编号，如 A01 */
    private String seatNo;

    /** 行（MySQL 保留字，Java 侧正常命名即可） */
    private Integer row;

    /** 列 */
    private Integer col;

    /** 1 靠讲台 / 2 靠入口 / 0 无 */
    private Integer landmark;

    /** available / reserved */
    private String seatVisualStatus;
}
