package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminPostQuery;
import com.eleven.studyroom.entity.Comment;
import com.eleven.studyroom.entity.Post;
import com.eleven.studyroom.entity.PostLike;
import com.eleven.studyroom.entity.ViewRecord;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.CommentMapper;
import com.eleven.studyroom.mapper.PostLikeMapper;
import com.eleven.studyroom.mapper.PostMapper;
import com.eleven.studyroom.mapper.ViewRecordMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminPostService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.service.support.AuthorFilter;
import com.eleven.studyroom.service.support.UserNameResolver;
import com.eleven.studyroom.vo.CommentVO;
import com.eleven.studyroom.vo.PostVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * B 端帖子与评论审核实现（B28 ~ B31）。
 */
@Slf4j
@Service
public class AdminPostServiceImpl implements AdminPostService {

    /** view_record.target_type 中帖子的取值 */
    private static final String VIEW_TARGET_POST = "post";
    private static final String TARGET_POST = "post";
    private static final String TARGET_COMMENT = "comment";
    /** 审计展示用名称截断长度 */
    private static final int NAME_PREVIEW_LENGTH = 30;

    @Autowired
    private PostMapper postMapper;
    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private PostLikeMapper postLikeMapper;
    @Autowired
    private ViewRecordMapper viewRecordMapper;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private UserNameResolver userNameResolver;

    // ==================== B28 帖子列表 ====================

