package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.PostCreateDTO;
import com.eleven.studyroom.dto.PostListQuery;
import com.eleven.studyroom.vo.PostLikeVO;
import com.eleven.studyroom.vo.PostVO;

/**
 * C 端帖子（C22 列表 / C23 发帖 / C24 详情 / C25 点赞）。
 */
public interface PostService {

    /**
     * 帖子列表。
     *
     * @param currentUserId 当前登录用户，未登录传 null（liked 固定 false）
     */
    PageResult<PostVO> page(PostListQuery query, Long currentUserId);

    /** 发帖，authorId 由调用方从 token 取，DTO 里不存在该字段 */
    PostVO create(Long authorId, PostCreateDTO dto);

    /**
     * 帖子详情，当日首次访问使 viewCount +1。
     *
     * @param currentUserId 未登录传 null
     * @param visitorId     访客标识（浏览去重）
     * @throws com.eleven.studyroom.exception.BusinessException 3001 帖子不存在
     */
    PostVO detail(Long id, Long currentUserId, String visitorId);

    /**
     * 设置点赞状态（真幂等）。
     *
     * @param liked true=点赞 / false=取消，重复提交同一状态不重复计数
     * @throws com.eleven.studyroom.exception.BusinessException 3001 帖子不存在
     */
    PostLikeVO setLiked(Long userId, Long postId, boolean liked);
}
