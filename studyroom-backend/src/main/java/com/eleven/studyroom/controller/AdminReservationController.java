package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminReservationQuery;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminReservationService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.ReservationVO;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * B 端预约管理接口（契约 B26 / B27）。
 *
 * <p>路径 {@code /api/admin/reservations}，与 C 端 {@code /api/reservations} 隔离：
 * C 端只能看自己的，B 端可查全部。端隔离由过滤器保证（aud 不匹配 → 403 + code=0）。</p>
 */
@RestController
@RequestMapping("/api/admin/reservations")
public class AdminReservationController {

    @Autowired
    private AdminReservationService adminReservationService;

    /**
     * GET /api/admin/reservations —— 预约分页列表（B26）。
     *
     * @param userId        用户 id 精确筛选
     * @param username      用户名模糊
     * @param roomName      自习室名模糊
     * @param timeSlot      时段编码精确
     * @param reserveDate   预约日期 yyyy-MM-dd
     * @param reserveStatus 0/1/2/3
     * @param page          页码
     * @param pageSize      每页条数
     * @param sort          createTime / reserveDate / settleTime
     * @param order         asc / desc，默认 desc
     */
    @GetMapping
    public Result<PageResult<ReservationVO>> page(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String username,
            @RequestParam(required = false) String roomName,
            @RequestParam(required = false) Integer timeSlot,
            @RequestParam(required = false) String reserveDate,
            @RequestParam(required = false) Integer reserveStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminReservationQuery query = AdminReservationQuery.from(userId, username, roomName,
                timeSlot, reserveDate, reserveStatus, page, pageSize, sort, order);
        return Result.success(adminReservationService.page(query));
    }

    /**
     * PUT /api/admin/reservations/{id}/cancel —— 强制取消预约（B27）。
     *
     * <p>非待使用 / 不存在 → 200 + 2002；成功写审计 {@code forceCancelReservation}。</p>
     */
    @PutMapping("/{id}/cancel")
    public Result<Void> cancel(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminReservationService.forceCancel(UserContext.require(), id,
                WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
