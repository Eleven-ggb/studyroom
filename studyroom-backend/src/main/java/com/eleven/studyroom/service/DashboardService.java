package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.CategoryDistVO;
import com.eleven.studyroom.vo.DashboardStatsVO;
import com.eleven.studyroom.vo.TrendVO;

import java.util.List;

/**
 * 数据看板（契约 B48 ~ B51）。
 *
 * <p>全部是只读聚合，不加事务（单条 SELECT 自带一致性快照，加事务只会多开一个连接）。</p>
 */
public interface DashboardService {

    /** 统计卡片（B48）：存量快照，无时间窗 */
    DashboardStatsVO stats();

    /**
     * 近 7 天趋势（B49）。
     *
     * @param type {@code create} 按 createTime；{@code used} 按 settleTime（且只算已结单）
     * @throws com.eleven.studyroom.exception.BusinessException 400 type 不是 create/used
     */
    TrendVO trends(String type);

    /** 自习室分类分布（B50），含 0 数量分类 */
    List<CategoryDistVO> roomCategoryDist();

    /** 帖子分类分布（B51），含 0 数量分类 */
    List<CategoryDistVO> postCategoryDist();
}
