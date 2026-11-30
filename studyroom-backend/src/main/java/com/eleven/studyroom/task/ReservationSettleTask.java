package com.eleven.studyroom.task;

import com.eleven.studyroom.mapper.ReservationMapper;
import com.eleven.studyroom.service.support.ReserveTimeRules;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

/**
 * 预约状态推进任务：爽约释放 + 签到结单（PRD V2.9 的 6.3）。
 *
 * <p><b>两条互不重叠的扫描：</b></p>
 * <ol>
 *   <li><b>爽约释放</b>：{@code reserve_status=0} 且 {@code now > endTime} → {@code 3 已释放}，
 *       座位回收，<b>不写 settleTime</b>（没到场不算履约）；</li>
 *   <li><b>正常结单</b>：{@code reserve_status=4} 且 {@code now > endTime} → {@code 1 已完成}，
 *       写 {@code settleTime}（B49 趋势图 type=used 按它分组）。</li>
 * </ol>
 *
 * <p><b>为什么释放时点是 endTime 而不是 startTime + 30 分钟（这是本任务最容易被写错的地方）：</b>
 * 签到窗口在 {@code startTime + 30min} 关闭，但那一刻<b>只关入口、不改状态</b>。
 * 记录继续保持待使用(0)，直到 {@code endTime} 才释放。原因有两条：</p>
 * <ul>
 *   <li>若 13:30 就把状态置为 2 或 3，13:31 用户点签到会命中「状态不可签到」返回
 *       <b>2010</b>，而契约要求的是 <b>2009「已过签到时间」</b>——语义完全不同；</li>
 *   <li>该时段已经开始，系统本就禁止再预约（2006），提前释放不会产生任何可再售座位，
 *       只会让看板提前计数。</li>
 * </ul>
 * <p>同理，爽约的正确终态是 <b>已释放(3)</b> 而不是已取消(2)：取消是「用户主动退出」，
 * 释放是「超时未到」，两者在看板上分属 cancelCount 与 releasedCount，混用会让取消率虚高。</p>
 *
 * <p><b>为什么每分钟跑：</b>结单延迟最长 1 分钟，用户几乎感知不到；
 * 而更高频（如每 10 秒）只会增加空跑查询，对体验没有实际提升。
 * 单次处理量用 LIMIT 限流 + 循环，避免积压时一次锁住整表。</p>
 */
@Slf4j
@Component
public class ReservationSettleTask {

    /** 单批处理行数：兼顾吞吐与锁范围（单批 UPDATE 持有行锁，批太大影响在线预约） */
    private static final int BATCH_SIZE = 200;

    /**
     * 单次执行的最大批数：防止异常数据（如字典被删、时区错乱导致大量记录同时到期）
     * 时无限循环把数据库拖住。50 × 200 = 1 万条/分钟，远超本系统量级。
     */
    private static final int MAX_BATCHES = 50;

    @Autowired
    private ReservationMapper reservationMapper;
    @Autowired
    private ReserveTimeRules reserveTimeRules;

    /**
     * 每分钟第 0 秒执行。
     *
     * <p>cron 用 {@code ?} 占位「日/周」字段（Spring 的 6 位 cron 语法要求二者之一为 ?）。</p>
     */
    @Scheduled(cron = "0 * * * * ?")
    public void scheduled() {
        try {
            runOnce();
        } catch (Exception ex) {
            // 任务异常不能吞掉，否则状态永远不推进；这里记录后等下一分钟重试（SQL 是幂等的）
            log.error("[预约任务] 本轮执行失败，等待下次调度重试", ex);
        }
    }

    /**
     * 执行一轮「释放 + 结单」。
     *
     * <p>公开方法便于手动触发与集成测试；本身不抛异常以外的副作用，可安全重复调用。</p>
     *
     * @return 本轮处理条数（释放数 + 结单数），便于日志与测试断言
     */
    public int runOnce() {
        LocalDateTime now = reserveTimeRules.now();
        int released = drain(() -> reservationMapper.releaseExpired(now, BATCH_SIZE));
        int settled = drain(() -> reservationMapper.settleCheckedIn(now, BATCH_SIZE));

        if (released > 0 || settled > 0) {
            log.info("[预约任务] now={} 释放(爽约)={} 结单(履约)={}", now, released, settled);
        } else {
            log.debug("[预约任务] now={} 无待处理记录", now);
        }
        return released + settled;
    }

    /**
     * 分批抽干：一直更新到某批不足 {@link #BATCH_SIZE} 行，或达到 {@link #MAX_BATCHES} 上限。
     *
     * <p>每批都是独立的 CAS 更新（WHERE 带原状态），并发下与用户签到/取消互不覆盖：
     * 若某行刚被签到，释放语句的 {@code reserve_status=0} 条件就不会命中它。</p>
     */
    private int drain(BatchUpdate update) {
        int total = 0;
        for (int i = 0; i < MAX_BATCHES; i++) {
            int rows = update.execute();
            total += rows;
            if (rows < BATCH_SIZE) {
                break;
            }
            if (i == MAX_BATCHES - 1) {
                log.warn("[预约任务] 达到单轮批数上限 {}×{}，剩余记录留待下一轮", MAX_BATCHES, BATCH_SIZE);
            }
        }
        return total;
    }

    /** 一次批量更新的函数式包装，避免两段几乎相同的 for 循环 */
    @FunctionalInterface
    private interface BatchUpdate {
        int execute();
    }
}
