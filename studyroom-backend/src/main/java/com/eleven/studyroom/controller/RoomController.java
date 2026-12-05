package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.PageResult;
import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.dto.RoomQuery;
import com.eleven.studyroom.service.RoomService;
import com.eleven.studyroom.vo.RoomVO;
import com.eleven.studyroom.vo.SeatMapVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * 自习室接口（契约 C12 列表 / C13 详情 / C14 座位图，均为公开）。
 *
 * query 参数为什么声明成 String：契约 2.6 要求 page=abc 之类
 * 「非整数按默认值静默归一化」，若声明成 Integer，Spring 会在类型转换阶段就抛
 * MethodArgumentTypeMismatchException 变成 400，与契约冲突。
 * 归一化细节见 RoomQuery#from。
 *
 * categoryId 保持 Long：分类 id 传错类型不是「越界」而是真正的参数错误，
 * 返回 400 + code=0 符合契约。
 */
@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    @Autowired
    private RoomService roomService;

    /**
     * GET /api/rooms —— 自习室分页列表。
     *
     * @param name       名称模糊搜索（可空）
     * @param categoryId 分类精确筛选（可空）
     * @param page       页码，默认 1，越界/非整数静默归一化
     * @param pageSize   每页条数，默认 10，最大 100
     * @param sort       排序字段，仅支持 createTime（默认），其他值 400
     * @param order      asc / desc，默认 desc
     * @return data: { total, rows: RoomVO[] }
     */
    @GetMapping
    public Result<PageResult<RoomVO>> page(
            @RequestParam(required = false) String name,
            @RequestParam(required = false) Long categoryId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String pageSize,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String order) {

        RoomQuery query = RoomQuery.from(name, categoryId, page, pageSize, sort, order);
        return Result.success(roomService.page(query));
    }

    /**
     * GET /api/rooms/{roomId} —— 自习室详情。
     *
     * 不存在或已软删：HTTP 200 + code=2003（契约 C13，不是 404）。
     */
    @GetMapping("/{roomId}")
    public Result<RoomVO> detail(@PathVariable Long roomId) {
        return Result.success(roomService.getDetail(roomId));
    }

    /**
     * GET /api/rooms/{roomId}/seats —— 座位图（C14，非分页）。
     *
     * 参数为什么要显式声明 required=true：缺 reserveDate 或 timeSlot
     * 必须是 HTTP 400 + code=0（契约 C14），靠 Spring 的 MissingServletRequestParameterException
     * 落到全局处理器；若写成 required=false 再用 null 判断，很容易被后来者改成 200 业务码。
     *
     * 格式口径：reserveDate 必须是 yyyy-MM-dd，timeSlot 必须是数字，
     * 否则类型转换阶段就 400；而 timeSlot=4 这种「格式对、值非法」返回 200 + 2006。
     */
    @GetMapping("/{roomId}/seats")
    public Result<SeatMapVO> seats(
            @PathVariable Long roomId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate reserveDate,
            @RequestParam Integer timeSlot) {
        return Result.success(roomService.getSeatMap(roomId, reserveDate, timeSlot));
    }
}
