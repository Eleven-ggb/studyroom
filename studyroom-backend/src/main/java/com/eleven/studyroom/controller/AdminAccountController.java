package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminCreateDTO;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminUpdateDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminAccountService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.AdminVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * B 端管理员管理接口（契约 B05 ~ B07）。
 *
 * <p>管理员没有 DELETE：以停用替代（B07），保证 audit_log 的责任人外键永远可追溯。</p>
 */
@RestController
@RequestMapping("/api/admin/admins")
public class AdminAccountController {

    /** 管理员列表只允许按创建时间排序 */
    private static final Set<String> SORTABLE = Set.of(AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminAccountService adminAccountService;

    /**
     * GET /api/admin/admins —— 管理员分页列表（B05）。
     */
    @GetMapping
    public Result<PageResult<AdminVO>> page(
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        return Result.success(adminAccountService.page(AdminPageQuery.from(
                page, pageSize, sort, order, SORTABLE, AdminPageQuery.SORT_CREATE_TIME, false)));
    }

    /**
     * POST /api/admin/admins —— 新增管理员（B06）。
     *
     * <p>成功返回 AdminVO 且 {@code pwdChangeRequired=1}；用户名重复 → 200 + 1008。</p>
     */
    @PostMapping
    public Result<AdminVO> create(@Valid @RequestBody AdminCreateDTO dto,
                                  HttpServletRequest httpRequest) {
        return Result.success(adminAccountService.create(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * PUT /api/admin/admins/{id} —— 修改 / 启停管理员（B07）。
     *
     * <p>停用自己 → 200 + 1007；停用他人后其 token 立即失效（过滤器实时查库）。</p>
     */
    @PutMapping("/{id}")
    public Result<AdminVO> update(@PathVariable("id") Long id,
                                  @Valid @RequestBody AdminUpdateDTO dto,
                                  HttpServletRequest httpRequest) {
        return Result.success(adminAccountService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }
}
