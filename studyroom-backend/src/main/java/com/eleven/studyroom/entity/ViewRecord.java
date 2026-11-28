package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 浏览记录 view_record（viewCount 每日去重）。
 *
 * <p>唯一键 uk_view(visitor_id, target_type, target_id, view_date)：
 * 用 {@code INSERT IGNORE} 写入，只有 affectedRows=1（当日首次）才对目标 view_count +1。</p>
 *
 * <p>visitor_id 规则：已登录取 uid 字符串，未登录取 IP+UA 摘要。</p>
 */
@Data
@TableName("view_record")
public class ViewRecord {

    /** 主键 */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 访客标识：登录取 uid 字符串，未登录取 IP+UA 摘要 */
    private String visitorId;

    /** post / news */
    private String targetType;

    /** 目标 id（多态，不设外键） */
    private Long targetId;

    /** 访问自然日，用于每日去重 */
    private LocalDate viewDate;

    /** 首次访问时间 */
    private LocalDateTime createTime;
}
