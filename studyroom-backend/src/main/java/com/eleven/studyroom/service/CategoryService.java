package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.CategoryVO;

import java.util.List;

/**
 * 分类字典服务（契约 C10 / C11，公开接口，非分页）。
 *
 * <p>自习室分类与帖子分类是<b>两张独立的表</b>，接口路径分别对应，不能混用：
 * 自习室新建时要选的是 room_category，发帖选的是 post_category。</p>
 */
public interface CategoryService {

    /** 自习室分类全量，按 createTime 升序 */
    List<CategoryVO> listRoomCategories();

    /** 帖子分类全量，按 createTime 升序 */
    List<CategoryVO> listPostCategories();
}
