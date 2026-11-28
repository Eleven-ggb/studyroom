package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 意见反馈 feedback。
 */
@Data
@TableName("feedback")
public class Feedback {

    /** 反馈 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 提交人 id（身份取 JWT uid） */
    private Long userId;

    /** 反馈内容，≤2000 字符 */
    private String content;

    /** 1 系统问题 / 2 环境建议 */
    private Integer type;

    /** 联系方式，可空 */
    private String contact;

    /** 0 未处理 / 1 已处理 */
    private Integer handleStatus;

    /** 处理回复，可空 */
    private String reply;

    /** 提交时间 */
    private LocalDateTime createTime;
}
