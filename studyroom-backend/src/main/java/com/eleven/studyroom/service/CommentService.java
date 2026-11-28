package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.CommentCreateDTO;
import com.eleven.studyroom.dto.PageQuery;
import com.eleven.studyroom.vo.CommentVO;

/**
 * C 端评论（C26 列表 / C27 发表 / C28 我的评论）。
 */
public interface CommentService {

    /** 某帖子的评论列表（按 createTime 倒序，可切 asc） */
    PageResult<CommentVO> pageByPost(Long postId, PageQuery query);

    /**
     * 发表评论，同事务内 post.commentCount +1。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 3001 帖子不存在
     */
    CommentVO create(Long authorId, Long postId, CommentCreateDTO dto);

    /** 我的评论（authorId 强制取 token） */
    PageResult<CommentVO> myPage(Long authorId, PageQuery query);
}
