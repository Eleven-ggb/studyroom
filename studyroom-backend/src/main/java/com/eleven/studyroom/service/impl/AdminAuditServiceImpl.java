package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.QuerySupport;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.entity.AuditLog;
import com.eleven.studyroom.mapper.AuditLogMapper;
import com.eleven.studyroom.service.AdminAuditService;
import com.eleven.studyroom.vo.AuditLogVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 审计日志查询实现（B08）。
 *
 * <p><b>target 原样透传：</b>DB 里是 JSON 列，读出来是字符串。这里不解析成对象再序列化，
 * 原因见 {@link AuditLogVO} 注释 —— 解析只会重排键顺序、并给脏数据增加 500 的机会。</p>
 */
@Slf4j
@Service
public class AdminAuditServiceImpl implements AdminAuditService {

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Override
    public PageResult<AuditLogVO> page(Long adminId, String action, AdminPageQuery query) {
        LambdaQueryWrapper<AuditLog> wrapper = new LambdaQueryWrapper<AuditLog>()
                .eq(adminId != null, AuditLog::getAdminId, adminId)
                .eq(QuerySupport.trimToNull(action) != null, AuditLog::getAction,
                        QuerySupport.trimToNull(action));

        if (query.isAsc()) {
            wrapper.orderByAsc(AuditLog::getCreateTime).orderByAsc(AuditLog::getId);
        } else {
            wrapper.orderByDesc(AuditLog::getCreateTime).orderByDesc(AuditLog::getId);
        }

        Page<AuditLog> result = auditLogMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<AuditLogVO> rows = result.getRecords().stream().map(AdminAuditServiceImpl::toVO).toList();

        log.debug("[审计日志] adminId={} action={} page={} size={} total={}",
                adminId, action, query.getPage(), query.getPageSize(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    private static AuditLogVO toVO(AuditLog log) {
        AuditLogVO vo = new AuditLogVO();
        vo.setId(log.getId());
        vo.setAdminId(log.getAdminId());
        vo.setAdminName(log.getAdminName());
        vo.setAction(log.getAction());
        // 前端不维护码表（契约 B08），中文名由后端派生
        vo.setActionName(AuditAction.nameOf(log.getAction()));
        vo.setTarget(log.getTarget());
        vo.setIp(log.getIp());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }
}
