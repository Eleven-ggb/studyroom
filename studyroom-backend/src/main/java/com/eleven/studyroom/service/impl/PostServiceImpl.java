package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.PostCreateDTO;
import com.eleven.studyroom.dto.PostListQuery;
import com.eleven.studyroom.entity.Post;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.PostCategoryMapper;
import com.eleven.studyroom.mapper.PostLikeMapper;
import com.eleven.studyroom.mapper.PostMapper;
import com.eleven.studyroom.service.PostService;
import com.eleven.studyroom.service.support.UserNameResolver;
import com.eleven.studyroom.service.support.ViewCounter;
import com.eleven.studyroom.vo.PostLikeVO;
import com.eleven.studyroom.vo.PostVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * C 端帖子实现（C22 ~ C25）。
 */
@Slf4j
@Service
public class PostServiceImpl implements PostService {

    /** 标题长度上限（与 post.title varchar(100) 对齐） */
    private static final int TITLE_MAX_LENGTH = 100;
    /** 配图数量上限（契约 C23） */
    private static final int IMAGE_MAX_COUNT = 9;

    @Autowired
    private PostMapper postMapper;
    @Autowired
    private PostLikeMapper postLikeMapper;
    @Autowired
    private PostCategoryMapper postCategoryMapper;
    @Autowired
    private ViewCounter viewCounter;
    @Autowired
    private UserNameResolver userNameResolver;

    // ==================== C22 列表 ====================

