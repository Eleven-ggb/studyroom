package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计日志 audit_log（只增不改，无逻辑删除）。
 *
 * <p>target 是 JSON 列，格式 {@code {"type":"reservation","id":501,"name":"..."}}。
 * 这里以 String 承载：审计日志只写不读结构，强行反序列化成对象没有收益，
 * 反而在字段演进时会因缺字段抛异常。</p>
 */
@Data
@TableName("audit_log")
public class AuditLog {

    /** 日志 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作管理员 id【逻辑外键 → admin.id】 */
    private Long adminId;

    /** 操作管理员名称（冗余快照，改名不影响历史） */
    private String adminName;

    /** 动作枚举 camelCase，见 API 附录 C */
    private String action;

    /** 目标 JSON：{"type":"reservation","id":501,"name":"..."} */
    private String target;

    /** 操作 IP */
    private String ip;

    /** 操作时间 */
    private LocalDateTime createTime;
}
