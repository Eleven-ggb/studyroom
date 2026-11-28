package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.service.CategoryService;
import com.eleven.studyroom.vo.CategoryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 分类字典接口（契约 C10 / C11，公开，非分页）。
 *
 * <p>两个接口共用同一个 VO（CategoryVO），但<b>数据源是两张不同的表</b>：
 * {@code /room-categories} → room_category，{@code /post-categories} → post_category。
 * 前端建自习室时必须用前者，发帖时必须用后者，混用会导致外键指向错误分类。</p>
 */
@RestController
@RequestMapping("/api")
public class CategoryController {

    @Autowired
    private CategoryService categoryService;

    /**
     * GET /api/room-categories —— 自习室分类字典全量。
     */
    @GetMapping("/room-categories")
    public Result<List<CategoryVO>> roomCategories() {
        return Result.success(categoryService.listRoomCategories());
    }

    /**
     * GET /api/post-categories —— 帖子分类字典全量。
     */
    @GetMapping("/post-categories")
    public Result<List<CategoryVO>> postCategories() {
        return Result.success(categoryService.listPostCategories());
    }
}
