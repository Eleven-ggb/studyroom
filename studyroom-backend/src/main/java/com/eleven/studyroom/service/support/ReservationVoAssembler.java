package com.eleven.studyroom.service.support;

import com.eleven.studyroom.common.enums.ReservationStatus;
import com.eleven.studyroom.entity.TimeSlotDictionary;
import com.eleven.studyroom.mapper.TimeSlotDictionaryMapper;
import com.eleven.studyroom.vo.ReservationVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 预约 VO 派生字段装配器（C16 我的预约 / B26 预约列表共用）。
 *
 * <p>三个字段不进 SQL：{@code reserveStatusName}（中文名）、{@code timeSlotText}（展示文本）、
 * 以及 {@code slotName} 的兜底。它们是纯文案，放 SQL 里既污染查询又难改。
 * 但「怎么拼」必须只有一份 —— C 端和 B 端对同一条预约显示的时段文案不一致，
 * 用户截图来投诉时会非常难解释。</p>
 */
@Component
public class ReservationVoAssembler {

    @Autowired
    private TimeSlotDictionaryMapper timeSlotDictionaryMapper;

    /**
     * 补齐一页记录的派生文案。
     *
     * <p>时段字典只有 3 行，一次全量查回建 map，避免每行查库（N+1）。</p>
     */
    public void decorate(List<ReservationVO> rows) {
        if (rows == null || rows.isEmpty()) {
            return;
        }
        Map<Integer, String> slotNames = loadSlotNames();
        rows.forEach(vo -> decorate(vo, slotNames));
    }

    /**
     * 补齐单条记录的派生文案。
     *
     * @param slotNames code → 名称映射，调用方可复用同一次查询
     */
    public void decorate(ReservationVO vo, Map<Integer, String> slotNames) {
        vo.setReserveStatusName(ReservationStatus.nameOf(vo.getReserveStatus()));
        if (vo.getSlotName() == null || vo.getSlotName().isEmpty()) {
            // JOIN 已带出 slot_name；字典缺行时兜底，保证字段恒有值（前端不必判 null）
            vo.setSlotName(slotNames.getOrDefault(vo.getTimeSlot(), ""));
        }
        vo.setTimeSlotText(timeSlotText(vo.getReserveDate(), vo.getSlotName()));
    }

    /** 时段 code → 名称；字典缺失的 code 直接跳过 */
    public Map<Integer, String> loadSlotNames() {
        List<TimeSlotDictionary> slots = timeSlotDictionaryMapper.selectList(null);
        return slots.stream()
                .filter(s -> s.getCode() != null)
                .collect(Collectors.toMap(TimeSlotDictionary::getCode,
                        s -> s.getName() == null ? "" : s.getName(), (a, b) -> a));
    }

    /**
     * 拼「2026-11-22 上午」。
     *
     * <p>时段名缺失时只留日期，不留尾部空格 —— 前端把这个字符串直接塞进卡片副标题，
     * 多余空格会让对齐看起来莫名其妙。</p>
     */
    public static String timeSlotText(LocalDate reserveDate, String slotName) {
        if (reserveDate == null) {
            return "";
        }
        String date = reserveDate.toString();
        return (slotName == null || slotName.isEmpty()) ? date : date + " " + slotName;
    }
}
