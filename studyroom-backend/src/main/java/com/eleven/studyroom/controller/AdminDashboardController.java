package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.service.DashboardService;
import com.eleven.studyroom.vo.CategoryDistVO;
import com.eleven.studyroom.vo.DashboardStatsVO;
import com.eleven.studyroom.vo.TrendVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * B 端数据看板（契约 B48 ~ B51）。
 *
 * <p>四个接口都是只读聚合，无需操作人信息，因此不接收 {@code HttpServletRequest}、
 * 也不写审计 —— 查看看板不改变任何状态，记账只会把审计表刷满。</p>
 */
@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    @Autowired
    private DashboardService dashboardService;

    /**
     * GET /api/admin/dashboard/stats —— 统计卡片（B48）。
     *
     * <p>返回的是<b>截至查询时刻的存量快照</b>，无时间窗；取消率分母为 0 时返回 0。</p>
     */
    @GetMapping("/stats")
    public Result<DashboardStatsVO> stats() {
        return Result.success(dashboardService.stats());
    }

    /**
     * GET /api/admin/dashboard/trends —— 近 7 天趋势（B49）。
     *
     * @param type 必填，{@code create}（按 createTime）或 {@code used}（按 settleTime）
     */
    @GetMapping("/trends")
    public Result<TrendVO> trends(@RequestParam String type) {
        return Result.success(dashboardService.trends(type));
    }

    /**
     * GET /api/admin/dashboard/room-category —— 自习室分类分布（B50）。
     *
     * <p>data 直接是数组，不包 points/total；含 0 数量分类，与 stats.roomCount 同口径。</p>
     */
    @GetMapping("/room-category")
    public Result<List<CategoryDistVO>> roomCategory() {
        return Result.success(dashboardService.roomCategoryDist());
    }

    /**
     * GET /api/admin/dashboard/post-category —— 帖子分类分布（B51）。
     *
     * <p>与 stats.postCount 同口径（帖子物理删除，不需过滤软删）。</p>
     */
    @GetMapping("/post-category")
    public Result<List<CategoryDistVO>> postCategory() {
        return Result.success(dashboardService.postCategoryDist());
    }
}
