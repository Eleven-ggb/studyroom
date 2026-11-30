package com.eleven.studyroom.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.vo.HotRoomVO;
import com.eleven.studyroom.vo.ReservationVO;
import com.eleven.studyroom.vo.TimeSlotPreferenceVO;
import com.eleven.studyroom.vo.TrendPointVO;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 预约 reservation 的 Mapper。
 *
 * <p><b>分工：</b>单表条件查询（座位图取占用座位、取消前的归属校验）留在 Service 用
 * {@code LambdaQueryWrapper}；需要 JOIN 派生字段的（我的预约列表 / 后续 B26 预约管理）
 * 和「按状态 CAS 写入」的落在这里，见 ARCH 文档 4.1.1。</p>
 *
 * <p><b>为什么 CAS 不写成 Wrapper：</b>{@code UPDATE reservation SET reserve_status=2
 * WHERE id=? AND user_id=? AND reserve_status=0} 是一条自洽的条件更新，
 * 用 {@code update(entity, wrapper)} 会先把实体所有非空字段一起 SET 进去
 * （包括 createTime 等不该动的列），既慢又容易把并发修改覆盖掉。</p>
 *
 * <p><b>生成列禁止出现在 SET/VALUES</b>（MySQL ERROR 3105）：本接口的两条 SQL 都只改
 * {@code reserve_status}，{@code active_key}/{@code user_active_key} 由 DB 自动重算——
 * 取消后自动变 NULL，座位当场释放，不需要应用层干预。</p>
 */
public interface ReservationMapper extends BaseMapper<Reservation> {

    /**
     * 我的预约分页（契约 C16），LEFT JOIN 派生 roomName / seatNo / slotName / username。
     *
     * <p><b>故意不对 room / seat 加 {@code is_deleted=0}</b>（契约 BR-030）：
     * 历史预约即使座位或自习室后来被软删，也要能显示当时的名字，否则列表出现空白行。</p>
     *
     * <p>分页由 {@code PaginationInnerInterceptor} 改写：首个 {@code IPage} 参数会被自动
     * 追加 LIMIT 并执行 count，方法体里不需要（也不能）手写 LIMIT。</p>
     *
     * @param page          分页参数（current/size 由 Service 归一化后传入）
     * @param userId        当前用户 id，取自 JWT
     * @param reserveStatus 状态筛选，null 表示不限
     * @param asc           是否按 createTime 升序（默认 false）
     */
    IPage<ReservationVO> selectMyPage(IPage<?> page,
                                      @Param("userId") Long userId,
                                      @Param("reserveStatus") Integer reserveStatus,
                                      @Param("asc") boolean asc);

