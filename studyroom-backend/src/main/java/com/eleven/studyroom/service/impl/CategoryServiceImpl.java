package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.entity.PostCategory;
import com.eleven.studyroom.entity.RoomCategory;
import com.eleven.studyroom.mapper.PostCategoryMapper;
import com.eleven.studyroom.mapper.RoomCategoryMapper;
import com.eleven.studyroom.service.CategoryService;
import com.eleven.studyroom.vo.CategoryVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 分类字典服务实现。
 *
 * <p>排序：契约 2.6 对「其余列表」的约定是 createTime；这里用 <b>createTime 升序</b>
 * （分类是字典，升序更符合「先建的排在前面」的直觉），并以 id 升序兜底
 * —— 批量初始化数据时 createTime 往往同秒，只按时间排会不稳定。</p>
 */
@Service
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private RoomCategoryMapper roomCategoryMapper;
    @Autowired
    private PostCategoryMapper postCategoryMapper;

    @Override
    public List<CategoryVO> listRoomCategories() {
        List<RoomCategory> categories = roomCategoryMapper.selectList(
                new LambdaQueryWrapper<RoomCategory>()
                        .orderByAsc(RoomCategory::getCreateTime)
                        .orderByAsc(RoomCategory::getId));

        return categories.stream()
                .map(c -> new CategoryVO(c.getId(), c.getName(), c.getCreateTime()))
                .toList();
    }

    @Override
    public List<CategoryVO> listPostCategories() {
        List<PostCategory> categories = postCategoryMapper.selectList(
                new LambdaQueryWrapper<PostCategory>()
                        .orderByAsc(PostCategory::getCreateTime)
                        .orderByAsc(PostCategory::getId));

        return categories.stream()
                .map(c -> new CategoryVO(c.getId(), c.getName(), c.getCreateTime()))
                .toList();
    }
}