    @Override
    public PageResult<PostVO> page(PostListQuery query, Long currentUserId) {
        IPage<PostVO> result = postMapper.selectPostPage(
                new Page<>(query.getPage(), query.getPageSize()),
                query.getTitle(), query.getCategoryId(), query.getAuthorId(), query.orderBy());

        List<PostVO> rows = result.getRecords();
        // 默认 false：未登录、或本页没有任何点赞记录时都是这个值（契约 C22「未登录固定 false」）
        rows.forEach(vo -> vo.setLiked(false));
        // authorName 不是内容表的列，靠一次 IN 查询补齐（XML 里不 JOIN user，
        // 免得这个热点列表的 SQL 因为多一张表而变复杂）
        userNameResolver.fillAuthorNames(rows, PostVO::getAuthorId, PostVO::setAuthorName);

        if (currentUserId != null && !rows.isEmpty()) {
            List<Long> postIds = rows.stream().map(PostVO::getId).toList();
            Set<Long> likedIds = new HashSet<>(
                    postLikeMapper.selectLikedPostIds(currentUserId, postIds));
            rows.forEach(vo -> vo.setLiked(likedIds.contains(vo.getId())));
        }

        log.debug("[C端帖子列表] title={} categoryId={} authorId={} sort={} total={}",
                query.getTitle(), query.getCategoryId(), query.getAuthorId(),
                query.getSort(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== C23 发帖 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public PostVO create(Long authorId, PostCreateDTO dto) {
        String title = dto.getTitle().trim();
        if (title.length() > TITLE_MAX_LENGTH) {
            // @Size 已拦过一次，这里兜住「首尾空格被 trim 后仍超长」的边界
            throw badRequest("标题不能超过 " + TITLE_MAX_LENGTH + " 字");
        }
        if (postCategoryMapper.selectById(dto.getCategoryId()) == null) {
            // 契约未给业务码，按参数错误处理（HTTP 400 + code=0）
            throw badRequest("帖子分类不存在");
        }

        Post post = new Post();
        post.setTitle(title);
        post.setContent(dto.getContent());
        post.setCategoryId(dto.getCategoryId());
        post.setAuthorId(authorId);
        post.setImages(normalizeImages(dto.getImages()));
        // 三个计数由数据库默认值起步，这里显式写 0，避免依赖 DDL 默认值
        post.setViewCount(0);
        post.setLikeCount(0);
        post.setCommentCount(0);
        post.setCreateTime(LocalDateTime.now());
        postMapper.insert(post);

        log.info("[C端发帖] id={} authorId={} categoryId={} images={}",
                post.getId(), authorId, post.getCategoryId(),
                post.getImages() == null ? 0 : post.getImages().size());
        PostVO vo = toVO(post);
        userNameResolver.fillAuthorNames(List.of(vo), PostVO::getAuthorId, PostVO::setAuthorName);
        return vo;
    }

    // ==================== C24 详情 ====================

    /**
     * 帖子详情 + 阅读量累加。
     *
     * <p>事务边界与 C21 资讯详情一致：浏览记录与 view_count+1 必须同时生效，
     * 否则唯一索引占位成功而计数失败时，这次访问当天再也补不回来。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PostVO detail(Long id, Long currentUserId, String visitorId) {
        Post post = postMapper.selectById(id);
        if (post == null) {
            throw BusinessException.of(BizCode.POST_NOT_FOUND);
        }

        if (viewCounter.recordOnce(visitorId, ViewCounter.TARGET_POST, id)) {
            postMapper.incrementViewCount(id);
            // 重新查一次，让响应里的 viewCount 包含本次访问
            post = postMapper.selectById(id);
        }

        PostVO vo = toVO(post);
        // 未登录固定 false；已登录才查一次 post_like
        vo.setLiked(currentUserId != null
                && postLikeMapper.countByPostAndUser(id, currentUserId) > 0);
        userNameResolver.fillAuthorNames(List.of(vo), PostVO::getAuthorId, PostVO::setAuthorName);
        return vo;
    }

    // ==================== C25 点赞 ====================

    /**
     * 设置点赞状态（真幂等）。
     *
     * <p><b>三步都在同一个事务里：</b>写 post_like → 判 affectedRows → 改 like_count。
     * 少任何一步都会出现「点了赞但数字没动」或「数字涨了但没记录」。</p>
     *
     * <p><b>为什么先锁帖子行：</b>见 {@link PostMapper#lockForLike}。除了让返回的
     * likeCount 准确，它还顺带解决了「帖子正在被管理员删除时点赞插进孤儿记录」的问题
     * —— 删帖事务同样要拿这行锁。</p>
     *
     * <p><b>幂等的判定只看 affectedRows：</b>重复点赞时 INSERT IGNORE 返回 0，
     * 这时既不加计数也不报错，直接返回当前状态。这正是「目标状态式」而非「toggle 式」的价值。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public PostLikeVO setLiked(Long userId, Long postId, boolean liked) {
        Post locked = postMapper.lockForLike(postId);
        if (locked == null) {
            throw BusinessException.of(BizCode.POST_NOT_FOUND);
        }
        int likeCount = locked.getLikeCount() == null ? 0 : locked.getLikeCount();

        if (liked) {
            int inserted = postLikeMapper.insertIgnore(postId, userId);
            if (inserted == 1) {
                postMapper.incrementLikeCount(postId);
                likeCount += 1;
            }
        } else {
            int deleted = postLikeMapper.deleteByPostAndUser(postId, userId);
            if (deleted == 1) {
                // 与 Mapper 里的 like_count > 0 下界保持一致，避免响应出现 -1
                postMapper.decrementLikeCount(postId);
                likeCount = Math.max(0, likeCount - 1);
            }
        }

        log.debug("[C端点赞] postId={} userId={} liked={} likeCount={}",
                postId, userId, liked, likeCount);
        PostLikeVO vo = new PostLikeVO();
        vo.setLiked(liked);
        vo.setLikeCount(likeCount);
        return vo;
    }

    // ==================== 私有工具 ====================

    /**
     * 校验并归一化配图。
     *
     * <p>只接受 http/https 绝对地址：前端传相对路径或 {@code javascript:} 这类伪协议时，
     * 渲染层很容易变成 XSS 面。数量 {@code @Size} 已拦，这里再兜一次是因为
     * 「DTO 校验被绕过」的成本太高（比如以后加了批量导入入口）。</p>
     */
    private static List<String> normalizeImages(List<String> images) {
        if (images == null || images.isEmpty()) {
            return null;
        }
        if (images.size() > IMAGE_MAX_COUNT) {
            throw badRequest("配图最多 " + IMAGE_MAX_COUNT + " 张");
        }
        for (int i = 0; i < images.size(); i++) {
            String url = images.get(i);
            if (url == null || url.isBlank()) {
                throw badRequest("第 " + (i + 1) + " 张配图地址为空");
            }
            String trimmed = url.trim();
            if (!trimmed.startsWith("http://") && !trimmed.startsWith("https://")) {
                throw badRequest("第 " + (i + 1) + " 张配图不是合法的 URL");
            }
            images.set(i, trimmed);
        }
        return images;
    }

    private static BusinessException badRequest(String msg) {
        return new BusinessException(BizCode.FAIL.getCode(), msg, HttpStatus.BAD_REQUEST);
    }

    private static PostVO toVO(Post post) {
        PostVO vo = new PostVO();
        vo.setId(post.getId());
        vo.setTitle(post.getTitle());
        vo.setContent(post.getContent());
        vo.setCategoryId(post.getCategoryId());
        vo.setAuthorId(post.getAuthorId());
        // images 是 JSON 列，无配图时为 null；VO 统一给空数组，前端可直接遍历
        vo.setImages(post.getImages() == null ? List.of() : post.getImages());
        vo.setViewCount(post.getViewCount());
        vo.setLikeCount(post.getLikeCount());
        vo.setCommentCount(post.getCommentCount());
        vo.setLiked(false);
        vo.setCreateTime(post.getCreateTime());
        return vo;
    }
}
