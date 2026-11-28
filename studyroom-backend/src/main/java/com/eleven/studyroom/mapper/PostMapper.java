package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eleven.studyroom.entity.Post;
import com.eleven.studyroom.vo.CategoryDistVO;
import com.eleven.studyroom.vo.PostVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 帖子 post 的 Mapper。
 *
 * <p>计数列必须走原子 SQL（{@code SET view_count = view_count + 1}）。
 * 读-改-写（先 select 出 count 再 set 回去）在并发下会丢更新，
 * 5 个并发点赞只可能加到 1，不是 5。</p>
 */
public interface PostMapper extends BaseMapper<Post> {

    /**
     * 帖子分页（契约 C22）。
     *
     * <p><b>为什么放 XML 而不是 LambdaQueryWrapper：</b>{@code sort=hot} 的排序表达式是
     * {@code like_count + comment_count}，MyBatis-Plus 的 Lambda 排序只支持单列，
     * 表达式排序属于「复杂排序」，按架构文档 4.1.1 约定落 Mapper。</p>
     *
     * <p>{@code orderBy} 由 {@code PostListQuery} 用 switch 生成<b>常量片段</b>，
     * 用户传入的 sort 永远不会拼进 SQL（非白名单在 DTO 阶段就 400 了）。</p>
     */
    IPage<PostVO> selectPostPage(IPage<?> page,
                                 @Param("title") String title,
                                 @Param("categoryId") Long categoryId,
                                 @Param("authorId") Long authorId,
                                 @Param("orderBy") String orderBy);

    /**
     * 锁定帖子行（点赞事务用）。
     *
     * <p><b>为什么要 {@code FOR UPDATE}：</b>点赞是「先写 post_like 再改计数」两步。
     * 不加锁时，5 个并发请求里只有 1 个能插入成功，但另外 4 个各自读到的 like_count 是
     * 各自快照的旧值，返回给前端的数字会互相矛盾。先锁住帖子行，让同一帖子的点赞请求串行化：
     * 后来者拿到的一定是前者提交后的最新计数，也可以顺带拿到「当前是否已点赞」的准确答案。</p>
     *
     * <p>只取 id / like_count 两列：避免 images（JSON 列）走不到 TypeHandler 而报错。</p>
     *
     * @return null 表示帖子不存在
     */
    @Select("SELECT id, like_count FROM post WHERE id = #{postId} FOR UPDATE")
    Post lockForLike(@Param("postId") Long postId);

    /** 阅读量 +1（契约 C21/C24，仅在 view_record 当日首次写入成功时调用） */
    @Update("UPDATE post SET view_count = view_count + 1 WHERE id = #{postId}")
    int incrementViewCount(@Param("postId") Long postId);

    /** 点赞数 +1（仅在 post_like 插入 affectedRows=1 时调用） */
    @Update("UPDATE post SET like_count = like_count + 1 WHERE id = #{postId}")
    int incrementLikeCount(@Param("postId") Long postId);

    /**
     * 点赞数 -1（仅在 post_like 删除 affectedRows=1 时调用）。
     *
     * <p>{@code like_count > 0} 是下界保护：该列是 {@code INT UNSIGNED}，
     * 减到 -1 会抛 1690 让整个事务回滚。历史数据不一致时宁可停在 0，也不要让取消失败。</p>
     */
    @Update("UPDATE post SET like_count = like_count - 1 WHERE id = #{postId} AND like_count > 0")
    int decrementLikeCount(@Param("postId") Long postId);

    /** 评论数 +1（契约 C27，与插入评论同事务） */
    @Update("UPDATE post SET comment_count = comment_count + 1 WHERE id = #{postId}")
    int incrementCommentCount(@Param("postId") Long postId);

    /**
     * 帖子分类分布（契约 B51）。
     *
     * <p><b>为什么不加 is_deleted 条件：</b>{@code post} 表根本没有 is_deleted 列 ——
     * 帖子是物理删除，删掉即不存在。所以这里直接 COUNT(p.id)，
     * 与 B48 的 {@code postCount = COUNT(*)} 天然同口径。</p>
     */
    @Select("""
            SELECT c.id AS categoryId, c.name AS categoryName, COUNT(p.id) AS count
            FROM post_category c
            LEFT JOIN post p ON p.category_id = c.id
            GROUP BY c.id, c.name
            ORDER BY c.id
            """)
    List<CategoryDistVO> countCategoryDist();

    /**
     * 评论数原子减一（契约 B31 删评论）。
     *
     * <p><b>为什么不用「先查再 set」：</b>{@code UPDATE post SET comment_count = 5}
     * 这类读-改-写会丢更新 —— 两个管理员同时删评论，都读到 5，都写 4，实际应该是 3。
     * 原子 SQL 让数据库自己做 +1/-1，天然并发安全（契约 2.8 / BR-034）。</p>
     *
     * <p><b>{@code comment_count > 0} 不是多余条件：</b>该列是 {@code INT UNSIGNED}，
     * 减到 -1 会直接抛 1690（BIGINT UNSIGNED value is out of range），整个删评论事务回滚。
     * 加上下界保护后，即使历史数据已经不一致（比如评论被手工删过），
     * 删评论这个主操作仍能成功，计数停在 0 而不是炸掉。</p>
     *
     * @return 受影响行数（0 表示帖子已不存在或计数已是 0）
     */
    @Update("UPDATE post SET comment_count = comment_count - 1 WHERE id = #{postId} AND comment_count > 0")
    int decrementCommentCount(@Param("postId") Long postId);
}
