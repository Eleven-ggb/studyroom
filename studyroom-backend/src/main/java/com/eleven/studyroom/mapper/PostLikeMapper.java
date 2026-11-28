package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.PostLike;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.Collection;
import java.util.List;

/**
 * 帖子点赞 post_like 的 Mapper。
 *
 * <p><b>幂等的落点就在这里：</b>{@code uk_post_user(post_id, user_id)} 是唯一索引，
 * {@code INSERT IGNORE} 让重复点赞变成「0 行受影响」而不是 1062 异常；
 * 业务层只看 affectedRows 决定要不要给 like_count +1。这样「重复提交同一状态」
 * 天然不报错也不重复计数（契约 C25 / 2.8）。</p>
 *
 * <p><b>为什么不用「先 select 再 insert」：</b>那是典型的竞态写法 ——
 * 两个并发请求都查到「没点过」，都去 insert，一个成功一个撞唯一键抛异常。
 * 让数据库的唯一索引做裁决，业务层只处理结果。</p>
 */
public interface PostLikeMapper extends BaseMapper<PostLike> {

    /**
     * 幂等点赞。
     *
     * @return 1 = 本次真正新增（需要 like_count +1）；0 = 早已点过（忽略）
     */
    @Insert("INSERT IGNORE INTO post_like(post_id, user_id, create_time) "
            + "VALUES(#{postId}, #{userId}, NOW())")
    int insertIgnore(@Param("postId") Long postId, @Param("userId") Long userId);

    /**
     * 取消点赞。
     *
     * @return 1 = 本次真正删除（需要 like_count -1）；0 = 本来就没点过（忽略）
     */
    @Delete("DELETE FROM post_like WHERE post_id = #{postId} AND user_id = #{userId}")
    int deleteByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

    /** 当前用户是否已点赞该帖（C24 详情 liked） */
    @Select("SELECT COUNT(*) FROM post_like WHERE post_id = #{postId} AND user_id = #{userId}")
    int countByPostAndUser(@Param("postId") Long postId, @Param("userId") Long userId);

    /**
     * 批量查当前用户在本页帖子里的点赞记录（C22 列表派生 liked）。
     *
     * <p>一次 IN 查询代替「每行查一次」的 N+1：一页最多 100 行，
     * 逐行查就是 100 次往返，列表接口耗时会因此放大一个数量级。</p>
     */
    @Select("""
            <script>
            SELECT post_id FROM post_like
            WHERE user_id = #{userId}
              AND post_id IN
              <foreach collection="postIds" item="pid" open="(" separator="," close=")">#{pid}</foreach>
            </script>
            """)
    List<Long> selectLikedPostIds(@Param("userId") Long userId,
                                  @Param("postIds") Collection<Long> postIds);
}
