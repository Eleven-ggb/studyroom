package com.eleven.studyroom.service;

import com.eleven.studyroom.dto.CategorySaveDTO;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.CategoryVO;

import java.util.List;

/**
 * B 端分类管理（契约 B09 ~ B16）。
 *
 * <p>自习室分类与帖子分类是<b>两张独立的表</b>（{@code room_category} / {@code post_category}），
 * 名字都叫「分类」但互不相干：删自习室分类要查 {@code room}，删帖子分类要查 {@code post}，
 * 报错码也不同（4003 / 4006）。因此这里刻意不抽「通用分类服务」，
 * 而是两组方法各管各的数据源，避免哪天有人传错 type 把帖子分类按自习室规则删了。</p>
 *
 * <p>两组接口共用 {@link CategoryVO} 与 {@link CategorySaveDTO}：字段结构确实一样，
 * 这一点共享是安全的。</p>
 */
public interface AdminCategoryService {

    /** B09 自习室分类全量（含 createTime） */
    List<CategoryVO> listRoomCategories();

    /**
     * B10 新增自习室分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4007 名称已存在
     */
    CategoryVO createRoomCategory(LoginUser operator, CategorySaveDTO dto, String ip);

    /**
     * B11 修改自习室分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4007 名称已存在（改回自身原名不算）
     */
    CategoryVO updateRoomCategory(LoginUser operator, Long id, CategorySaveDTO dto, String ip);

    /**
     * B12 删除自习室分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4003 分类下仍有自习室
     */
    void deleteRoomCategory(LoginUser operator, Long id, String ip);

    /** B13 帖子分类全量 */
    List<CategoryVO> listPostCategories();

    /**
     * B14 新增帖子分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4007 名称已存在
     */
    CategoryVO createPostCategory(LoginUser operator, CategorySaveDTO dto, String ip);

    /**
     * B15 修改帖子分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4007 名称已存在
     */
    CategoryVO updatePostCategory(LoginUser operator, Long id, CategorySaveDTO dto, String ip);

    /**
     * B16 删除帖子分类。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 4006 分类下仍有帖子
     */
    void deletePostCategory(LoginUser operator, Long id, String ip);
}
