package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.entity.Reservation;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.mapper.NewsMapper;
import com.eleven.studyroom.mapper.PostMapper;
import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.mapper.RoomMapper;
import com.eleven.studyroom.service.DashboardService;
import com.eleven.studyroom.service.support.ReserveTimeRules;
import com.eleven.studyroom.vo.CategoryDistVO;
import com.eleven.studyroom.vo.DashboardStatsVO;
import com.eleven.studyroom.vo.HotRoomVO;
import com.eleven.studyroom.vo.TimeSlotPreferenceVO;
import com.eleven.studyroom.vo.TrendPointVO;
import com.eleven.studyroom.vo.TrendVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 数据看板实现（契约 B48 ~ B51）。
 *
 * <p><b>三个口径陷阱，都在代码里显式处理：</b></p>
 * <ol>
 *   <li><b>取消率的分母是五类状态之和</b>（0 待使用 + 1 已完成 + 2 已取消 + 3 已释放 + 4 已签到），
 *       即全部预约。五类互斥且并集为全量，所以分母 = 总条数；
 *       分母为 0 时必须返回 0 而不是 NaN/异常。</li>
 *   <li><b>{@code type=used} 按 settleTime 分组</b>，不按 reserveDate。按预约日期分组会让
 *       「昨天的结单量」随着定时任务跑批不断变大，曲线永远对不上历史。</li>
 *   <li><b>分类分布用 LEFT JOIN 保留 0 值分类</b>，否则新建但还没挂资源的分类
 *       会在看板上凭空消失，运营以为分类没建成功。</li>
 * </ol>
 *
 * <p><b>没有数据的日期补 0 点</b>：Mapper 只返回有数据的那几天，前端折线图拿到 3 个点
 * 会把 7 天压成 3 天。补零在 Java 里做（7 次循环），比在 SQL 里生成日期序列
 * （需要递归 CTE 或临时表）简单得多，且不受 MySQL 版本限制。</p>
 */
@Slf4j
@Service
public class DashboardServiceImpl implements DashboardService {

    /** 趋势窗口天数（契约 B49：近 7 天，含今天） */
    private static final int TREND_DAYS = 7;
    private static final String TYPE_CREATE = "create";
    private static final String TYPE_USED = "used";
    /** 取消率小数位（契约 B48：4 位） */
    private static final int RATE_SCALE = 4;

    @Autowired
    private RoomMapper roomMapper;
    @Autowired
    private NewsMapper newsMapper;
    @Autowired
    private PostMapper postMapper;
    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private ReserveTimeRules reserveTimeRules;

    // ==================== B48 统计卡片 ====================

    @Override
    public DashboardStatsVO stats() {
        // 单表计数一律用 Wrapper：room 带 @TableLogic 会自动追加 is_deleted=0，
        // news/post 是物理删除，COUNT(*) 即「现存条数」
        long roomCount = roomMapper.selectCount(null);
        long newsCount = newsMapper.selectCount(null);
        long postCount = postMapper.selectCount(null);

        long pending = countByStatus(ReservationStatus.PENDING);
        long completed = countByStatus(ReservationStatus.COMPLETED);
        long cancelled = countByStatus(ReservationStatus.CANCELED);
        long released = countByStatus(ReservationStatus.RELEASED);
        long checkedIn = countByStatus(ReservationStatus.CHECKED_IN);

        // 有效预约 = 待使用 + 已完成 + 已签到（不含已取消/已释放）。
        // 必须显式加上 checkedIn：五类状态互斥且并集为全部预约，漏掉它会让
        // 「取消率」的分母凭空少一块，数值被系统性放大
        long effective = pending + completed + checkedIn;

        DashboardStatsVO vo = new DashboardStatsVO();
        vo.setRoomCount(roomCount);
        vo.setNewsCount(newsCount);
        vo.setPostCount(postCount);
        vo.setEffectiveCount(effective);
        vo.setPendingCount(pending);
        vo.setCheckedInCount(checkedIn);
        vo.setCompletedCount(completed);
        vo.setCancelCount(cancelled);
        vo.setReleasedCount(released);
        vo.setCancelRate(cancelRate(cancelled, effective + cancelled + released));

        log.debug("[看板统计] rooms={} news={} posts={} effective={} pending={} checkedIn={} completed={} cancel={} released={} rate={}",
                roomCount, newsCount, postCount, effective, pending, checkedIn,
                completed, cancelled, released, vo.getCancelRate());
        return vo;
    }

