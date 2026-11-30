package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.ReservationCreateDTO;
import com.eleven.studyroom.dto.ReservationQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.ReservationService;
import com.eleven.studyroom.vo.ReservationVO;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 预约接口（契约 C15 提交 / C16 我的预约 / C17 取消 / C32 到馆签到）。
 *
 * <p><b>鉴权：</b>三个接口都需要登录。{@code /api/reservations/**} 不在
 * {@code SecurityPaths.PUBLIC_MATCHERS} 里，因此被 {@code anyRequest().authenticated()} 拦住；
 * 未带 token → 401，B 端 token 调 C 端接口 → 403 + code=0（过滤器按 aud 判定）。</p>
 *
 * <p><b>身份来源：</b>userId 一律 {@link UserContext#getUserId()}（源自 JWT 的 uid），
 * 不接收任何请求参数形式的 userId —— 契约 2.5 要求「忽略并覆盖请求中传入的身份参数」。</p>
 */
@RestController
@RequestMapping("/api/reservations")
public class ReservationController {

    @Autowired
    private ReservationService reservationService;

    /**
     * POST /api/reservations —— 提交预约（C15）。
     *
     * <p>错误的 HTTP 口径：参数缺失/格式错/座位与自习室不符 → 400 + code=0；
     * 其余业务失败（2001/2003/2004/2005/2006）→ 200 + 对应业务码。</p>
     */
    @PostMapping
    public Result<ReservationVO> create(@Valid @RequestBody ReservationCreateDTO dto) {
        return Result.success(reservationService.create(UserContext.getUserId(), dto));
    }

    /**
     * GET /api/reservations/my —— 我的预约（C16）。
     *
     * @param reserveStatus 状态筛选 0/1/2/3/4（4=已签到），可空
     * @param page          页码，非整数/越界静默归一化
     * @param pageSize      每页条数，默认 10、最大 100
     * @param sort          仅支持 createTime（默认）
     * @param order         asc / desc，默认 desc
     */
    @GetMapping("/my")
    public Result<PageResult<ReservationVO>> my(
            @RequestParam(required = false) Integer reserveStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        ReservationQuery query = ReservationQuery.from(reserveStatus, page, pageSize, sort, order);
        return Result.success(reservationService.myPage(UserContext.getUserId(), query));
    }

    /**
     * PUT /api/reservations/{id}/cancel —— 取消预约（C17）。
     *
     * <p>契约允许返回 null 或更新后的 VO，这里返回 null：前端拿到 code=1 即可刷新列表，
     * 少一次不必要的派生查询。</p>
     */
    @PutMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable Long id) {
        reservationService.cancel(UserContext.getUserId(), id);
        return Result.success(null);
    }

    /**
     * POST /api/reservations/{id}/check-in —— 到馆签到（C32）。
     *
     * <p><b>为什么用 POST 而取消用 PUT：</b>这是契约里显式登记的 RESTful 例外。
     * 签到的动作语义强（一次性事件、写 checkin_time、幂等），C 端自 V1.1 起即发布为 POST；
     * B 端同名动作（B52 代核销）按「B 端动作型接口统一 PUT」的约定用 PUT。
     * <b>两端方法不同是有意为之</b>，不得为「对称」改动已发布的 C32（接口文档 2.1、PRD 3.4）。</p>
     *
     * <p>返回 <b>更新后的 ReservationVO</b>（不是 null）：前端可就地替换该行，
     * 不必整表刷新，签到按钮随即消失。</p>
     */
    @PostMapping("/{id}/check-in")
    public Result<ReservationVO> checkIn(@PathVariable Long id) {
        return Result.success(reservationService.checkIn(UserContext.getUserId(), id));
    }
}
