package com.eleven.studyroom.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.mapper.TimeSlotDictionaryMapper;
import com.eleven.studyroom.service.TimeSlotService;
import com.eleven.studyroom.vo.TimeSlotVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 时段字典服务实现。
 */
@Service
public class TimeSlotServiceImpl implements TimeSlotService {

    @Autowired
    private TimeSlotDictionaryMapper timeSlotDictionaryMapper;

    @Override
    public List<TimeSlotVO> listAll() {
        // 契约：固定按 code 升序，且不接收 page/pageSize/sort，因此这里不能加分页
        List<TimeSlotDictionary> entities = timeSlotDictionaryMapper.selectList(
                new LambdaQueryWrapper<TimeSlotDictionary>()
                        .orderByAsc(TimeSlotDictionary::getCode));

        return entities.stream()
                .map(e -> new TimeSlotVO(e.getCode(), e.getName(), e.getStartTime(), e.getEndTime()))
                .toList();
    }
}
