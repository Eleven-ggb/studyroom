package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.BannerSaveDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminBannerService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.BannerVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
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
 * B 端轮播图管理接口（契约 B34 ~ B37）。
 *
 * <p>C 端 {@code GET /api/banners} 只返回全量（公开），这里多了分页与增删改。</p>
 */
@RestController
@RequestMapping("/api/admin/banners")
public class AdminBannerController {

    /** 默认按 sort 升序（运营手工维护的展示顺序） */
    private static final Set<String> SORTABLE =
            Set.of(AdminPageQuery.SORT_SORT, AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminBannerService adminBannerService;

    /**
     * GET /api/admin/banners —— 轮播图分页列表（B34）。
     *
     * @param sort  sort（默认）/ createTime
     * @param order 默认 asc
     */
    @GetMapping
    public Result<PageResult<BannerVO>> page(
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.from(page, pageSize, sort, order,
                SORTABLE, AdminPageQuery.SORT_SORT, true);
        return Result.success(adminBannerService.page(query));
    }

    /** POST /api/admin/banners —— 新增轮播图（B35），sort 未传则排到末尾 */
    @PostMapping
    public Result<BannerVO> create(@Valid @RequestBody BannerSaveDTO dto,
                                   HttpServletRequest httpRequest) {
        return Result.success(adminBannerService.create(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/banners/{id} —— 修改轮播图（B36） */
    @PutMapping("/{id}")
    public Result<BannerVO> update(@PathVariable("id") Long id,
                                   @Valid @RequestBody BannerSaveDTO dto,
                                   HttpServletRequest httpRequest) {
        return Result.success(adminBannerService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /** DELETE /api/admin/banners/{id} —— 删除轮播图（B37），写审计 deleteContent */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminBannerService.delete(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