    /**
     * 取消率 = 已取消 / (有效 + 已取消 + 已释放)，其中有效 = 待使用 + 已完成 + 已签到。
     *
     * <p><b>分母必须包含 cancelled 本身</b>：漏掉它会让「取消 5 单、有效 1 单」算出 5.0
     * 这种大于 1 的荒谬值（正确值是 5/6=0.8333）。分母恒 ≥ 分子，结果天然落在 0~1。</p>
     *
     * <p>分母为 0（一个预约都没有的新库）时返回 {@code 0}，而不是抛
     * {@code ArithmeticException} 或返回 NaN —— 看板首屏必须是可渲染的数字。</p>
     *
     * <p>用 BigDecimal 而非 double：{@code 12/252} 用 double 会得到
     * 0.047619047619047616，setScale 后的字符串虽然一样，但中间值的二进制误差在
     * 大数相加时可能进位错误；BigDecimal 是十进制精确计算，避免这类争议。</p>
     */
    private static BigDecimal cancelRate(long cancelled, long denominator) {
        if (denominator <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(cancelled)
                .divide(BigDecimal.valueOf(denominator), RATE_SCALE, RoundingMode.HALF_UP);
    }

    private long countByStatus(ReservationStatus status) {
        return reservationMapper.selectCount(new LambdaQueryWrapper<Reservation>()
                .eq(Reservation::getReserveStatus, status.getCode()));
    }

    // ==================== B49 近 7 天趋势 ====================

    @Override
    public TrendVO trends(String type) {
        String normalized = type == null ? "" : type.trim().toLowerCase();
        if (!TYPE_CREATE.equals(normalized) && !TYPE_USED.equals(normalized)) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "type 只能为 create 或 used", HttpStatus.BAD_REQUEST);
        }

        // 用 ReserveTimeRules 的上海时区，和预约/结单判定保持同一套时钟，
        // 否则服务器时区一变，趋势图的「今天」就会和业务口径错开一天
        LocalDate today = reserveTimeRules.today();
        LocalDate firstDay = today.minusDays(TREND_DAYS - 1L);
        LocalDateTime start = firstDay.atStartOfDay();
        LocalDateTime end = today.plusDays(1).atStartOfDay();

        List<TrendPointVO> rows = TYPE_CREATE.equals(normalized)
                ? reservationMapper.countTrendByCreateTime(start, end)
                : reservationMapper.countTrendBySettleTime(start, end);

        Map<LocalDate, Integer> byDate = rows.stream()
                .filter(p -> p.getDate() != null)
                .collect(Collectors.toMap(TrendPointVO::getDate,
                        p -> p.getCount() == null ? 0 : p.getCount(), Integer::sum));

        // 固定 7 个点、日期升序、缺的补 0
        List<TrendPointVO> points = new ArrayList<>(TREND_DAYS);
        for (int i = 0; i < TREND_DAYS; i++) {
            LocalDate day = firstDay.plusDays(i);
            points.add(new TrendPointVO(day, byDate.getOrDefault(day, 0)));
        }

        log.debug("[看板趋势] type={} 区间=[{}, {}) 有点位={}", normalized, start, end, points.size());
        return new TrendVO(points);
    }

    // ==================== B50 / B51 分类分布 ====================

    @Override
    public List<CategoryDistVO> roomCategoryDist() {
        return roomMapper.countCategoryDist();
    }

    @Override
    public List<CategoryDistVO> postCategoryDist() {
        return postMapper.countCategoryDist();
    }

    // ==================== B53 热门自习室 / B54 时段偏好 ====================

    @Override
    public List<HotRoomVO> hotRooms() {
        List<HotRoomVO> rows = reservationMapper.countHotRooms();
        log.debug("[看板热门自习室] 返回 {} 条（TOP5 上限）", rows.size());
        return rows;
    }

    @Override
    public List<TimeSlotPreferenceVO> timeSlotPreference() {
        List<TimeSlotPreferenceVO> rows = reservationMapper.countTimeSlotPreference();
        // 字典本身是 3 条固定记录，理论上恒为 3 行；这里不补行、不排序 ——
        // 排序交给 SQL 的 ORDER BY t.code，补行交给 LEFT JOIN。
        // Java 再兜一层只会掩盖「字典被误删」这种真正需要暴露的问题
        log.debug("[看板时段偏好] 返回 {} 条", rows.size());
        return rows;
    }
}
