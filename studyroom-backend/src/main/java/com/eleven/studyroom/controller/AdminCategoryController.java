package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.CategorySaveDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminCategoryService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.CategoryVO;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * B 端分类管理接口（契约 B09 ~ B16）。
 *
 * <p><b>路径区分：</b>{@code /api/admin/room-categories} 与 {@code /api/admin/post-categories}
 * 是两张表；C 端同名的 {@code /api/room-categories}、{@code /api/post-categories} 是公开只读字典，
 * 别混用 —— 后台这两个多了增删改。</p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminCategoryController {

    @Autowired
    private AdminCategoryService adminCategoryService;

    // ==================== 自习室分类 B09 ~ B12 ====================

    /** GET /api/admin/room-categories —— 自习室分类列表（B09） */
    @GetMapping("/room-categories")
    public Result<List<CategoryVO>> listRoomCategories() {
        return Result.success(adminCategoryService.listRoomCategories());
    }

    /** POST /api/admin/room-categories —— 新增自习室分类（B10），写审计 createCategory */
    @PostMapping("/room-categories")
    public Result<CategoryVO> createRoomCategory(@Valid @RequestBody CategorySaveDTO dto,
                                                 HttpServletRequest httpRequest) {
        return Result.success(adminCategoryService.createRoomCategory(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/room-categories/{id} —— 修改自习室分类（B11），写审计 updateCategory */
    @PutMapping("/room-categories/{id}")
    public Result<CategoryVO> updateRoomCategory(@PathVariable("id") Long id,
                                                 @Valid @RequestBody CategorySaveDTO dto,
                                                 HttpServletRequest httpRequest) {
        return Result.success(adminCategoryService.updateRoomCategory(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /** DELETE /api/admin/room-categories/{id} —— 删除自习室分类（B12），有引用 → 4003 */
    @DeleteMapping("/room-categories/{id}")
    public Result<Void> deleteRoomCategory(@PathVariable("id") Long id,
                                           HttpServletRequest httpRequest) {
        adminCategoryService.deleteRoomCategory(
                UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }

    // ==================== 帖子分类 B13 ~ B16 ====================

    /** GET /api/admin/post-categories —— 帖子分类列表（B13） */
    @GetMapping("/post-categories")
    public Result<List<CategoryVO>> listPostCategories() {
        return Result.success(adminCategoryService.listPostCategories());
    }

    /** POST /api/admin/post-categories —— 新增帖子分类（B14） */
    @PostMapping("/post-categories")
    public Result<CategoryVO> createPostCategory(@Valid @RequestBody CategorySaveDTO dto,
                                                 HttpServletRequest httpRequest) {
        return Result.success(adminCategoryService.createPostCategory(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /** PUT /api/admin/post-categories/{id} —— 修改帖子分类（B15） */
    @PutMapping("/post-categories/{id}")
    public Result<CategoryVO> updatePostCategory(@PathVariable("id") Long id,
                                                 @Valid @RequestBody CategorySaveDTO dto,
                                                 HttpServletRequest httpRequest) {
        return Result.success(adminCategoryService.updatePostCategory(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /** DELETE /api/admin/post-categories/{id} —— 删除帖子分类（B16），有引用 → 4006 */
    @DeleteMapping("/post-categories/{id}")
    public Result<Void> deletePostCategory(@PathVariable("id") Long id,
                                          HttpServletRequest httpRequest) {
        adminCategoryService.deletePostCategory(
                UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
