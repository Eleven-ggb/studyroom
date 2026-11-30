package com.eleven.studyroom.service.support;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.TimeSlotDictionaryMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 预约时间规则 —— 2005 / 2006 的唯一判定入口。
 *
 * <p>C14（座位图）和 C15（提交预约）对日期/时段的判定必须完全一致，
 * 否则会出现「座位图能点、提交却报 2006」这类前后矛盾的体验。因此把三条规则收在这里：</p>
 *
 * <ol>
 *   <li><b>日期窗口</b>：含当天起连续 7 个自然日（D0~D6），越界 → 2005；</li>
 *   <li><b>时段合法且落在开放区间</b>：编码必须存在于 {@code time_slot_dictionary}，
 *       且 {@code slotStart >= room.openTime && slotEnd <= room.closeTime}（「完全落在」），
 *       不满足 → 2006；</li>
 *   <li><b>当日时段已开始</b>：今天的时段只要开始时刻已到 → 2006（前端置灰该时段）。</li>
 * </ol>
 *
 * <p><b>为什么所有「现在」都用东八区常量：</b>取消截止判定、当日时段判定都强依赖时区。
 * 数据源已固定 {@code serverTimezone=Asia/Shanghai}，若应用所在机器的默认时区不是东八区
 * （比如部署到 UTC 的容器），用 {@code LocalDate.now()} 会整体偏 8 小时，
 * 表现为「今天的晚间时段莫名其妙不可约」。这里显式指定，避免依赖运行环境。</p>
 *
 * <p><b>时段字典不硬编码</b>（BR-028）：起止时刻一律查库，字典改了规则自动跟随。</p>
 */
@Slf4j
@Component
public class ReserveTimeRules {

    /** 可预约窗口：含当天连续 7 个自然日（D0~D6） */
    public static final int BOOKING_WINDOW_DAYS = 7;

    /**
     * 签到宽限期（分钟）：用户自助签到窗口 = {@code [startTime, startTime + 30min]}。
     *
     * <p><b>系统常量，不是字典字段</b>（PRD 1.3）：不随自习室或时段变化。
     * 它<b>只约束 C32 自助签到</b>；B52 代核销的上界是 {@code endTime}，与本常量无关
     * （两者下界同为 {@code startTime}）。</p>
     *
     * <p>实现须用 {@code startTime.plus(30, MINUTE)} 计算，<b>不得写死 13:30</b>：
     * 上午 08:00 场应为 08:30，晚间 18:00 场应为 18:30。</p>
     */
    public static final int CHECK_IN_GRACE_MINUTES = 30;

    /** 业务时区：与数据源 serverTimezone 保持一致 */
    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private TimeSlotDictionaryMapper timeSlotDictionaryMapper;

    /** 业务意义上的「今天」 */
    public LocalDate today() {
        return LocalDate.now(ZONE);
    }

    /** 业务意义上的「此刻」 */
    public LocalDateTime now() {
        return LocalDateTime.now(ZONE);
    }

