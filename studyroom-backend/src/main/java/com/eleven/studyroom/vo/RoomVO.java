package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 自习室 VO（契约 C12 / C13，字段见三章 RoomVO）。
 *
 * <p><b>两个派生字段：</b></p>
 * <ul>
 *   <li>{@code categoryName}：由 {@code categoryId} 反查分类表得出。列表接口用
 *       {@code selectBatchIds} 批量取，避免 N+1；不做 SQL JOIN，是因为逻辑外键 + 分类可能被
 *       改名，保持「分类是唯一事实源」比冗余名字更可靠。</li>
 *   <li>{@code isNew}：{@code createTime} 距今 ≤7 天为 true，用于列表「新自习室」标签。</li>
 * </ul>
 *
 * <p><b>为什么 {@code isNew} 用 {@code Boolean} 且显式写 {@code @JsonProperty}：</b>
 * 若声明成基本类型 {@code boolean isNew}，Lombok 生成的 getter 是 {@code isNew()}，
 * Jackson 会把它识别成属性 {@code new}（去掉 is 前缀），响应里就变成 {@code "new":true}，
 * 与契约不符。用包装类型 + 显式属性名可以彻底杜绝这个坑。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class RoomVO {

    private Long id;

    /** 名称 */
    private String name;

    private Long categoryId;

    /** 分类名〔派生〕 */
    private String categoryName;

    /** 位置 */
    private String location;

    /** 封面 URL，选填 */
    private String coverImage;

    /** 开放开始 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime openTime;

    /** 开放结束 HH:mm */
    @JsonFormat(pattern = "HH:mm")
    private LocalTime closeTime;

    /** 介绍（列表也返回，详情页面直接复用同一 VO） */
    private String description;

    /** 座位数（room.total_seats 冗余值，由座位增删维护） */
    private Integer totalSeats;

    /** 1 开放 / 0 关闭 */
    private Integer roomStatus;

    private LocalDateTime createTime;

    /** 是否「新自习室」〔派生〕：createTime 距今 ≤7 天 */
    @JsonProperty("isNew")
    private Boolean isNew;
}
