package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.CategorySaveDTO;
import com.eleven.studyroom.entity.Post;
import com.eleven.studyroom.entity.PostCategory;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.RoomCategory;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.PostCategoryMapper;
import com.eleven.studyroom.mapper.PostMapper;
import com.eleven.studyroom.mapper.RoomCategoryMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminCategoryService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.vo.CategoryVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * B 端分类管理实现（B09 ~ B16）。
 *
 * <p><b>删除为什么必须先查引用：</b>项目已去掉 DB 外键（见 DDL 注释），
 * 「分类下还有自习室/帖子」这类约束完全由应用层负责。少了这一步，删分类会成功，
 * 但那些自习室/帖子的 category_id 会指向不存在的分类 —— 列表页显示空白分类名，
 * 编辑页下拉框里选不中任何项，数据修起来非常麻烦。</p>
 *
 * <p><b>为什么不加行锁：</b>并发场景是「删分类」与「把自习室改到这个分类」同时发生。
 * 即使事务内先查后删，另一个事务仍可能在检查之后插入引用。真要做严需要锁分类行 +
 * 在新增/修改自习室时也锁分类行（读写双向加锁）。当前业务量下这属于过度设计：
 * 退一步说，即便发生，后果只是某个自习室分类名暂时为空，可由 B19 重新指向，
 * 不会造成资金/库存类不可逆损失。</p>
 */
@Slf4j
@Service
public class AdminCategoryServiceImpl implements AdminCategoryService {

    private static final String TARGET_ROOM_CATEGORY = "roomCategory";
    private static final String TARGET_POST_CATEGORY = "postCategory";

    @Autowired
    private RoomCategoryMapper roomCategoryMapper;
    @Autowired
    private PostCategoryMapper postCategoryMapper;
    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private PostMapper postMapper;
    @Autowired
    private AuditLogService auditLogService;

    // ==================== B09 ~ B12 自习室分类 ====================

