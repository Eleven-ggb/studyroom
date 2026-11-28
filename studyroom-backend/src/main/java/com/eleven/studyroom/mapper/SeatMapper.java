package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.eleven.studyroom.entity.Seat;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 座位 seat 的 Mapper。
 *
 * <p><b>这里为什么有三个「绕开 @TableLogic」的方法：</b>座位表的唯一键
 * {@code uk_room_seatno(room_id, seat_no)} <b>不包含 is_deleted</b>，
 * 也就是说「软删掉的座位」依然占着那个编号。于是：</p>
 * <ol>
 *   <li>批量生成 / CSV 导入前必须能看到<b>包含已软删</b>的座位，否则会撞唯一键；</li>
 *   <li>撞上之后要能把那一行「复活」（is_deleted=0），而 {@code updateById} 会被
 *       MP 自动追加 {@code AND is_deleted=0}，永远更新不到已删行 —— 只能手写 SQL；</li>
 *   <li>软删前的加锁读取同理必须是当前读。</li>
 * </ol>
 */
public interface SeatMapper extends BaseMapper<Seat> {

    /**
     * 按 id 加排他行锁读取座位（B25 软删除的前置动作）。
     *
     * <p>{@code SELECT *} 而不是列举列：{@code row}/{@code col} 是 MySQL 8 的保留字，
     * 手写列名必须加反引号，用 * 可以避开这个坑（结果集列名由驱动负责映射）。</p>
     *
     * @return 未删除的座位；不存在或已软删返回 null
     */
    @Select("SELECT * FROM seat WHERE id = #{id} AND is_deleted = 0 FOR UPDATE")
    Seat selectByIdForUpdate(@Param("id") Long id);

    /**
     * 取某自习室下的全部座位，<b>包含已软删的</b>。
     *
     * <p>用途只有一个：批量生成/导入时判断「这个编号是否已被占用」。对业务查询，
     * 请继续用 Wrapper（会自动过滤 is_deleted=0）。</p>
     */
    @Select("SELECT * FROM seat WHERE room_id = #{roomId}")
    List<Seat> selectAllByRoomIncludeDeleted(@Param("roomId") Long roomId);

    /**
     * 复活一个被软删的座位，同时刷新行列与 landmark。
     *
     * <p><b>为什么不删旧行重新 INSERT：</b>历史预约的 {@code seat_id} 指向这条记录，
     * 删了再插会得到新 id，历史预约就指向一个不存在的座位了。复活能保住 id，
     * 「同一张物理座位」的语义也才成立。</p>
     *
     * @return 受影响行数（正常为 1）
     */
    @Update("UPDATE seat SET is_deleted = 0, room_id = #{roomId}, `row` = #{row}, "
            + "`col` = #{col}, landmark = #{landmark} WHERE id = #{id}")
    int revive(@Param("id") Long id,
               @Param("roomId") Long roomId,
               @Param("row") Integer row,
               @Param("col") Integer col,
               @Param("landmark") Integer landmark);
}
