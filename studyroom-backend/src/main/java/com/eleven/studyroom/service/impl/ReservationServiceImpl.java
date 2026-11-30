package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.dto.ReservationCreateDTO;
import com.eleven.studyroom.dto.ReservationQuery;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.Seat;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.mapper.SeatMapper;
import com.eleven.studyroom.service.ReservationService;
import com.eleven.studyroom.service.support.ReservationVoAssembler;
import com.eleven.studyroom.service.support.ReserveTimeRules;
import com.eleven.studyroom.vo.ReservationVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * 预约服务实现 —— 本系统并发压力最集中的地方。
 *
 * <p><b>防超卖的核心思路（契约 2.8）：</b>不加分布式锁、不做「先查后写」，
 * 直接 INSERT，让数据库的两个 STORED 生成列唯一索引裁决：</p>
 * <ul>
 *   <li>{@code uk_active(active_key = seatId_date_slot)}：同一座位同一时段只能有一条有效预约；</li>
 *   <li>{@code uk_user_active(user_active_key = userId_date_slot)}：同一用户同一天同一时段只能有一条；</li>
 *   <li>两者只对 {@code reserve_status IN (0,4)}（待使用/已签到）求值，取消/结单/释放后自动变 NULL。</li>
 * </ul>
 * <p>冲突时 MySQL 抛 1062，Spring 转成 {@link DuplicateKeyException}，按索引名映射成 2004 / 2001。
 * 「先 select 再 insert」的写法在并发下必然漏判（两个请求同时查到「没人约」），所以这里坚决不写。</p>
 *
 * <p><b>取消</b>用 CAS：{@code UPDATE ... WHERE id=? AND user_id=? AND reserve_status=0}，
 * 受影响行数 0 即失败。绝不 {@code selectById} 后 {@code updateById} —— 那会把并发状态覆盖掉。</p>
 */
@Slf4j
@Service
public class ReservationServiceImpl implements ReservationService {

    /** 自习室开放态 */
    private static final int ROOM_STATUS_OPEN = 1;

    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private SeatMapper seatMapper;
    @Autowired
    private ReservationVoAssembler reservationVoAssembler;
    @Autowired
    private ReserveTimeRules reserveTimeRules;

    // ==================== C15 提交预约 ====================

    @Override
    public ReservationVO create(Long userId, ReservationCreateDTO dto) {
        // 1) 自习室可约性：不存在 / 已软删 / 已关闭 → 2003
        Room room = roomMapper.selectById(dto.getRoomId());
        if (room == null || !Integer.valueOf(ROOM_STATUS_OPEN).equals(room.getRoomStatus())) {
            log.debug("[提交预约] 自习室不存在/已软删/已关闭 roomId={}", dto.getRoomId());
            throw BusinessException.of(BizCode.ROOM_NOT_AVAILABLE);
        }

        // 2) 座位归属：seatId 必须属于 roomId，否则 400（契约 C15 明确要求后端校验）
        //    seat 带 @TableLogic，selectById 自动过滤软删座位 → 已删座位等同「不存在」
        Seat seat = seatMapper.selectById(dto.getSeatId());
        if (seat == null || !Objects.equals(seat.getRoomId(), room.getId())) {
            log.debug("[提交预约] 座位与自习室不匹配 seatId={} roomId={}", dto.getSeatId(), room.getId());
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "座位不存在或不属于该自习室", HttpStatus.BAD_REQUEST);
        }

        // 3) 日期 D0~D6 → 2005；4) 时段合法/未开始/落在开放区间 → 2006
        reserveTimeRules.assertDateInWindow(dto.getReserveDate());
        TimeSlotDictionary slot = reserveTimeRules.requireBookableSlot(room, dto.getReserveDate(), dto.getTimeSlot());

        // 5) 直接 INSERT，由 DB 唯一索引裁决并发
        Reservation entity = new Reservation();
        entity.setUserId(userId);
        entity.setRoomId(room.getId());
        entity.setSeatId(seat.getId());
        entity.setReserveDate(dto.getReserveDate());
        // 用字典里查到的 code（而非请求里的值），保证与 slot 校验结果一致
        entity.setTimeSlot(slot.getCode());
        entity.setReserveStatus(ReservationStatus.PENDING.getCode());
        // 显式给 createTime：DB 默认值也能填，但显式赋值后可以直接返回给前端，省一次回查
        entity.setCreateTime(reserveTimeRules.now());
        // 生成列 activeKey / userActiveKey 的 insertStrategy=NEVER，不会出现在 INSERT 语句里

