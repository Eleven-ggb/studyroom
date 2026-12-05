package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * C 端公告视图（C18 列表 / C19 详情）。
 *
 * 为什么不直接复用 AnnouncementVO：后者带 publishStatus，
 * 是给 B 端审核看的状态字段。契约明确「C 端不返回 publishStatus」，
 * 而那个类上有 @JsonInclude(ALWAYS)，就算把值设成 null 也会输出
 * "publishStatus": null —— 前端一样能感知到这个字段存在。
 * 与其做成「同一个类、两种序列化行为」，不如单独一个视图类，字段即契约。
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class AnnouncementPublicVO {

    private Long id;
    private String title;
    private String content;
    /** 发布时间（只会是已发布数据，所以必有值） */
    private LocalDateTime publishTime;
    private LocalDateTime createTime;
}
