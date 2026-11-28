package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AnnouncementSaveDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminAnnouncementService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.AnnouncementVO;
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
 * B 端公告管理接口（契约 B38 ~ B42）。
 *
 * <p>发布是独立动作（PUT /{id}/publish），不走「修改正文时顺手置状态」——
 * 那样一旦忘了写 publishTime，就会出现 C 端能查到但时间显示为空的公告。</p>
 */
@RestController
@RequestMapping("/api/admin/announcements")
public class AdminAnnouncementController {

    /** 默认按 publishTime 倒序；草稿的 publishTime 为 NULL，DESC 时自然沉底 */
    private static final Set<String> SORTABLE =
            Set.of(AdminPageQuery.SORT_PUBLISH_TIME, AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminAnnouncementService adminAnnouncementService;

    /**
     * GET /api/admin/announcements —— 公告分页列表（B38，含草稿）。
     *
     * @param title         标题模糊
     * @param publishStatus 0 草稿 / 1 已发布，可空
     */
    @GetMapping
    public Result<PageResult<AnnouncementVO>> page(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Integer publishStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.from(page, pageSize, sort, order,
                SORTABLE, AdminPageQuery.SORT_PUBLISH_TIME, false);
        return Result.success(adminAnnouncementService.page(title, publishStatus, query));
    }

    /** POST /api/admin/announcements —— 新建公告草稿（B39） */
    @PostMapping
    public Result<AnnouncementVO> create(@Valid @RequestBody AnnouncementSaveDTO dto,
                                         HttpServletRequest httpRequest) {
        return Result.success(adminAnnouncementService.create(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/announcements/{id} —— 修改公告（B40） */
    @PutMapping("/{id}")
    public Result<AnnouncementVO> update(@PathVariable("id") Long id,
                                         @Valid @RequestBody AnnouncementSaveDTO dto,
                                         HttpServletRequest httpRequest) {
        return Result.success(adminAnnouncementService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * PUT /api/admin/announcements/{id}/publish —— 发布公告（B41）。
     *
     * <p>置 publishStatus=1、写 publishTime；幂等，重复发布不刷新时间。</p>
     */
    @PutMapping("/{id}/publish")
    public Result<AnnouncementVO> publish(@PathVariable("id") Long id,
                                          HttpServletRequest httpRequest) {
        return Result.success(adminAnnouncementService.publish(
                UserContext.require(), id, WebUtils.getClientIp(httpRequest)));
    }

    /** DELETE /api/admin/announcements/{id} —— 删除公告（B42），物理删除 */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminAnnouncementService.delete(UserContext.require(), id,
                WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
