package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 分类 VO（契约 C10 / C11，字段见三章 CategoryVO）。
 *
 * <p>自习室分类与帖子分类<b>结构完全一致</b>，但数据来自两张独立的表
 * （{@code room_category} / {@code post_category}），因此共用一个 VO，
 * 由接口路径区分取哪张表，不在 VO 里塞 {@code type} 字段（契约里没有这个字段）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class CategoryVO {

    private Long id;

    /** 分类名（全表唯一） */
    private String name;

    private LocalDateTime createTime;
}
