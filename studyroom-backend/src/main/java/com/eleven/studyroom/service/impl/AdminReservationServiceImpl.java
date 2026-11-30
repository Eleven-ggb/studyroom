package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.dto.AdminReservationQuery;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminReservationService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.service.support.ReservationVoAssembler;
import com.eleven.studyroom.service.support.ReserveTimeRules;
import com.eleven.studyroom.vo.ReservationVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * B 端预约管理实现（B26 列表 / B27 强制取消 / B52 代核销）。
 */
@Slf4j
@Service
public class AdminReservationServiceImpl implements AdminReservationService {

    private static final String TARGET_TYPE = "reservation";

    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private ReservationVoAssembler reservationVoAssembler;
    @Autowired
    private AuditLogService auditLogService;
    @Autowired
    private ReserveTimeRules reserveTimeRules;

    // ==================== B26 列表 ====================

    @Override
    public PageResult<ReservationVO> page(AdminReservationQuery query) {
        Page<ReservationVO> page = new Page<>(query.getPage(), query.getPageSize());
        // 多表 JOIN + 多条件 + 动态排序：落 Mapper XML，Service 不拼 SQL
        IPage<ReservationVO> result = reservationMapper.selectAdminPage(page,
                query.getUserId(), query.getUsername(), query.getRoomName(),
                query.getTimeSlot(), query.getReserveDate(), query.getReserveStatus(),
                query.getOrderBy());

        List<ReservationVO> rows = result.getRecords();
        // 与 C16 共用装配器：同一条预约在两端显示的状态名/时段文案必须一模一样
        reservationVoAssembler.decorate(rows);

        log.debug("[B端预约列表] userId={} username={} roomName={} slot={} date={} status={} total={}",
                query.getUserId(), query.getUsername(), query.getRoomName(), query.getTimeSlot(),
                query.getReserveDate(), query.getReserveStatus(), result.getTotal());
        return PageResult.of(result.getTotal(), rows);
    }

    // ==================== B27 强制取消 ====================

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceCancel(LoginUser operator, Long id, String ip) {
        Reservation reservation = reservationMapper.selectById(id);
        // 不存在与状态不对同码 2002：管理员场景下没必要区分（也无枚举风险，id 是自增的）
        // 只允许取消待使用(0)：已签到(4) 不可强退（用户已在场，强退会造成座位空置却实际被占）
        if (reservation == null || !ReservationStatus.isPending(reservation.getReserveStatus())) {
            log.info("[强制取消] 拒绝：预约不存在或非待使用 id={}", id);
            throw BusinessException.of(BizCode.RESERVATION_NOT_CANCELABLE);
        }

        // CAS：WHERE id=? AND reserve_status=0（不含 user_id）。
        // 生成列 active_key/user_active_key 由 DB 自动变 NULL，时段当场释放。
        // 绝不 SET settle_time —— 取消不是结单。
        int rows = reservationMapper.forceCancelById(id);
        if (rows == 0) {
            // 并发：刚被用户自己取消、或被定时任务结单
            log.info("[强制取消] CAS 未命中 id={}（已被并发取消或结单）", id);
            throw BusinessException.of(BizCode.RESERVATION_NOT_CANCELABLE);
        }

        auditLogService.record(operator, AuditAction.FORCE_CANCEL_RESERVATION.getCode(),
                TARGET_TYPE, id, buildTargetName(reservation), ip);
        log.info("[强制取消] 成功 id={} userId={} seatId={} date={} slot={} operator={}",
                id, reservation.getUserId(), reservation.getSeatId(),
                reservation.getReserveDate(), reservation.getTimeSlot(), operator.getId());
    }

    /**
     * 审计展示名：让运维在审计列表里一眼看出被取消的是「谁、哪天的哪个时段」。
     *
     * <p>不额外查 room/seat 名称：那是两条额外的 SELECT，而预约 id + 用户 id + 日期 + 时段
     * 已足够定位；真要追溯详情，前端点 target.id 就能跳到预约详情。</p>
     */
    private static String buildTargetName(Reservation r) {
        return "用户" + r.getUserId() + " " + r.getReserveDate() + " 时段" + r.getTimeSlot();
    }

