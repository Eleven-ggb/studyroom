package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.vo.CategoryDistVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 自习室 room 的 Mapper。
 *
 * <p>逻辑删除由 {@code @TableLogic} 自动生效：deleteById 会转成 UPDATE is_deleted=1，
 * 所有 select 自动追加 is_deleted=0。</p>
 *
 * <p><b>SQL 归属约定（详见 ARCH 文档 4.1.1）：</b></p>
 * <ol>
 *   <li>单表条件查询、排序、分页 → 留在 Service 用 {@code LambdaQueryWrapper}，
 *       不要在这里加方法，否则会出现「一半 Wrapper 一半 Mapper」的两套写法；</li>
 *   <li>需要 <b>JOIN</b> 的自习室查询（带分类名、带座位统计等）→ 在这里加方法，
 *       优先写成 {@code resources/mapper/RoomMapper.xml}，字段少时才用 {@code @Select}；</li>
 *   <li>聚合统计（看板的分类分布）→ 同样落在这里。</li>
 * </ol>
 *
 * <p><b>注意：</b>{@code @TableLogic} 只对 BaseMapper 生成的 SQL 生效，
 * 自定义 XML / {@code @Select} 里的 {@code is_deleted=0} 必须自己写。
 * 展示型 JOIN（如历史预约带出自习室名）反而要<b>故意</b>不加该条件，
 * 否则自习室被软删后历史记录会变成空白。</p>
 */
public interface RoomMapper extends BaseMapper<Room> {

    /**
     * 按 id 加排他行锁读取自习室（B20 软删除的前置动作）。
     *
     * <p><b>为什么必须自己写 SQL：</b>{@code selectById} 是快照读（MVCC），两个并发删除
     * 请求会同时读到 is_deleted=0 并通过校验，然后一起往下走。{@code FOR UPDATE} 是当前读，
     * 第二个请求会阻塞在行锁上，等第一个提交后重新读到 is_deleted=1 → 返回 null → 2003，
     * 从而保证「检查 + 删除」这段临界区串行执行。</p>
     *
     * <p><b>为什么手写 is_deleted=0：</b>{@code @TableLogic} 只改写 BaseMapper 生成的 SQL，
     * 注解 SQL 里的逻辑删除条件必须自己带，否则会把已删除的自习室也锁出来。</p>
     *
     * @return 未删除的自习室；不存在或已软删返回 null
     */
    @Select("SELECT * FROM room WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Room selectByIdForUpdate(@Param("id") Long id);

    /**
     * 自习室分类分布（契约 B50）。
     *
     * <p>LEFT JOIN 而不是 INNER JOIN：分类表在左，保证「新加但还没有自习室」的分类
     * 也出现且 count=0；{@code is_deleted=0} 写在 ON 里而不是 WHERE 里 ——
     * 放进 WHERE 会把 LEFT JOIN 退化成 INNER JOIN，空分类就消失了。</p>
     *
     * <p>分类名取 room_category 的当前值，不冗余到 room 上：分类改名后看板应显示新名。</p>
     */
    @Select("""
            SELECT c.id AS categoryId, c.name AS categoryName, COUNT(r.id) AS count
            FROM room_category c
            LEFT JOIN room r ON r.category_id = c.id AND r.is_deleted = 0
            GROUP BY c.id, c.name
            ORDER BY c.id
            """)
    List<CategoryDistVO> countCategoryDist();
}
