package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.AuditLog;

/**
 * 审计日志 audit_log 的 Mapper。
 *
 * <p>只增不改不删；写入由审计切面统一负责（后续阶段）。</p>
 */
public interface AuditLogMapper extends BaseMapper<AuditLog> {
}
