package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminPostQuery;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.CommentVO;
import com.eleven.studyroom.vo.PostVO;

/**
 * B 端帖子与评论审核（契约 B28 ~ B31）。
 *
 * <p><b>这里是物理删除，不是软删。</b>帖子表没有 is_deleted 列，删掉即不存在 ——
 * 与自习室/座位的软删语义完全不同。原因：帖子属 UGC 内容，违规内容必须真正消失
 * （软删只是列表不显示，内容仍在库里，一旦接口漏加条件就会重新露出）；
 * 而自习室/座位是经营资源，删掉后历史预约还要能显示「当时约的是哪间房」。</p>
 *
 * <p>删帖必须同事务级联清理 {@code comment / post_like / view_record}：
 * 项目已去掉 DB 外键的 ON DELETE CASCADE（见 DDL 注释），应用层不删就是孤儿数据 ——
 * 尤其是 {@code view_record}，残留的浏览记录会让「同一天同一访客」的阅读量去重失效。</p>
 */
public interface AdminPostService {

    /** 帖子分页列表（B28） */
    PageResult<PostVO> pagePosts(AdminPostQuery query);

    /**
     * 删除帖子（B29）：物理删除 + 级联 comment / post_like / view_record。
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=0 帖子不存在
     */
    void deletePost(LoginUser operator, Long id, String ip);

    /**
     * 评论分页列表（B30）。
     *
     * @param author 作者筛选原文：用户 ID 或账号名（见 {@code UserNameResolver#resolveAuthorIds}）
     */
    PageResult<CommentVO> pageComments(Long postId, String author, AdminPageQuery query);

    /**
     * 删除评论（B31）：物理删除 + 同事务把 post.comment_count 原子减 1。
     *
     * @throws com.eleven.studyroom.exception.BusinessException code=0 评论不存在
     */
    void deleteComment(LoginUser operator, Long id, String ip);
}