    /**
     * 用户取消预约（契约 C17 的 CAS 模板）。
     *
     * <p>带 {@code user_id = #{userId}} 是防越权的关键：即使有人猜到别人的预约 id，
     * 也只会更新 0 行。返回受影响行数，Service 据此判定 2002。</p>
     *
     * @return 受影响行数（0 表示已被取消/已完成/不属于该用户）
     */
    int cancelByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * B 端预约分页（契约 B26）：多条件 + JOIN 派生的全量查询。
     *
     * <p>与 C16 的差别：不限定 userId，且 username / roomName 是作用在 JOIN 结果上的模糊条件，
     * 用 Wrapper 写不出来（会退化成 N+1 查 id），所以必须落 SQL。</p>
     *
     * <p><b>排序为什么用 {@code ${orderBy}}：</b>传入值由
     * {@code AdminReservationQuery#getOrderBy()} 在 Java 侧按白名单 switch 生成，
     * 是固定常量片段而非用户原始输入，不存在注入面。用 {@code choose} 分支写的话，
     * 要写 3 字段 × 2 方向 = 6 组条件，可读性反而更差。</p>
     *
     * @param reserveDate 预约日期精确筛选，可空
     */
    IPage<ReservationVO> selectAdminPage(IPage<?> page,
                                         @Param("userId") Long userId,
                                         @Param("username") String username,
                                         @Param("roomName") String roomName,
                                         @Param("timeSlot") Integer timeSlot,
                                         @Param("reserveDate") LocalDate reserveDate,
                                         @Param("reserveStatus") Integer reserveStatus,
                                         @Param("orderBy") String orderBy);

    /**
     * 管理员强制取消（契约 B27）。
     *
     * <p>与 C17 的 {@link #cancelByIdAndUser} 的<b>唯一区别是 CAS 条件里不带 user_id</b> ——
     * 管理员有权取消任何人的预约。仍保留 {@code reserve_status = 0} 条件：
     * 已完成 / 已取消 / 已释放的单子不能被「取消」，否则历史事实会被改写。</p>
     *
     * <p><b>不写 settle_time</b>：取消不是结单，settle_time 只属于 reserve_status=1。
     * 写它会污染 B49「按 settle_time 分组的结单量」统计。</p>
     *
     * @return 受影响行数（0 表示预约不存在或已非待使用）
     */
    int forceCancelById(@Param("id") Long id);

    /**
     * 按 id + userId 查单条 VO（签到幂等分支用）。
     *
     * <p>为什么不在 Service 里用 {@code selectById} 再查 room/seat 拼 VO：签到成功后前端要
     * 「就地更新该行」，需要与列表完全一致的派生字段（roomName / seatNo / slotName / checkinTime）。
     * 复用 {@code listColumns} 的 JOIN，一次性取全，避免三次额外查询与两端口径漂移。</p>
     *
     * @return 未命中返回 null（调用方按 2007 处理）
     */
    ReservationVO selectVoByIdAndUser(@Param("id") Long id, @Param("userId") Long userId);

    /**
     * 用户自助签到（C32）：CAS {@code 0 → 4} 并写 check_in_time。
     *
     * <p>带 {@code user_id} 防越权，带 {@code reserve_status = 0} 防重复/并发：
     * 返回 0 行说明该预约已被取消、被定时任务释放，或已被另一个并发请求签过，
     * Service 据此重查一次区分「幂等成功」与「状态不符」。</p>
     *
     * <p><b>不改 active_key</b>：0→4 时生成列值不变（表达式已含 IN (0,4)），
     * 座位继续占用到 endTime；手写生成列会触发 MySQL ERROR 3105。</p>
     *
     * @param checkInTime 签到时刻，由调用方按业务时区生成（不依赖 DB 的 NOW()）
     * @return 受影响行数（0 表示未命中 CAS 条件）
     */
    int checkInByIdAndUser(@Param("id") Long id,
                           @Param("userId") Long userId,
                           @Param("checkInTime") LocalDateTime checkInTime);

    /**
     * 管理员代核销（B52）：CAS {@code 0 → 4} 并写 check_in_time，<b>不带 userId</b>。
     *
     * <p>与 {@link #checkInByIdAndUser} 的唯一差别是权限维度：B 端已由 token + 角色鉴权，
     * 管理员可核销任何人的预约。时间窗校验（[startTime, endTime]）在 Service 完成，
     * SQL 只负责原子状态迁移。</p>
     *
     * @return 受影响行数（0 表示未命中 CAS 条件）
     */
    int forceCheckInById(@Param("id") Long id, @Param("checkInTime") LocalDateTime checkInTime);

    /**
     * 定时任务：把「时段已结束且仍未签到」的待使用预约置为已释放(3)（爽约）。
     *
     * <p><b>时点为什么是 endTime 而不是 startTime + 30 分钟</b>：签到窗口 13:30 关闭后，
     * 记录仍是待使用(0)，直到 endTime 才释放。这样 13:30–endTime 之间调用签到能稳定返回
     * 2009「已过签到时间」而非 2010「状态不可签到」；且该时段已开始、系统禁止再预约（2006），
     * 提前释放不会产生可再售座位。详见 PRD V2.9 的 6.3 / 6.4。</p>
     *
     * <p>SQL 用相关子查询从 {@code time_slot_dictionary} 取 endTime，让 DB 自己算时段结束时刻，
     * 避免把三个时段硬编码进 Java；{@code now} 由调用方传入（业务时区），
     * 不依赖 DB 会话时区，部署到 UTC 容器也不会偏 8 小时。</p>
     *
     * <p><b>为什么是「单表 UPDATE + 子查询」而不是 JOIN：</b>MySQL 的多表 UPDATE 不支持
     * {@code ORDER BY / LIMIT}，而分批限流又必须要 LIMIT，二者只能二选一 ——
     * 选 LIMIT，把 JOIN 降级成标量子查询。</p>
     *
     * @param now   业务当前时刻
     * @param limit 单批上限，防止一次锁过多行
     * @return 本批实际更新行数（&lt; limit 说明已处理完）
     */
    int releaseExpired(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 定时任务：把「时段已结束且已签到」的预约置为已完成(1) 并写 settle_time。
     *
     * <p>必须与 {@link #releaseExpired} 按状态分流成两条 SQL：合写成一条
     * {@code SET status = CASE ...} 会让 settle_time 无法只对 4 生效，
     * 而且 B49 趋势图按 settle_time 分组，漏写会让 used 曲线恒为 0。</p>
     *
     * @return 本批实际更新行数
     */
    int settleCheckedIn(@Param("now") LocalDateTime now, @Param("limit") int limit);

    /**
     * 近 7 天「新增预约」趋势（契约 B49，type=create）。
     *
     * <p>按 {@code create_time} 分组：统计的是「每天有多少人下单」，与预约日期无关 ——
     * 用户可能今天就把下周的座位订了，那笔单子必须计到今天。</p>
     *
     * <p><b>不过滤 reserve_status</b>：这是一个「提交量」指标，取消掉的那些单子当时
     * 确实被提交过，把它们剔掉会让历史曲线随着取消行为往后变动。</p>
     *
     * <p>区间用左闭右开 {@code [start, end)}，避免 {@code BETWEEN} 在 end 恰为
     * 23:59:59 时漏掉当天最后一秒。</p>
     *
     * @param start 起始时刻（含），一般为 7 天前的 00:00
     * @param end   结束时刻（不含），一般为明天的 00:00
     */
    @Select("""
            SELECT DATE(create_time) AS date, COUNT(*) AS count
            FROM reservation
            WHERE create_time >= #{start} AND create_time < #{end}
            GROUP BY DATE(create_time)
            """)
    List<TrendPointVO> countTrendByCreateTime(@Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end);

    /**
     * 近 7 天「结单量」趋势（契约 B49，type=used）。
     *
     * <p><b>必须按 settle_time 分组，不能按 reserve_date</b>（契约明确要求）：
     * 结单任务在「时段结束后」才把 reserve_status 改成 1，若按预约日期分组，
     * 运营今天看到的「昨天」的数字会随着结单任务跑批而不断变大，曲线会「越长越高」，
     * 无法用于复盘。按真实结单时刻分组才是稳定口径。</p>
     *
     * <p>{@code reserve_status = 1} 同时是索引 {@code idx_status_settle(reserve_status,
     * settle_time)} 的前导列，配合区间条件可以走索引范围扫描。</p>
     */
    @Select("""
            SELECT DATE(settle_time) AS date, COUNT(*) AS count
            FROM reservation
            WHERE reserve_status = 1
              AND settle_time >= #{start} AND settle_time < #{end}
            GROUP BY DATE(settle_time)
            """)
    List<TrendPointVO> countTrendBySettleTime(@Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end);

    /**
     * 热门自习室 TOP5（契约 B53）。
     *
     * <p><b>口径是累计预约单量，不过滤 reserve_status</b>：热门榜要回答「哪间自习室
     * 最被需要」，约了又取消本身就说明需求存在。若只算有效预约，取消高峰之后
     * 榜单会突然塌掉，运营会误判成「这间没人去了」。</p>
     *
     * <p><b>JOIN 带 {@code is_deleted = 0}</b>：自习室软删后要退出榜单，否则一个
     * 已经下线的名字会长期占据第一名。这里不能靠 {@code @TableLogic} ——
     * 它只改写 BaseMapper 生成的 SQL，自定义 SQL 必须自己写条件。</p>
     *
     * <p>{@code ORDER BY COUNT(*) DESC, r.room_id ASC}：第二排序键让并列时顺序稳定，
     * 避免同一份数据每次刷新名次乱跳（图表的条形位置跟着跳会很廉价）。</p>
     *
     * <p>LIMIT 5 硬编码在 SQL 里而不是参数化：契约写死 TOP5，
     * 暴露成参数只会让前端有机会传 100 拖垮一次看板请求。</p>
     */
    @Select("""
            SELECT r.room_id AS roomId, rm.name AS roomName, COUNT(*) AS count
            FROM reservation r
            JOIN room rm ON rm.id = r.room_id AND rm.is_deleted = 0
            GROUP BY r.room_id, rm.name
            ORDER BY COUNT(*) DESC, r.room_id ASC
            LIMIT 5
            """)
    List<HotRoomVO> countHotRooms();

    /**
     * 用户预约时段偏好（契约 B54）。
     *
     * <p>以时段字典为左表 LEFT JOIN 预约，保证<b>三个时段恒定三行</b>：
     * 用 INNER JOIN 的话，某个时段当期没有预约就会整块从环形图消失，
     * 运营看到「只有两块」会以为系统丢数据。</p>
     *
     * <p>起止时刻用 DATE_FORMAT 直接转成 {@code HH:mm} 字符串，交给前端图例展示。
     * 不在 Java 里再格式化一遍 —— 少一次转换就少一处时区/格式走样的可能。</p>
     *
     * <p>与 B53 同口径：累计单量，含已取消 / 已释放。</p>
     */
    @Select("""
            SELECT t.code AS timeSlot,
                   t.name AS slotName,
                   DATE_FORMAT(t.start_time, '%H:%i') AS startTime,
                   DATE_FORMAT(t.end_time, '%H:%i') AS endTime,
                   COUNT(r.id) AS count
            FROM time_slot_dictionary t
            LEFT JOIN reservation r ON r.time_slot = t.code
            GROUP BY t.code, t.name, t.start_time, t.end_time
            ORDER BY t.code
            """)
    List<TimeSlotPreferenceVO> countTimeSlotPreference();
}