        try {
            reservationMapper.insert(entity);
        } catch (DuplicateKeyException ex) {
            BizCode conflict = resolveConflict(ex, userId, dto.getReserveDate(), slot.getCode());
            if (conflict != null) {
                throw BusinessException.of(conflict);
            }
            // 未识别的唯一键冲突：不猜测、不吞掉，交回全局处理器按 500 记录（含 SQL 摘要）
            throw ex;
        }

        log.info("[提交预约] 成功 id={} userId={} roomId={} seatId={} date={} slot={}",
                entity.getId(), userId, room.getId(), seat.getId(), entity.getReserveDate(), entity.getTimeSlot());
        return buildVO(entity, room.getName(), seat.getSeatNo(), slot);
    }

    /**
     * 把 1062 唯一键冲突映射为业务码。
     *
     * <p><b>索引名判定：</b>MySQL 8 的报文形如
     * {@code Duplicate entry '101_2026-11-22_1' for key 'reservation.uk_active'}，
     * 直接匹配索引名比解析 entry 值更可靠（entry 值两键长得一样）。</p>
     *
     * <p><b>为什么 uk_active 命中后还要补一次查询：</b>MySQL 按索引创建顺序报告冲突，
     * {@code uk_active} 在 DDL 里先于 {@code uk_user_active} 建立，所以「同一用户重复约同一座位」
     * 这种两键同时冲突的场景只会报 uk_active。契约 2.8 要求「两索引同时冲突统一返回 2004」，
     * 因此这里补一次归属确认。注意这是<b>失败之后的判定</b>，不是写入前的竞态检查，
     * 不影响防超卖的正确性。</p>
     *
     * @return 已识别的业务码；null 表示无法识别（调用方应原样抛出，按 500 处理）
     */
    private BizCode resolveConflict(DuplicateKeyException ex, Long userId, LocalDate reserveDate, Integer timeSlot) {
        String detail = causeMessage(ex);
        String lower = detail.toLowerCase(Locale.ROOT);
        boolean userKeyHit = lower.contains("uk_user_active");
        boolean seatKeyHit = lower.contains("uk_active");

        log.warn("[提交预约] 唯一键冲突 userId={} date={} slot={} 命中={} detail={}",
                userId, reserveDate, timeSlot,
                userKeyHit ? "uk_user_active" : (seatKeyHit ? "uk_active" : "unknown"), detail);

        if (userKeyHit) {
            return BizCode.ALREADY_RESERVED_SLOT;
        }
        if (seatKeyHit) {
            // 补一次归属确认：已签到(4) 也占用 userActiveKey，必须与生成列口径（IN (0,4)）一致，
            // 否则「用户已签到后又来约同一时段」会被误判成 2001「座位已被预约」而不是 2004
            boolean sameUserSameSlot = reservationMapper.exists(new LambdaQueryWrapper<Reservation>()
                    .eq(Reservation::getUserId, userId)
                    .eq(Reservation::getReserveDate, reserveDate)
                    .eq(Reservation::getTimeSlot, timeSlot)
                    .in(Reservation::getReserveStatus,
                            ReservationStatus.PENDING.getCode(), ReservationStatus.CHECKED_IN.getCode()));
            return sameUserSameSlot ? BizCode.ALREADY_RESERVED_SLOT : BizCode.SEAT_OCCUPIED;
        }
        return null;
    }

    /** 取最内层 SQLException 的 message（含索引名），避免拿到 Spring 包装后的泛化文案 */
    private static String causeMessage(DuplicateKeyException ex) {
        Throwable cause = ex.getMostSpecificCause();
        String message = cause == null ? null : cause.getMessage();
        return message == null ? String.valueOf(ex.getMessage()) : message;
    }

    // ==================== C16 我的预约 ====================

    @Override
    public PageResult<ReservationVO> myPage(Long userId, ReservationQuery query) {
        Page<ReservationVO> page = new Page<>(query.getPage(), query.getPageSize());
        // 多表 JOIN + 分页：落 Mapper XML（Service 不拼 SQL）
        IPage<ReservationVO> result = reservationMapper.selectMyPage(
                page, userId, query.getReserveStatus(), query.isAsc());

        // 派生文案统一在内存补齐（装配器内一次查回字典，避免每行查库）
        List<ReservationVO> rows = result.getRecords();
        reservationVoAssembler.decorate(rows);

        log.debug("[我的预约] userId={} status={} page={} size={} total={}",
                userId, query.getReserveStatus(), query.getPage(), query.getPageSize(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== C17 取消预约 ====================

    @Override
    public void cancel(Long userId, Long reservationId) {
        // 1) 归属校验：按 (id, userId) 查。不存在与属于他人返回同一个 2007，避免枚举他人预约
        Reservation reservation = reservationMapper.selectOne(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getId, reservationId)
                .eq(Reservation::getUserId, userId));
        if (reservation == null) {
            log.debug("[取消预约] 不存在或无权 userId={} id={}", userId, reservationId);
            throw BusinessException.of(BizCode.RESERVATION_NOT_FOUND);
        }

        // 2) 只有「待使用」可取消
        if (!ReservationStatus.isPending(reservation.getReserveStatus())) {
            log.debug("[取消预约] 状态不可取消 id={} status={}", reservationId, reservation.getReserveStatus());
            throw BusinessException.of(BizCode.RESERVATION_NOT_CANCELABLE);
        }

        // 3) 已过取消时点（当前时间 ≥ 预约日 + 时段开始时刻）不可取消
        TimeSlotDictionary slot = reserveTimeRules.findByCode(reservation.getTimeSlot());
        if (!reserveTimeRules.isBeforeSlotStart(reservation.getReserveDate(), slot)) {
            log.debug("[取消预约] 已过取消时点 id={} date={} slot={}", reservationId,
                    reservation.getReserveDate(), reservation.getTimeSlot());
            throw BusinessException.of(BizCode.RESERVATION_NOT_CANCELABLE);
        }

        // 4) CAS：把状态从 0 改为 2，生成列随之变 NULL，座位立刻可再约
        int rows = reservationMapper.cancelByIdAndUser(reservationId, userId);
        if (rows == 0) {
            // 并发场景：同一预约被两个请求同时取消，或刚被定时任务结单
            log.info("[取消预约] CAS 未命中 id={} userId={}（已被并发取消或结单）", reservationId, userId);
            throw BusinessException.of(BizCode.RESERVATION_NOT_CANCELABLE);
        }
        log.info("[取消预约] 成功 id={} userId={} seatId={} date={} slot={}",
                reservationId, userId, reservation.getSeatId(),
                reservation.getReserveDate(), reservation.getTimeSlot());
    }

    // ==================== C32 到馆签到 ====================

    /**
     * 到馆签到。
     *
     * <p><b>不加 @Transactional：</b>全程只有一条 CAS UPDATE，天然原子。
     * 若包了事务，幂等分支的「回查 + 返回 VO」会把事务拉长，而这里没有任何多语句一致性需求。</p>
     *
     * <p><b>时间窗与「释放时点」是两件事：</b>窗口 {@code [startTime, startTime+30min]} 只关签到入口；
     * 13:30 之后记录仍是待使用(0)，要到 endTime 才被定时任务置为已释放(3)。
     * 正因如此，13:31 调用会命中第 5 条 → 2009「已过签到时间」，
     * 而不是被状态码拦成 2010「状态不可签到」。</p>
     */
    @Override
    public ReservationVO checkIn(Long userId, Long reservationId) {
        LocalDateTime now = reserveTimeRules.now();

        // 1) 归属校验：不存在与属于他人返回同一个 2007（防枚举）。带 userId 的 VO 查询顺带拿到派生字段
        ReservationVO vo = reservationMapper.selectVoByIdAndUser(reservationId, userId);
        if (vo == null) {
            log.debug("[签到] 不存在或无权 userId={} id={}", userId, reservationId);
            throw BusinessException.of(BizCode.RESERVATION_NOT_FOUND);
        }
        // 2) 幂等：已是已签到 → 成功返回，不覆盖 checkinTime（双击/重试不应报错）
        if (ReservationStatus.isCheckedIn(vo.getReserveStatus())) {
            log.debug("[签到] 幂等命中 id={} userId={} checkinTime={}",
                    reservationId, userId, vo.getCheckinTime());
            reservationVoAssembler.decorate(List.of(vo));
            return vo;
        }
        // 3) 终态（1 已完成 / 2 已取消 / 3 已释放）→ 2010。必须早于时间判定
        if (ReservationStatus.isTerminal(vo.getReserveStatus())) {
            log.debug("[签到] 状态不可签到 id={} status={}", reservationId, vo.getReserveStatus());
            throw BusinessException.of(BizCode.CANNOT_CHECK_IN);
        }

        // 4/5) 时间窗：[startTime, startTime + 30min]，两端闭区间
        TimeSlotDictionary slot = reserveTimeRules.requireSlot(vo.getTimeSlot());
        LocalDateTime startAt = reserveTimeRules.slotStartAt(vo.getReserveDate(), slot);
        LocalDateTime deadline = reserveTimeRules.checkInDeadlineAt(vo.getReserveDate(), slot);
        if (now.isBefore(startAt)) {
            log.debug("[签到] 未到签到时间 id={} startAt={} now={}", reservationId, startAt, now);
            throw BusinessException.of(BizCode.NOT_REACHED_CHECK_IN);
        }
        if (now.isAfter(deadline)) {
            log.debug("[签到] 已过签到时间 id={} deadline={} now={}", reservationId, deadline, now);
            throw BusinessException.of(BizCode.PASSED_CHECK_IN);
        }

        // 6) CAS 0 → 4：带 userId 与 reserve_status=0，并发下只有一条能成功
        int rows = reservationMapper.checkInByIdAndUser(reservationId, userId, now);
        if (rows == 0) {
            // 被并发签到 / 刚被取消 / 刚被定时任务释放。重查一次区分「幂等成功」与「状态不符」
            Reservation latest = reservationMapper.selectById(reservationId);
            if (latest != null && ReservationStatus.isCheckedIn(latest.getReserveStatus())) {
                log.debug("[签到] CAS 未命中但已是已签到，按幂等成功处理 id={}", reservationId);
                ReservationVO current = reservationMapper.selectVoByIdAndUser(reservationId, userId);
                if (current != null) {
                    reservationVoAssembler.decorate(List.of(current));
                    return current;
                }
            }
            log.info("[签到] CAS 未命中 id={} userId={}（已被并发签到/取消/释放）", reservationId, userId);
            throw BusinessException.of(BizCode.CANNOT_CHECK_IN);
        }

        log.info("[签到] 成功 id={} userId={} seatId={} date={} slot={} checkinTime={}",
                reservationId, userId, vo.getSeatId(), vo.getReserveDate(), vo.getTimeSlot(), now);
        // 回查取最新的 checkinTime 与派生字段，直接给前端就地更新
        ReservationVO updated = reservationMapper.selectVoByIdAndUser(reservationId, userId);
        if (updated != null) {
            reservationVoAssembler.decorate(List.of(updated));
            return updated;
        }
        // 极端兜底（回查瞬间被删）：用签到前的 VO 打上本地状态，保证响应结构不破
        vo.setReserveStatus(ReservationStatus.CHECKED_IN.getCode());
        vo.setReserveStatusName(ReservationStatus.CHECKED_IN.getName());
        vo.setCheckinTime(now);
        return vo;
    }

    // ==================== 私有工具 ====================

    /** 创建成功后直接组装 VO，避免再查一次库 */
    private ReservationVO buildVO(Reservation entity, String roomName, String seatNo, TimeSlotDictionary slot) {
        ReservationVO vo = new ReservationVO();
        BeanUtils.copyProperties(entity, vo);
        vo.setRoomName(roomName);
        vo.setSeatNo(seatNo);
        vo.setSlotName(reserveTimeRules.slotNameOf(slot));
        vo.setReserveStatusName(ReservationStatus.nameOf(entity.getReserveStatus()));
        vo.setTimeSlotText(ReservationVoAssembler.timeSlotText(entity.getReserveDate(), vo.getSlotName()));
        return vo;
    }

}
