package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.CategoryDistVO;
import com.eleven.studyroom.vo.DashboardStatsVO;
import com.eleven.studyroom.vo.HotRoomVO;
import com.eleven.studyroom.vo.TimeSlotPreferenceVO;
import com.eleven.studyroom.vo.TrendVO;

import java.util.List;

/**
 * 数据看板（契约 B48 ~ B54）。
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

    /**
     * 热门自习室 TOP5（B53）：按累计预约单量倒序，已软删自习室不参与。
     *
     * <p>可能少于 5 条（预约集中在少数房间时），也可能为空（新库）。
     * 前端按实际长度渲染，不要补空行。</p>
     */
    List<HotRoomVO> hotRooms();

    /** 用户预约时段偏好（B54）：恒定 3 条（上午/下午/晚间），无预约的时段 count=0 */
    List<TimeSlotPreferenceVO> timeSlotPreference();
}
