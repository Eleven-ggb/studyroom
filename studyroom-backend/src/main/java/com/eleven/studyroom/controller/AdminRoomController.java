package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.AdminRoomQuery;
import com.eleven.studyroom.dto.RoomSaveDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminRoomService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.RoomVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * B 端自习室管理（契约 B17 ~ B20）。
 *
 * <p><b>鉴权：</b>{@code /api/admin/**} 由 {@code SecurityConfig} 统一要求 ROLE_ADMIN，
 * 普通用户 token 会在 {@code JwtAuthenticationFilter} 的端隔离处被拦成 403 + code=0，
 * 根本进不来。首登需改密的管理员则被拦成 403 + 1006。</p>
 *
 * <p><b>操作人来源：</b>一律 {@link UserContext#require()}（JWT 的 aid），
 * 不接受请求参数里的 adminId —— 否则谁都能伪造审计记录。</p>
 */
@RestController
@RequestMapping("/api/admin/rooms")
public class AdminRoomController {

    @Autowired
    private AdminRoomService adminRoomService;

    /**
     * GET /api/admin/rooms —— 自习室分页列表（B17）。
     *
     * @param name       名称模糊搜索，可空
     * @param categoryId 分类精确筛选，可空
     * @param roomStatus 1 开放 / 0 关闭，可空表示不限
     * @param page       页码，非整数/越界静默归一化
     * @param pageSize   每页条数，默认 10、最大 100
     * @param sort       仅支持 createTime
     * @param order      asc / desc，默认 desc
     */
    @GetMapping
    public Result<PageResult<RoomVO>> page(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) Integer roomStatus,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        AdminRoomQuery query = AdminRoomQuery.from(name, categoryId, roomStatus, page, pageSize, sort, order);
        return Result.success(adminRoomService.page(query));
    }

    /**
     * POST /api/admin/rooms —— 新增自习室（B18）。
     *
     * <p>成功后写审计 {@code action=createRoom}。</p>
     */
    @PostMapping
    public Result<RoomVO> create(@Valid @RequestBody RoomSaveDTO dto, HttpServletRequest httpRequest) {
        return Result.success(adminRoomService.create(
                UserContext.require(), dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * PUT /api/admin/rooms/{id} —— 修改自习室（B19）。
     *
     * <p>成功后写审计 {@code action=updateRoom}。</p>
     */
    @PutMapping("/{id}")
    public Result<RoomVO> update(@PathVariable("id") Long id,
                                 @Valid @RequestBody RoomSaveDTO dto,
                                 HttpServletRequest httpRequest) {
        return Result.success(adminRoomService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * DELETE /api/admin/rooms/{id} —— 软删除自习室（B20，重点）。
     *
     * <p>存在待使用预约 → 200 + 4002；成功则同事务级联软删座位并写审计 {@code deleteRoom}。</p>
     */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminRoomService.delete(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
