package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.ReservationCreateDTO;
import com.eleven.studyroom.dto.ReservationQuery;
import com.eleven.studyroom.vo.ReservationVO;

/**
 * 预约服务（契约 C15 提交 / C16 我的预约 / C17 取消）。
 *
 * <p><b>身份一律由调用方从 JWT（{@code UserContext}）取出后传入</b>，
 * 本接口不接受「请求体里的 userId」——这是防越权的第一道闸门。</p>
 */
public interface ReservationService {

    /**
     * 提交预约（C15）。
     *
     * <p>并发策略：<b>不做「先查后写」</b>，直接 INSERT，靠 DB 的两个生成列唯一索引
     * （{@code uk_active} / {@code uk_user_active}）裁决；捕获 1062 后映射为 2004 / 2001。</p>
     *
     * @param userId 当前用户 id（取自 token）
     * @param dto    预约参数
     * @return 新建预约的 ReservationVO（含派生字段）
     * @throws com.eleven.studyroom.exception.BusinessException
     *         400 座位与自习室不符 / 2003 自习室不可约 / 2005 日期越界 /
     *         2006 时段不可约 / 2004 已约该时段 / 2001 座位已被占
     */
    ReservationVO create(Long userId, ReservationCreateDTO dto);

    /**
     * 我的预约分页（C16）。
     *
     * @param userId 当前用户 id（取自 token，忽略任何请求参数）
     * @param query  状态筛选 + 分页 + 排序
     */
    PageResult<ReservationVO> myPage(Long userId, ReservationQuery query);

    /**
     * 取消预约（C17）。
     *
     * <p>流程严格按契约 2.8 的 CAS 模板：先按 {@code (id, userId)} 查一次，
     * 查不到直接 2007（防枚举，不区分「不存在」与「别人的」）；
     * 再做状态与时间判定；最后 CAS 更新，受影响行数 0 → 2002。</p>
     *
     * @param userId        当前用户 id（取自 token）
     * @param reservationId 预约 id
     * @throws com.eleven.studyroom.exception.BusinessException 2007 不存在/无权；2002 不可取消
     */
    void cancel(Long userId, Long reservationId);
}