    @Override
    public PageResult<PostVO> pagePosts(AdminPostQuery query) {
        // 作者筛选收的是「ID 或账号名」原文，这里统一解析成 ID 集合；
        // 查无此人时直接返回空页 —— 不能让空集合进 IN，那会拼出 IN () 变成 500
        AuthorFilter author = userNameResolver.resolveAuthorIds(query.getAuthor());
        if (author.matchesNothing()) {
            log.debug("[B端帖子列表] 作者筛选无匹配：author={}", query.getAuthor());
            return PageResult.empty();
        }

        LambdaQueryWrapper<Post> wrapper = new LambdaQueryWrapper<Post>()
                .like(query.getTitle() != null, Post::getTitle, query.getTitle())
                .eq(query.getCategoryId() != null, Post::getCategoryId, query.getCategoryId())
                .in(author.applied(), Post::getAuthorId, author.ids());

        // 排序字段已在 DTO 里白名单校验，这里只会命中四个分支之一
        switch (query.getSort()) {
            case "likeCount" -> orderBy(wrapper, query.isAsc(), 1);
            case "viewCount" -> orderBy(wrapper, query.isAsc(), 2);
            case "commentCount" -> orderBy(wrapper, query.isAsc(), 3);
            default -> orderBy(wrapper, query.isAsc(), 0);
        }

        Page<Post> result = postMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<PostVO> rows = result.getRecords().stream().map(AdminPostServiceImpl::toVO).toList();
        // authorId → 账号名：一页一次 IN 查询，避免 N+1；查不到的名字留空由前端回落 ID
        userNameResolver.fillAuthorNames(rows, PostVO::getAuthorId, PostVO::setAuthorName);

        log.debug("[B端帖子列表] title={} categoryId={} author={} ids={} sort={} total={}",
                query.getTitle(), query.getCategoryId(), query.getAuthor(), author.ids(),
                query.getSort(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== B29 删除帖子 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deletePost(LoginUser operator, Long id, String ip) {
        Post post = postMapper.selectById(id);
        if (post == null) {
            // 契约 B29：目标不存在按 code=0（派生）
            throw BusinessException.fail("帖子不存在或已删除");
        }

        // 级联清理顺序：先清子表再删主表。反过来也能删（无外键约束），
        // 但先删主表会让后续子表删除「找不到父记录」难以核对影响行数。
        int comments = commentMapper.delete(new LambdaQueryWrapper<Comment>()
                .eq(Comment::getPostId, id));
        int likes = postLikeMapper.delete(new LambdaQueryWrapper<PostLike>()
                .eq(PostLike::getPostId, id));
        // 浏览记录是多态表（target_type + target_id），必须带上 post 类型，否则会误删同 id 的资讯浏览记录
        int views = viewRecordMapper.delete(new LambdaQueryWrapper<ViewRecord>()
                .eq(ViewRecord::getTargetType, VIEW_TARGET_POST)
                .eq(ViewRecord::getTargetId, id));
        postMapper.deleteById(id);

        auditLogService.record(operator, AuditAction.DELETE_CONTENT.getCode(),
                TARGET_POST, id, preview(post.getTitle()), ip);
        log.info("[删除帖子] id={} 级联删除 comment={} post_like={} view_record={}",
                id, comments, likes, views);
    }

    // ==================== B30 评论列表 ====================

    @Override
    public PageResult<CommentVO> pageComments(Long postId, String author, AdminPageQuery query) {
        // 与 B28 同一套解析：作者列显示账号名，筛选框就必须能按账号名查
        AuthorFilter filter = userNameResolver.resolveAuthorIds(author);
        if (filter.matchesNothing()) {
            log.debug("[B端评论列表] 作者筛选无匹配：author={}", author);
            return PageResult.empty();
        }

        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<Comment>()
                .eq(postId != null, Comment::getPostId, postId)
                .in(filter.applied(), Comment::getAuthorId, filter.ids());
        if (query.isAsc()) {
            wrapper.orderByAsc(Comment::getCreateTime).orderByAsc(Comment::getId);
        } else {
            wrapper.orderByDesc(Comment::getCreateTime).orderByDesc(Comment::getId);
        }

        Page<Comment> result = commentMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<CommentVO> rows = result.getRecords().stream().map(AdminPostServiceImpl::toVO).toList();
        userNameResolver.fillAuthorNames(rows, CommentVO::getAuthorId, CommentVO::setAuthorName);

        log.debug("[B端评论列表] postId={} author={} ids={} total={}",
                postId, author, filter.ids(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== B31 删除评论 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteComment(LoginUser operator, Long id, String ip) {
        Comment comment = commentMapper.selectById(id);
        if (comment == null) {
            throw BusinessException.fail("评论不存在或已删除");
        }

        commentMapper.deleteById(id);
        // 原子减一：避免「先查再 set」在并发删除时丢更新；
        // 带 comment_count > 0 下界，防止无符号列减到 -1 抛 1690 导致整个事务回滚
        postMapper.decrementCommentCount(comment.getPostId());

        auditLogService.record(operator, AuditAction.DELETE_CONTENT.getCode(),
                TARGET_COMMENT, id, preview(comment.getContent()), ip);
        log.info("[删除评论] id={} postId={} authorId={}",
                id, comment.getPostId(), comment.getAuthorId());
    }

    // ==================== 私有工具 ====================

    /**
     * 按字段序号追加排序（0=createTime / 1=likeCount / 2=viewCount / 3=commentCount）。
     *
     * <p>用序号而不是直接传 SFunction：Lambda 方法引用的类型推断在 switch 表达式里
     * 会变得很啰嗦，而这里只有四个固定分支，序号反而更清楚。</p>
     *
     * <p>所有分支都追加 id 作次级键，保证同值数据在翻页时顺序稳定。</p>
     */
    private static void orderBy(LambdaQueryWrapper<Post> wrapper, boolean asc, int field) {
        switch (field) {
            case 1 -> {
                if (asc) {
                    wrapper.orderByAsc(Post::getLikeCount).orderByAsc(Post::getId);
                } else {
                    wrapper.orderByDesc(Post::getLikeCount).orderByDesc(Post::getId);
                }
            }
            case 2 -> {
                if (asc) {
                    wrapper.orderByAsc(Post::getViewCount).orderByAsc(Post::getId);
                } else {
                    wrapper.orderByDesc(Post::getViewCount).orderByDesc(Post::getId);
                }
            }
            case 3 -> {
                if (asc) {
                    wrapper.orderByAsc(Post::getCommentCount).orderByAsc(Post::getId);
                } else {
                    wrapper.orderByDesc(Post::getCommentCount).orderByDesc(Post::getId);
                }
            }
            default -> {
                if (asc) {
                    wrapper.orderByAsc(Post::getCreateTime).orderByAsc(Post::getId);
                } else {
                    wrapper.orderByDesc(Post::getCreateTime).orderByDesc(Post::getId);
                }
            }
        }
    }

    /** 审计展示名：标题/正文截断，避免超长内容把审计列表撑爆 */
    private static String preview(String text) {
        if (text == null) {
            return "";
        }
        String trimmed = text.strip();
        return trimmed.length() <= NAME_PREVIEW_LENGTH
                ? trimmed
                : trimmed.substring(0, NAME_PREVIEW_LENGTH) + "…";
    }

    private static PostVO toVO(Post post) {
        PostVO vo = new PostVO();
        vo.setId(post.getId());
        vo.setTitle(post.getTitle());
        vo.setContent(post.getContent());
        vo.setCategoryId(post.getCategoryId());
        vo.setAuthorId(post.getAuthorId());
        // images 是 JSON 列，实体会是 null；VO 给空数组，前端可以直接 v-for 不必判空
        vo.setImages(post.getImages() == null ? List.of() : post.getImages());
        vo.setViewCount(post.getViewCount());
        vo.setLikeCount(post.getLikeCount());
        vo.setCommentCount(post.getCommentCount());
        // 后台审核视角没有「当前管理员点赞」的概念，固定 false 以对齐 C 端结构
        vo.setLiked(false);
        vo.setCreateTime(post.getCreateTime());
        return vo;
    }

    private static CommentVO toVO(Comment comment) {
        CommentVO vo = new CommentVO();
        vo.setId(comment.getId());
        vo.setPostId(comment.getPostId());
        vo.setContent(comment.getContent());
        vo.setAuthorId(comment.getAuthorId());
        vo.setCreateTime(comment.getCreateTime());
        return vo;
    }
}