    // ==================== B52 管理员代核销 ====================

    /**
     * 代核销失败文案：与取消区分开。
     *
     * <p>2002 是「状态位冲突码」的复用（PRD V2.9 确认）：码相同，msg 按接口不同。
     * 管理员看到「该预约不可取消」会以为点错了入口，所以这里必须覆写。</p>
     */
    private static final String MSG_NOT_CHECKINABLE = "该预约状态不可代核销";

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void forceCheckIn(LoginUser operator, Long id, String ip) {
        LocalDateTime now = reserveTimeRules.now();

        // 1) 不存在 → 2002（管理端按 id 直接操作，无防枚举需求，不用 2007）
        Reservation reservation = reservationMapper.selectById(id);
        if (reservation == null) {
            log.info("[代核销] 拒绝：预约不存在 id={}", id);
            throw notCheckInable();
        }
        // 2) 幂等：已是已签到 → 成功返回，不覆盖 checkinTime（管理员重复点击不应报错）
        if (ReservationStatus.isCheckedIn(reservation.getReserveStatus())) {
            log.debug("[代核销] 幂等命中 id={} checkinTime={}", id, reservation.getCheckInTime());
            return;
        }
        // 3) 终态 1/2/3 → 2002。必须早于时间判定（否则已取消的预约在 12:00 会误报 2008）
        if (ReservationStatus.isTerminal(reservation.getReserveStatus())) {
            log.info("[代核销] 拒绝：状态不可代核销 id={} status={}", id, reservation.getReserveStatus());
            throw notCheckInable();
        }

        // 4/5) 时间窗 [startTime, endTime] 闭区间。下界必须校验：
        //     「代为核实到场」在人未到时段时不可能成立；提前代签会把座位锁到 endTime，构成占座漏洞
        TimeSlotDictionary slot = reserveTimeRules.requireSlot(reservation.getTimeSlot());
        LocalDateTime startAt = reserveTimeRules.slotStartAt(reservation.getReserveDate(), slot);
        LocalDateTime endAt = reserveTimeRules.slotEndAt(reservation.getReserveDate(), slot);
        if (now.isBefore(startAt)) {
            log.info("[代核销] 拒绝：未到时段开始 id={} startAt={} now={}", id, startAt, now);
            throw BusinessException.of(BizCode.NOT_REACHED_CHECK_IN);
        }
        if (now.isAfter(endAt)) {
            log.info("[代核销] 拒绝：已过时段结束 id={} endAt={} now={}", id, endAt, now);
            throw BusinessException.of(BizCode.PASSED_CHECK_IN);
        }

        // 6) CAS 0 → 4（不加 userId：B 端已鉴权），生成列 0/4 均非空，座位继续占用到 endTime
        int rows = reservationMapper.forceCheckInById(id, now);
        if (rows == 0) {
            // 并发：刚被用户自助签到（幂等成功）、被取消、或被定时任务释放
            Reservation latest = reservationMapper.selectById(id);
            if (latest != null && ReservationStatus.isCheckedIn(latest.getReserveStatus())) {
                log.debug("[代核销] CAS 未命中但已是已签到，按幂等成功处理 id={}", id);
                return;
            }
            log.info("[代核销] CAS 未命中 id={}（已被并发签到/取消/释放）", id);
            throw notCheckInable();
        }

        // 同事务写审计：forceCheckIn 与 forceCancelReservation 同属管理端强制动作，须可追溯操作人
        auditLogService.record(operator, AuditAction.FORCE_CHECK_IN.getCode(),
                TARGET_TYPE, id, buildTargetName(reservation), ip);
        log.info("[代核销] 成功 id={} userId={} seatId={} date={} slot={} operator={}",
                id, reservation.getUserId(), reservation.getSeatId(),
                reservation.getReserveDate(), reservation.getTimeSlot(), operator.getId());
    }

    /** 2002 + 代核销专用文案（与取消的 msg 区分） */
    private static BusinessException notCheckInable() {
        return new BusinessException(BizCode.RESERVATION_NOT_CANCELABLE.getCode(),
                MSG_NOT_CHECKINABLE, HttpStatus.OK);
    }
}
