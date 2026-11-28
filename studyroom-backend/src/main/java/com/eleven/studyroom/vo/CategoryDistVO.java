package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 分类分布（契约 B50 / B51 共用）。
 *
 * <p>两张分类表结构一致（id + name），所以共用同一个 VO；
 * 但数据源不同：B50 走 room/room_category，B51 走 post/post_category，
 * 混用会导致看板数字对不上。</p>
 *
 * <p><b>含 0 数量分类</b>：SQL 用 LEFT JOIN（分类表在左），新加但还没挂内容的分类
 * 也会出现 count=0 —— 这正是运营需要看到的「哪些分类空着」。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class CategoryDistVO {

    private Long categoryId;

    private String categoryName;

    /** 该分类下的资源数量 */
    private Integer count;
}
