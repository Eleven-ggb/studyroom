package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.TimeSlotVO;

import java.util.List;

/**
 * 时段字典服务。
 *
 * <p>时段是取消截止、结单判定、前端时段控件的唯一时间来源，<b>禁止硬编码起止时间</b>。</p>
 */
public interface TimeSlotService {

    /**
     * 查询全量时段字典（非分页），固定按 code 升序。
     *
     * @return 固定 3 条：上午/下午/晚间
     */
    List<TimeSlotVO> listAll();
}