    @Override
    public List<CategoryVO> listRoomCategories() {
        return roomCategoryMapper.selectList(new LambdaQueryWrapper<RoomCategory>()
                        .orderByAsc(RoomCategory::getCreateTime)
                        .orderByAsc(RoomCategory::getId))
                .stream()
                .map(AdminCategoryServiceImpl::toRoomVO)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CategoryVO createRoomCategory(LoginUser operator, CategorySaveDTO dto, String ip) {
        String name = dto.getName().trim();
        assertRoomNameAvailable(name, null);

        RoomCategory category = new RoomCategory();
        category.setName(name);
        category.setCreateTime(LocalDateTime.now());
        // uk_name 是最终裁决者：并发同名时这里抛 DuplicateKeyException，
        // 由 GlobalExceptionHandler 统一映射成 400 + code=0；正常路径已先查一次给出 4007
        roomCategoryMapper.insert(category);

        auditLogService.record(operator, AuditAction.CREATE_CATEGORY.getCode(),
                TARGET_ROOM_CATEGORY, category.getId(), name, ip);
        log.info("[新增自习室分类] id={} name={}", category.getId(), name);
        return toRoomVO(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CategoryVO updateRoomCategory(LoginUser operator, Long id, CategorySaveDTO dto, String ip) {
        RoomCategory category = roomCategoryMapper.selectById(id);
        if (category == null) {
            throw BusinessException.fail("分类不存在");
        }

        String name = dto.getName().trim();
        // 改成自己原来的名字不报 4007（否则前端「只改了空格」也会被拦）
        assertRoomNameAvailable(name, id);

        category.setName(name);
        roomCategoryMapper.updateById(category);

        auditLogService.record(operator, AuditAction.UPDATE_CATEGORY.getCode(),
                TARGET_ROOM_CATEGORY, id, name, ip);
        log.info("[修改自习室分类] id={} name={}", id, name);
        return toRoomVO(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteRoomCategory(LoginUser operator, Long id, String ip) {
        RoomCategory category = roomCategoryMapper.selectById(id);
        if (category == null) {
            throw BusinessException.fail("分类不存在");
        }

        // 只看未删除的自习室：软删的自习室已经从业务上消失，不该继续占着分类
        long rooms = roomMapper.selectCount(new LambdaQueryWrapper<Room>()
                .eq(Room::getCategoryId, id));
        if (rooms > 0) {
            log.info("[删除自习室分类] 拒绝：仍有 {} 间自习室引用 id={}", rooms, id);
            throw BusinessException.of(BizCode.ROOM_CATEGORY_IN_USE);
        }

        roomCategoryMapper.deleteById(id);
        auditLogService.record(operator, AuditAction.DELETE_CATEGORY.getCode(),
                TARGET_ROOM_CATEGORY, id, category.getName(), ip);
        log.info("[删除自习室分类] id={} name={}", id, category.getName());
    }

    // ==================== B13 ~ B16 帖子分类 ====================

    @Override
    public List<CategoryVO> listPostCategories() {
        return postCategoryMapper.selectList(new LambdaQueryWrapper<PostCategory>()
                        .orderByAsc(PostCategory::getCreateTime)
                        .orderByAsc(PostCategory::getId))
                .stream()
                .map(AdminCategoryServiceImpl::toPostVO)
                .toList();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CategoryVO createPostCategory(LoginUser operator, CategorySaveDTO dto, String ip) {
        String name = dto.getName().trim();
        assertPostNameAvailable(name, null);

        PostCategory category = new PostCategory();
        category.setName(name);
        category.setCreateTime(LocalDateTime.now());
        postCategoryMapper.insert(category);

        auditLogService.record(operator, AuditAction.CREATE_CATEGORY.getCode(),
                TARGET_POST_CATEGORY, category.getId(), name, ip);
        log.info("[新增帖子分类] id={} name={}", category.getId(), name);
        return toPostVO(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public CategoryVO updatePostCategory(LoginUser operator, Long id, CategorySaveDTO dto, String ip) {
        PostCategory category = postCategoryMapper.selectById(id);
        if (category == null) {
            throw BusinessException.fail("分类不存在");
        }

        String name = dto.getName().trim();
        assertPostNameAvailable(name, id);

        category.setName(name);
        postCategoryMapper.updateById(category);

        auditLogService.record(operator, AuditAction.UPDATE_CATEGORY.getCode(),
                TARGET_POST_CATEGORY, id, name, ip);
        log.info("[修改帖子分类] id={} name={}", id, name);
        return toPostVO(category);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePostCategory(LoginUser operator, Long id, String ip) {
        PostCategory category = postCategoryMapper.selectById(id);
        if (category == null) {
            throw BusinessException.fail("分类不存在");
        }

        // 帖子是物理删除，所以这里 COUNT 出来的就是现存帖子数，不存在「软删残留」问题
        long posts = postMapper.selectCount(new LambdaQueryWrapper<Post>()
                .eq(Post::getCategoryId, id));
        if (posts > 0) {
            log.info("[删除帖子分类] 拒绝：仍有 {} 篇帖子引用 id={}", posts, id);
            throw BusinessException.of(BizCode.POST_CATEGORY_IN_USE);
        }

        postCategoryMapper.deleteById(id);
        auditLogService.record(operator, AuditAction.DELETE_CATEGORY.getCode(),
                TARGET_POST_CATEGORY, id, category.getName(), ip);
        log.info("[删除帖子分类] id={} name={}", id, category.getName());
    }

    // ==================== 私有工具 ====================

    /** 名称唯一性校验（排除自身，供修改场景使用） */
    private void assertRoomNameAvailable(String name, Long excludeId) {
        boolean exists = roomCategoryMapper.exists(new LambdaQueryWrapper<RoomCategory>()
                .eq(RoomCategory::getName, name)
                .ne(excludeId != null, RoomCategory::getId, excludeId));
        if (exists) {
            throw BusinessException.of(BizCode.CATEGORY_NAME_EXISTS);
        }
    }

    private void assertPostNameAvailable(String name, Long excludeId) {
        boolean exists = postCategoryMapper.exists(new LambdaQueryWrapper<PostCategory>()
                .eq(PostCategory::getName, name)
                .ne(excludeId != null, PostCategory::getId, excludeId));
        if (exists) {
            throw BusinessException.of(BizCode.CATEGORY_NAME_EXISTS);
        }
    }

    private static CategoryVO toRoomVO(RoomCategory c) {
        return new CategoryVO(c.getId(), c.getName(), c.getCreateTime());
    }

    private static CategoryVO toPostVO(PostCategory c) {
        return new CategoryVO(c.getId(), c.getName(), c.getCreateTime());
    }
}
