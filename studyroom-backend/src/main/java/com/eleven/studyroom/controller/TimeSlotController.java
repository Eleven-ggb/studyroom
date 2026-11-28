package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.service.TimeSlotService;
import com.eleven.studyroom.vo.TimeSlotVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 时段字典接口（契约 C09）。
 *
 * <p>公开接口、<b>非分页</b>：不接收 page/pageSize/sort，data 直接是数组。</p>
 */
@RestController
@RequestMapping("/api/time-slots")
public class TimeSlotController {

    @Autowired
    private TimeSlotService timeSlotService;

    /**
     * GET /api/time-slots —— 返回固定 3 条时段（按 code 升序）。
     */
    @GetMapping
    public Result<List<TimeSlotVO>> list() {
        return Result.success(timeSlotService.listAll());
    }
}
