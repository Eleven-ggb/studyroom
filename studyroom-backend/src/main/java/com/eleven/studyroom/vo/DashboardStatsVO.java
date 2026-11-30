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
 *   <li>有效预约数 effectiveCount = 待使用(0) + 已完成(1) + 已签到(4)，<b>不含</b>已取消/已释放；</li>
 *   <li>已签到 checkedInCount = 4（时段进行中，尚未结单）；</li>
 *   <li>结单量 completedCount = 已完成(1)；</li>
 *   <li>取消率 cancelRate = 已取消(2) / (0+1+2+3+4 五类之和)，分母为 0 时返回 0。</li>
 * </ul>
 *
 * <p><b>五类状态互斥且并集为全部预约</b>，因此分母就是总条数；新增 checkedInCount 后
 * 原先「pending + completed」的算法必须同步改，否则签到中的单子会从分母里凭空消失，
 * 取消率被系统性放大。</p>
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

    /** 有效预约数 = reserveStatus IN (0,1,4)：待使用 + 已完成 + 已签到 */
    private Long effectiveCount;

    /** 待使用 = 0 */
    private Long pendingCount;

    /** 已签到 = 4（时段进行中，尚未结单） */
    private Long checkedInCount;

    /** 已完成 = 1（结单量） */
    private Long completedCount;

    /** 已取消 = 2 */
    private Long cancelCount;

    /** 已释放 = 3（爽约：时段结束仍未签到） */
    private Long releasedCount;

    /** 0 ~ 1，4 位小数；分母为 0 时返回 0 */
    private BigDecimal cancelRate;
}
