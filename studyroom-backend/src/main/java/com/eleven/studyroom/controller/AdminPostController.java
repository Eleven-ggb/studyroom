package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminPageQuery;
import com.eleven.studyroom.dto.AdminPostQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminPostService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.CommentVO;
import com.eleven.studyroom.vo.PostVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

/**
 * B 端帖子与评论审核接口（契约 B28 ~ B31）。
 *
 * <p>两个资源挂在同一个 Controller 上（路径前缀不同），因为业务上它们总是一起用：
 * 删帖要级联删评论、删评论要回写帖子的 commentCount。</p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminPostController {

    private static final Set<String> COMMENT_SORTABLE = Set.of(AdminPageQuery.SORT_CREATE_TIME);

    @Autowired
    private AdminPostService adminPostService;

    /**
     * GET /api/admin/posts —— 帖子分页列表（B28）。
     *
     * @param title      标题模糊
     * @param categoryId 分类精确
     * @param author     作者：用户 ID 或账号名（支持 {@code #} 前缀；先精确后模糊）
     * @param sort       createTime / likeCount / viewCount / commentCount
     */
    @GetMapping("/posts")
    public Result<PageResult<PostVO>> pagePosts(
            @RequestParam(required = false) String title,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        return Result.success(adminPostService.pagePosts(
                AdminPostQuery.from(title, categoryId, author, page, pageSize, sort, order)));
    }

    /**
     * DELETE /api/admin/posts/{id} —— 删除帖子（B29）。
     *
     * <p>物理删除，同事务级联 comment / post_like / view_record；写审计 {@code deleteContent}。</p>
     */
    @DeleteMapping("/posts/{id}")
    public Result<Void> deletePost(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminPostService.deletePost(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }

    /**
     * GET /api/admin/comments —— 评论分页列表（B30）。
     *
     * @param postId   所属帖子精确
     * @param author   作者：用户 ID 或账号名（支持 {@code #} 前缀；先精确后模糊）
     */
    @GetMapping("/comments")
    public Result<PageResult<CommentVO>> pageComments(
            @RequestParam(required = false) Long postId,
            @RequestParam(required = false) String author,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminPageQuery query = AdminPageQuery.from(page, pageSize, sort, order,
                COMMENT_SORTABLE, AdminPageQuery.SORT_CREATE_TIME, false);
        return Result.success(adminPostService.pageComments(postId, author, query));
    }

    /**
     * DELETE /api/admin/comments/{id} —— 删除评论（B31）。
     *
     * <p>物理删除，同事务 {@code comment_count = comment_count - 1}；写审计 {@code deleteContent}。</p>
     */
    @DeleteMapping("/comments/{id}")
    public Result<Void> deleteComment(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminPostService.deleteComment(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
