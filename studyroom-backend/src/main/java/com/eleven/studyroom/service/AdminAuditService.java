package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.vo.AuditLogVO;

/**
 * B 端审计日志查询（契约 B08）。
 *
 * <p>只读：审计日志不提供修改/删除接口 —— 可篡改的审计等于没有审计。
 * 保留策略（归档、清理）应由 DBA 按合规要求离线处理，不走业务 API。</p>
 */
public interface AdminAuditService {

    /**
     * 审计日志分页（B08）。
     *
     * @param adminId 操作人筛选，可空
     * @param action  动作枚举筛选，可空（精确匹配）
     * @param query   分页与排序（仅 createTime）
     */
    PageResult<AuditLogVO> page(Long adminId, String action, AdminPageQuery query);
}
