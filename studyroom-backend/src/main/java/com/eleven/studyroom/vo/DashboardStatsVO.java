package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 看板统计卡片（契约 B48）。
 *
 * <p><b>全部是「截至查询时刻的存量快照」，没有时间窗</b>：运营看到的数字要和列表页
 * 翻出来的条数对得上，所以不带「近 7 天」之类的过滤。</p>
 *
 * <p><b>指标口径（界面文案不得混称）：</b></p>
 * <ul>
 *   <li>有效预约数 effectiveCount = 待使用(0) + 已完成(1)，<b>不含</b>已取消/已释放；</li>
 *   <li>结单量 completedCount = 已完成(1)；</li>
 *   <li>取消率 cancelRate = 已取消(2) / (有效 + 已取消 + 已释放)，分母为 0 时返回 0。</li>
 * </ul>
 *
 * <p>用 {@link BigDecimal} 而不是 double 是为了让 0.0476 这种「4 位小数」在 JSON 里
 * 稳定输出成 {@code 0.0476}，避免 double 二进制误差出现 0.04760000000000001。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class DashboardStatsVO {

    /** 自习室数（isDeleted=0） */
    private Long roomCount;

    /** 现存资讯数（资讯物理删除，故等于全表条数） */
    private Long newsCount;

    /** 现存帖子数（帖子物理删除，故等于全表条数） */
    private Long postCount;

    /** 有效预约数 = reserveStatus IN (0,1) */
    private Long effectiveCount;

    /** 待使用 = 0 */
    private Long pendingCount;

    /** 已完成 = 1（结单量） */
    private Long completedCount;

    /** 已取消 = 2 */
    private Long cancelCount;

    /** 已释放 = 3（v1 恒为 0，字段保留以免前端改版） */
    private Long releasedCount;

    /** 0 ~ 1，4 位小数；分母为 0 时返回 0 */
    private BigDecimal cancelRate;
}
