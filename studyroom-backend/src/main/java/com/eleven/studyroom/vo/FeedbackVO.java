package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 反馈 VO（契约三章 FeedbackVO，B32 列表 / B33 处理返回）。
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class FeedbackVO {

    /** 反馈 id */
    private Long id;

    /** 提交人 id */
    private Long userId;

    /** 反馈内容 */
    private String content;

    /** 1 系统问题 / 2 环境建议 */
    private Integer type;

    /** 联系方式，可空 */
    private String contact;

    /** 0 未处理 / 1 已处理 */
    private Integer handleStatus;

    /** 处理回复，未处理时为 null */
    private String reply;

    /** 提交时间 */
    private LocalDateTime createTime;
}
