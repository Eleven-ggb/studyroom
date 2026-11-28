package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.service.AnnouncementService;
import com.eleven.studyroom.vo.AnnouncementPublicVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 公告浏览接口（契约 C18 列表 / C19 详情，均公开）。
 *
 * <p><b>与 B 端的分工：</b>{@code /api/admin/announcements} 是含草稿的审核视角，
 * 这里是纯 C 端视角 —— 只返回 publishStatus=1，且响应里不含 publishStatus 字段。</p>
 */
@RestController
@RequestMapping("/api/announcements")
public class AnnouncementController {

    @Autowired
    private AnnouncementService announcementService;

    /**
     * GET /api/announcements —— 公告列表。
     *
     * @param title    标题模糊（派生参数）
     * @param sort     仅 createTime / publishTime，默认 createTime
     * @param order    asc / desc，默认 desc
     * @param page     非整数/越界静默归一化
     * @param pageSize 默认 10，上限 100
     */
    @GetMapping
    public Result<PageResult<AnnouncementPublicVO>> list(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        return Result.success(announcementService.page(
                ContentViewQuery.forAnnouncement(title, page, pageSize, sort, order)));
    }

    /**
     * GET /api/announcements/{id} —— 公告详情。
     *
     * <p>不存在 / 草稿 / 已删除统一 4001，C 端无法区分「没有」和「还没发」。</p>
     */
    @GetMapping("/{id}")
    public Result<AnnouncementPublicVO> detail(@PathVariable Long id) {
        return Result.success(announcementService.detail(id));
    }
}
