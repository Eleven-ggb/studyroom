package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.enums.AuditAction;
import com.eleven.studyroom.dto.AdminReservationQuery;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.service.AdminReservationService;
import com.eleven.studyroom.service.AuditLogService;
import com.eleven.studyroom.service.support.ReservationVoAssembler;
import com.eleven.studyroom.vo.ReservationVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * B 端预约管理实现（B26 / B27）。
 */
@Slf4j
@Service
public class AdminReservationServiceImpl implements AdminReservationService {

    /** 待使用 */
    private static final int RESERVE_STATUS_PENDING = 0;
    private static final String TARGET_TYPE = "reservation";

    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private ReservationVoAssembler reservationVoAssembler;
    @Autowired
    private AuditLogService auditLogService;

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
        if (reservation == null || !Integer.valueOf(RESERVE_STATUS_PENDING).equals(reservation.getReserveStatus())) {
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
}
