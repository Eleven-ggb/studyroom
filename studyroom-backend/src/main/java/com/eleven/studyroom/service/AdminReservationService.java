package com.eleven.studyroom.service;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.dto.AdminReservationQuery;
import com.eleven.studyroom.security.LoginUser;
import com.eleven.studyroom.vo.ReservationVO;

/**
 * B 端预约管理（契约 B26 列表 / B27 强制取消）。
 *
 * <p>与 C 端 {@link ReservationService} 的分工：C 端只能看/取消自己的预约，
 * 且取消前必须做归属校验（2007 防枚举）；B 端可查全部、可取消任何人的待使用预约，
 * 这正是「管理员权限」的含义，所以 B27 的 CAS <b>不带 userId</b>。</p>
 */
public interface AdminReservationService {

    /**
     * 预约分页列表（B26）。
     *
     * <p>支持 userId / username / roomName / timeSlot / reserveDate / reserveStatus 任意组合筛选。
     * roomName、seatNo 来自 LEFT JOIN 且<b>不过滤软删</b>（BR-030）：资源被删后历史预约
     * 仍要显示当时的名字，否则列表会出现空白行。</p>
     */
    PageResult<ReservationVO> page(AdminReservationQuery query);

    /**
     * 强制取消预约（B27）。
     *
     * <p><b>与 C17 的三点差异：</b></p>
     * <ol>
     *   <li>CAS 不带 userId（管理员可取消任何人）；</li>
     *   <li>不需要 2007 的归属判定，预约不存在与不可取消统一 2002；</li>
     *   <li>不写 settleTime —— 取消不是结单，写了会污染 B49 按 settle_time 的统计口径。</li>
     * </ol>
     *
     * @throws com.eleven.studyroom.exception.BusinessException 2002 预约不存在或非待使用
     */
    void forceCancel(LoginUser operator, Long id, String ip);
}
