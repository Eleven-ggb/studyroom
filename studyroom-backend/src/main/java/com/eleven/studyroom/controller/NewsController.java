package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.ContentViewQuery;
import com.eleven.studyroom.service.NewsService;
import com.eleven.studyroom.util.VisitorIdResolver;
import com.eleven.studyroom.vo.NewsPublicVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 资讯浏览接口（契约 C20 列表 / C21 详情，均公开）。
 */
@RestController
@RequestMapping("/api/news")
public class NewsController {

    @Autowired
    private NewsService newsService;

    /**
     * GET /api/news —— 资讯列表，仅已发布。
     *
     * @param sort 仅 publishTime（默认）/ viewCount / createTime
     */
    @GetMapping
    public Result<PageResult<NewsPublicVO>> list(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize) {

        return Result.success(newsService.page(
                ContentViewQuery.forNews(title, page, pageSize, sort, order)));
    }

    /**
     * GET /api/news/{id} —— 资讯详情，有效访问使阅读量 +1（当日首次）。
     *
     * <p><b>访客标识在 Controller 解析：</b>需要 HttpServletRequest 取 IP / UA，
     * 属于 Web 层关注点；Service 只接收一个字符串，方便单测与复用。</p>
     */
    @GetMapping("/{id}")
    public Result<NewsPublicVO> detail(@PathVariable Long id, HttpServletRequest request) {
        return Result.success(newsService.detail(id, VisitorIdResolver.resolve(request)));
    }
}