    /**
     * 校验预约日期是否在 D0~D6 窗口内。
     *
     * @throws BusinessException 200 + 2005（不在含当天连续 7 个自然日内）
     */
    public void assertDateInWindow(LocalDate reserveDate) {
        if (reserveDate == null) {
            // 正常路径已被 @NotNull 拦在 400，走到这里说明是内部调用漏传
            throw new BusinessException(BizCode.FAIL.getCode(), "预约日期不能为空",
                    org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        LocalDate first = today();
        LocalDate last = first.plusDays(BOOKING_WINDOW_DAYS - 1L);
        if (reserveDate.isBefore(first) || reserveDate.isAfter(last)) {
            log.debug("[预约日期越界] date={} 允许区间=[{}, {}]", reserveDate, first, last);
            throw BusinessException.of(BizCode.INVALID_RESERVE_DATE);
        }
    }

    /**
     * 取时段并校验「该时段可在这一天预约」。
     *
     * @param room        目标自习室（用于开放区间校验，不能为 null）
     * @param reserveDate 已通过 {@link #assertDateInWindow} 的日期
     * @param timeSlot    时段编码；null / 不存在 / 已开始 / 未完全落在开放区间 → 2006
     * @return 时段字典实体（调用方复用它取 slotName、startTime 做后续判定）
     * @throws BusinessException 200 + 2006
     */
    public TimeSlotDictionary requireBookableSlot(Room room, LocalDate reserveDate, Integer timeSlot) {
        TimeSlotDictionary slot = findByCode(timeSlot);
        if (slot == null) {
            log.debug("[时段非法] timeSlot={} 字典中不存在", timeSlot);
            throw BusinessException.of(BizCode.INVALID_TIME_SLOT);
        }
        if (room == null || room.getOpenTime() == null || room.getCloseTime() == null
                || slot.getStartTime().isBefore(room.getOpenTime())
                || slot.getEndTime().isAfter(room.getCloseTime())) {
            log.debug("[时段不在开放区间] roomId={} open={}~{} slot={} {}~{}",
                    room == null ? null : room.getId(),
                    room == null ? null : room.getOpenTime(),
                    room == null ? null : room.getCloseTime(),
                    slot.getStartTime(), slot.getEndTime());
            throw BusinessException.of(BizCode.INVALID_TIME_SLOT);
        }
        // 仅当天需要判「已开始」；未来日期任何时段都还没到
        if (reserveDate.equals(today()) && !now().toLocalTime().isBefore(slot.getStartTime())) {
            log.debug("[时段已开始] date={} slot={} start={} now={}",
                    reserveDate, slot.getCode(), slot.getStartTime(), now().toLocalTime());
            throw BusinessException.of(BizCode.INVALID_TIME_SLOT);
        }
        return slot;
    }

    /** 按 code 查字典；null / 不存在返回 null（由调用方决定错误码） */
    public TimeSlotDictionary findByCode(Integer code) {
        if (code == null) {
            return null;
        }
        return timeSlotDictionaryMapper.selectOne(
                new LambdaQueryWrapper<TimeSlotDictionary>().eq(TimeSlotDictionary::getCode, code));
    }

    /**
     * 取消截止判定：当前时间是否仍早于「预约日 + 时段开始时刻」。
     *
     * <p>契约 C17 只要求「当前时间 &lt; reserveDate + startTime」可取消，
     * 不要求人在时段结束前取消，因此这里只比开始时刻。</p>
     */
    public boolean isBeforeSlotStart(LocalDate reserveDate, TimeSlotDictionary slot) {
        if (reserveDate == null || slot == null || slot.getStartTime() == null) {
            return false;
        }
        LocalDateTime startAt = reserveDate.atTime(slot.getStartTime());
        return now().isBefore(startAt);
    }

    // ==================== 签到时间窗（C32 / B52 共用下界） ====================

    /**
     * 时段开始时刻 = {@code reserveDate + startTime}。
     *
     * <p><b>C32 与 B52 的签到下界都是它</b>：早于该时刻，用户不可能到馆，
     * 管理员也不得代签（提前代签会把座位锁到 endTime，构成占座漏洞）。</p>
     *
     * @return 字典缺行或日期为空时返回 null（调用方按数据异常处理）
     */
    public LocalDateTime slotStartAt(LocalDate reserveDate, TimeSlotDictionary slot) {
        if (reserveDate == null || slot == null || slot.getStartTime() == null) {
            return null;
        }
        return reserveDate.atTime(slot.getStartTime());
    }

    /**
     * 时段结束时刻 = {@code reserveDate + endTime}。
     *
     * <p>三种用途：B52 代核销上界、定时释放（0→3）、定时结单（4→1）。</p>
     */
    public LocalDateTime slotEndAt(LocalDate reserveDate, TimeSlotDictionary slot) {
        if (reserveDate == null || slot == null || slot.getEndTime() == null) {
            return null;
        }
        return reserveDate.atTime(slot.getEndTime());
    }

    /**
     * 用户自助签到截止时刻 = {@code startTime + 30 分钟}（C32 的 2009 边界）。
     *
     * <p>与 {@link #slotEndAt} 的区别是本文档最容易被实现搞错的地方：
     * C32 的上界是 <b>startTime + 30min</b>（如 13:30），B52 的上界才是 <b>endTime</b>（如 17:00）。
     * 同一个 2009，两种触发条件，见接口文档 2.4。</p>
     */
    public LocalDateTime checkInDeadlineAt(LocalDate reserveDate, TimeSlotDictionary slot) {
        LocalDateTime startAt = slotStartAt(reserveDate, slot);
        return startAt == null ? null : startAt.plusMinutes(CHECK_IN_GRACE_MINUTES);
    }

    /**
     * 取时段字典，找不到即视为数据异常。
     *
     * <p>reservation 里的 time_slot 一定是建档时从字典校验过的，查不到说明字典被删过或
     * 数据被脏改。此时不能静默放过（否则签到永远算不出时间窗），按 400 参数错误抛出，
     * 让运维在日志里一眼看到。</p>
     */
    public TimeSlotDictionary requireSlot(Integer code) {
        TimeSlotDictionary slot = findByCode(code);
        if (slot == null || slot.getStartTime() == null || slot.getEndTime() == null) {
            log.error("[时段字典缺失] timeSlot={}，签到/结单无法计算时间窗", code);
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "预约时段数据异常，请联系管理员", org.springframework.http.HttpStatus.BAD_REQUEST);
        }
        return slot;
    }

    /** 便于日志与前端兜底：时段名，字典缺失时返回空串 */
    public String slotNameOf(TimeSlotDictionary slot) {
        return slot == null || slot.getName() == null ? "" : slot.getName();
    }
}
