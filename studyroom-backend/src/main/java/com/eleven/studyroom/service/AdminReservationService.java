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

    /**
     * 管理员代核销（B52）。
     *
     * <p><b>与 B27 的分工不可互换</b>：代核销是「人到了但无法自助签到」（0 → 4，座位继续占用到
     * endTime）；强制取消是「人不来 / 需释放座位」（0 → 2，座位立即可被他人预约）。
     * 代核销绝不可用于「帮用户提前占座」——下界校验就是为堵这个漏洞。</p>
     *
     * <p><b>时间窗为闭区间 {@code [startTime, endTime]}（PRD V2.9 / 接口文档 V1.4）</b>：
     * 上界不受 C32 的 30 分钟限制（到馆事实可由管理员现场核实），
     * 但<b>下界与 C32 相同，同为 startTime</b>。用户未到时段管理员不得代签：
     * 否则未到场者被记为使用中、座位被锁到 endTime，既是刷单漏洞，
     * 也让「代核销（到场）vs 强制取消（不来）」的边界彻底失效。</p>
     *
     * <p><b>判定顺序固定</b>：不存在 2002 → 已是 4 幂等成功 → 状态 1/2/3 返 2002
     * → now &lt; startTime 返 2008 → now &gt; endTime 返 2009 → CAS 0 行重查。
     * 状态判定必须早于时间判定，否则已取消的预约会误报「未到签到时间」。</p>
     *
     * @param operator 操作人（取自 B 端 token，用于审计快照）
     * @param id       预约 id
     * @param ip       操作 IP
     * @throws com.eleven.studyroom.exception.BusinessException
     *         2002 不存在/状态不可代核销；2008 未到时段开始；2009 已过时段结束
     */
    void forceCheckIn(LoginUser operator, Long id, String ip);
}
