package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.CommentCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.entity.Comment;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.CommentMapper;
import com.eleven.studyroom.mapper.PostMapper;
import com.eleven.studyroom.service.CommentService;
import com.eleven.studyroom.service.support.UserNameResolver;
import com.eleven.studyroom.vo.CommentVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * C 端评论实现（C26 ~ C28）。
 */
@Slf4j
@Service
public class CommentServiceImpl implements CommentService {

    @Autowired
    private CommentMapper commentMapper;
    @Autowired
    private PostMapper postMapper;
    @Autowired
    private UserNameResolver userNameResolver;

    @Override
    public PageResult<CommentVO> pageByPost(Long postId, PageQuery query) {
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<Comment>()
                .eq(Comment::getPostId, postId);
        appendOrder(wrapper, query.isAsc());
        return selectPage(wrapper, query);
    }

    /**
     * 发表评论。
     *
     * <p><b>为什么先查帖子存在：</b>{@code comment.post_id} 没有数据库外键
     * （DDL 注释写明由应用层保证），不查就会产生永远查不到的孤儿评论，
     * 而且 commentCount 会加到一个不存在的帖子上。</p>
     *
     * <p><b>计数必须是原子 SQL：</b>{@code UPDATE post SET comment_count = comment_count + 1}。
     * 若先 select 出 comment_count 再写回，两个并发评论会互相覆盖，
     * 100 条评论最后可能只显示 98 —— 这是经典的丢更新。</p>
     */
    @Override
    @Transactional(rollbackFor = Exception.class)
    public CommentVO create(Long authorId, Long postId, CommentCreateDTO dto) {
        if (postMapper.selectById(postId) == null) {
            throw BusinessException.of(BizCode.POST_NOT_FOUND);
        }

        Comment comment = new Comment();
        comment.setPostId(postId);
        comment.setContent(dto.getContent().trim());
        comment.setAuthorId(authorId);
        comment.setCreateTime(LocalDateTime.now());
        commentMapper.insert(comment);

        // 与插入同事务：要么「评论 + 计数」都成立，要么都不成立
        postMapper.incrementCommentCount(postId);

        log.info("[C端评论] id={} postId={} authorId={}", comment.getId(), postId, authorId);
        CommentVO vo = toVO(comment);
        userNameResolver.fillAuthorNames(List.of(vo), CommentVO::getAuthorId, CommentVO::setAuthorName);
        return vo;
    }

    @Override
    public PageResult<CommentVO> myPage(Long authorId, PageQuery query) {
        LambdaQueryWrapper<Comment> wrapper = new LambdaQueryWrapper<Comment>()
                .eq(Comment::getAuthorId, authorId);
        appendOrder(wrapper, query.isAsc());
        return selectPage(wrapper, query);
    }

    private PageResult<CommentVO> selectPage(LambdaQueryWrapper<Comment> wrapper, PageQuery query) {
        Page<Comment> result = commentMapper.selectPage(
                new Page<>(query.getPage(), query.getPageSize()), wrapper);
        List<CommentVO> rows = result.getRecords().stream()
                .map(CommentServiceImpl::toVO).toList();
        userNameResolver.fillAuthorNames(rows, CommentVO::getAuthorId, CommentVO::setAuthorName);
        return PageResult.of(result.getTotal(), rows);
    }

    /** 排序：createTime + id（次级键保证同秒评论翻页稳定） */
    private static void appendOrder(LambdaQueryWrapper<Comment> wrapper, boolean asc) {
        if (asc) {
            wrapper.orderByAsc(Comment::getCreateTime).orderByAsc(Comment::getId);
        } else {
            wrapper.orderByDesc(Comment::getCreateTime).orderByDesc(Comment::getId);
        }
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
