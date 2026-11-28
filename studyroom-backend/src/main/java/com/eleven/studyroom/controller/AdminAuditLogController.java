package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.service.AdminAuditService;
import com.eleven.studyroom.vo.AuditLogVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * B 端审计日志查询接口（契约 B08）。
 *
 * <p>只读且不可篡改：没有 PUT/DELETE。审计日志一旦可改，事故复盘时就没有可信证据。</p>
 */
@RestController
@RequestMapping("/api/admin/audit-logs")
public class AdminAuditLogController {

    private static final Set<String> SORTABLE = Set.of(AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminAuditService adminAuditService;

    /**
     * GET /api/admin/audit-logs —— 审计日志分页（B08）。
     *
     * @param adminId 操作人筛选，可空
     * @param action  动作枚举精确筛选，可空
     * @param page    页码
     * @param pageSize 每页条数
     * @param sort    仅支持 createTime
     * @param order   asc / desc，默认 desc
     */
    @GetMapping
    public Result<PageResult<AuditLogVO>> page(
            @RequestParam(required = false) Long adminId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.from(page, pageSize, sort, order,
                SORTABLE, AdminPageQuery.SORT_CREATE_TIME, false);
        return Result.success(adminAuditService.page(adminId, action, query));
    }
}
