package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.SeatGenerateDTO;
import com.eleven.studyroom.dto.SeatUpdateDTO;
import com.eleven.studyroom.security.UserContext;
import com.eleven.studyroom.service.AdminSeatService;
import com.eleven.studyroom.util.WebUtils;
import com.eleven.studyroom.vo.SeatGenerateResultVO;
import com.eleven.studyroom.vo.SeatImportResultVO;
import com.eleven.studyroom.vo.SeatVO;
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
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * B 端座位管理（契约 B21 ~ B25）。
 *
 * <p><b>路径为什么要拆成 {@code /rooms/{id}/seats} 和 {@code /seats/{id}} 两组：</b>
 * 前三个是「某自习室的座位集合」操作（列表/生成/导入），需要 roomId；
 * 后两个是「针对某个座位」的操作（编辑/删除），只需要 seatId。
 * 契约 B24/B25 的路径就是 {@code /admin/seats/{id}}，没有 room 前缀，
 * 因为 seatId 全局唯一，带上 roomId 反而要额外校验两者是否匹配。</p>
 *
 * <p>因此本类挂在 {@code /api/admin} 根下，而不是 {@code /api/admin/rooms} ——
 * 否则 B24/B25 得写两次完整路径。与 {@link AdminRoomController} 的
 * {@code DELETE /api/admin/rooms/{id}} 不冲突：一个是 rooms，一个是 seats。</p>
 */
@RestController
@RequestMapping("/api/admin")
public class AdminSeatController {

    @Autowired
    private AdminSeatService adminSeatService;

    /**
     * GET /api/admin/rooms/{roomId}/seats —— 座位列表（B21，非分页）。
     *
     * <p>自习室不存在或已软删 → 200 + 2003。</p>
     */
    @GetMapping("/rooms/{roomId}/seats")
    public Result<List<SeatVO>> list(@PathVariable("roomId") Long roomId) {
        return Result.success(adminSeatService.listByRoom(roomId));
    }

    /**
     * POST /api/admin/rooms/{roomId}/seats/generate —— 批量生成座位（B22）。
     *
     * <p>返回 {@code { "generated": 40 }}；写审计 {@code generateSeats}。</p>
     */
    @PostMapping("/rooms/{roomId}/seats/generate")
    public Result<SeatGenerateResultVO> generate(@PathVariable("roomId") Long roomId,
                                                 @Valid @RequestBody SeatGenerateDTO dto,
                                                 HttpServletRequest httpRequest) {
        return Result.success(adminSeatService.generate(
                UserContext.require(), roomId, dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * POST /api/admin/rooms/{roomId}/seats/import —— CSV 导入座位（B23）。
     *
     * <p>{@code multipart/form-data}，文件字段名 {@code file}；
     * 返回 {@code { "imported": 40, "failed": 0 }}。</p>
     */
    @PostMapping("/rooms/{roomId}/seats/import")
    public Result<SeatImportResultVO> importCsv(@PathVariable("roomId") Long roomId,
                                                @RequestParam("file") MultipartFile file,
                                                HttpServletRequest httpRequest) {
        return Result.success(adminSeatService.importCsv(
                UserContext.require(), roomId, file, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * PUT /api/admin/seats/{id} —— 编辑座位（B24）。
     *
     * <p>只改 seatNo / row / col / landmark；seatId 不可变。
     * 新编号与本室其他座位冲突 → 400 + code=0。</p>
     */
    @PutMapping("/seats/{id}")
    public Result<SeatVO> update(@PathVariable("id") Long id,
                                 @Valid @RequestBody SeatUpdateDTO dto,
                                 HttpServletRequest httpRequest) {
        return Result.success(adminSeatService.update(
                UserContext.require(), id, dto, WebUtils.getClientIp(httpRequest)));
    }

    /**
     * DELETE /api/admin/seats/{id} —— 软删除座位（B25，重点）。
     *
     * <p>存在待使用预约 → 200 + 4004。</p>
     */
    @DeleteMapping("/seats/{id}")
    public Result<Void> delete(@PathVariable("id") Long id, HttpServletRequest httpRequest) {
        adminSeatService.delete(UserContext.require(), id, WebUtils.getClientIp(httpRequest));
        return Result.success();
    }
}
