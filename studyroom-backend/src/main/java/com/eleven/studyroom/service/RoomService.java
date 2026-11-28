package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.RoomQuery;
import com.eleven.studyroom.vo.RoomVO;
import com.eleven.studyroom.vo.SeatMapVO;

import java.time.LocalDate;

/**
 * 自习室查询服务（契约 C12 列表 / C13 详情 / C14 座位图，公开接口）。
 *
 * <p>本阶段只做读，不涉及新增/修改/软删除（那是 B17-B20 的范围）。</p>
 */
public interface RoomService {

    /**
     * 分页查询自习室列表。
     *
     * <p>只返回 {@code is_deleted=0} 的记录（由 {@code @TableLogic} 自动追加条件）；
     * {@code room_status=0}（已关闭）<b>仍然返回</b>，由前端把「去预约」置灰，详情仍可查看。</p>
     */
    PageResult<RoomVO> page(RoomQuery query);

    /**
     * 查询自习室详情。
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2003 不存在或已软删（HTTP 200，
     *         <b>不是 404</b>：404 只表示路由不存在）
     */
    RoomVO getDetail(Long roomId);

    /**
     * 座位图（契约 C14，非分页）。
     *
     * <p>校验顺序即错误码优先级：自习室不可预约 → 2003；日期越界 → 2005；
     * 时段非法/已开始/未落在开放区间 → 2006。</p>
     *
     * @param roomId      自习室 id
     * @param reserveDate 预约日期（yyyy-MM-dd）
     * @param timeSlot    时段编码 1/2/3
     * @return 座位图对象（含时段字典信息与全部未软删座位）
     */
    SeatMapVO getSeatMap(Long roomId, LocalDate reserveDate, Integer timeSlot);
}
