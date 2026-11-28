package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.NewsSaveDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminNewsService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.NewsVO;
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
 * B 端资讯管理接口（契约 B43 ~ B47）。
 */
@RestController
@RequestMapping("/api/admin/news")
public class AdminNewsController {

    private static final Set<String> SORTABLE =
            Set.of(AdminPageQuery.SORT_PUBLISH_TIME, AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminNewsService adminNewsService;

    /**
     * GET /api/admin/news —— 资讯分页列表（B43，含草稿）。
     */
    @GetMapping
    public Result<PageResult<NewsVO>> page(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer publishStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.from(page, pageSize, sort, order,
                SORTABLE, AdminPageQuery.SORT_PUBLISH_TIME, false);
        return Result.success(adminNewsService.page(title, publishStatus, query));
    }

    /** POST /api/admin/news —— 新建资讯草稿（B44） */
    @PostMapping
    public Result<NewsVO> create(@Valid @RequestBody NewsSaveDTO dto,
                                 HttpServletRequest httpRequest) {
        return Result.success(adminNewsService.create(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/news/{id} —— 修改资讯（B45） */
    @PutMapping("/{id}")
    public Result<NewsVO> update(@PathVariable("id") Long id,
                                 @Valid @RequestBody NewsSaveDTO dto,
                                 HttpServletRequest httpRequest) {
        return Result.success(adminNewsService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/news/{id}/publish —— 发布资讯（B46），幂等 */
    @PutMapping("/{id}/publish")
    public Result<NewsVO> publish(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        return Result.success(adminNewsService.publish(
                UserContext.require(), id, WebUtils.getClientIp(httpRequest)));
    }

    /** DELETE /api/admin/news/{id} —— 删除资讯（B47），物理删除 + 级联 view_record */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminNewsService.delete(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
