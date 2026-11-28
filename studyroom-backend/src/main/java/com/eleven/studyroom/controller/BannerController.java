package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.service.BannerService;
import com.eleven.studyroom.vo.BannerVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 轮播图接口（契约 C08，公开）。
 *
 * <p><b>非分页</b>：契约明确「无分页参数」，data 直接是数组，不包 total/rows。
 * 也<b>不接收</b> page/pageSize/sort —— 多传的参数这里不会声明，会被直接忽略。</p>
 */
@RestController
@RequestMapping("/api/banners")
public class BannerController {

    @Autowired
    private BannerService bannerService;

    /**
     * GET /api/banners —— 轮播图列表，按 sort 升序。
     */
    @GetMapping
    public Result<List<BannerVO>> list() {
        return Result.success(bannerService.listAll());
    }
}
