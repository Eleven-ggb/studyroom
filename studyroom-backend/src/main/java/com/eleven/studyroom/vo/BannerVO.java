package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 轮播图 VO（契约 C08 的 data 数组元素，字段见三章 BannerVO）。
 *
 * <p>{@code @JsonInclude(ALWAYS)} 用于抵消 application.yml 里的全局 {@code non_null}：
 * 契约把 linkUrl 列成固定字段，前端可能直接读 {@code item.linkUrl}，
 * 若字段被整体省略，取值行为会从 {@code null} 变成 {@code undefined}，判断逻辑容易出现差异。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class BannerVO {

    private Long id;

    /** 图片 URL */
    private String imageUrl;

    /** 跳转链接，可空 */
    private String linkUrl;

    /** 轮播顺序，升序 */
    private Integer sort;

    private LocalDateTime createTime;
}
