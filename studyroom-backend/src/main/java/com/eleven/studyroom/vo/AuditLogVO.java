package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志 VO（契约三章 AuditLogVO，B08 列表）。
 *
 * <p><b>target 为什么是 String 而不是对象：</b>{@code audit_log.target} 在 MySQL 里是
 * JSON 列，MyBatis 读出来就是字符串。契约也明确「target JSON 字符串，前端解析展示」。
 * 若这里反序列化成 Map 再序列化回去，键顺序会被再次重排（MySQL 已按字母序规范化过一次），
 * 徒增一层无意义的转换，还可能把格式错误的脏数据直接炸成 500。</p>
 *
 * <p>{@code actionName} 由后端派生（{@link com.eleven.studyroom.common.enums.AuditAction#nameOf}），
 * 前端不维护码表 —— 新增动作时只改后端一处。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class AuditLogVO {

    /** 日志 id */
    private Long id;

    /** 操作管理员 id */
    private Long adminId;

    /** 操作管理员名称（写入时的快照） */
    private String adminName;

    /** 动作枚举 camelCase */
    private String action;

    /** 动作中文名〔派生〕 */
    private String actionName;

    /** 目标 JSON 字符串 {type,id,name} */
    private String target;

    /** 操作 IP */
    private String ip;

    /** 操作时间 */
    private LocalDateTime createTime;
}
