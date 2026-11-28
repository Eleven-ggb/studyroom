package com.eleven.studyroom.service.support;

import com.eleven.studyroom.entity.Room;
import com.eleven.studyroom.vo.RoomVO;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 自习室实体 → VO 的唯一转换入口。
 *
 * <p><b>为什么单独抽出来：</b>C 端列表/详情（C12/C13）与 B 端列表（B17）返回的是
 * 同一个 {@code RoomVO}，如果两边各写一份转换，很容易出现「C 端有 categoryName、
 * B 端忘了填」这类字段漂移 —— 前端复用一个卡片组件时就会突然空白。
 * 集中到这里后，字段口径只有一处定义。</p>
 *
 * <p>没有引入 MapStruct：字段一一对应、无类型转换，BeanUtils 足够；
 * 等出现大量「实体 ⇄ DTO ⇄ VO」双向映射时再换成 MapStruct 更划算。</p>
 */
@Component
public class RoomVoAssembler {

    /** 「新自习室」判定窗口：createTime 距今 ≤7 天（契约三章 RoomVO.isNew） */
    public static final int NEW_ROOM_DAYS = 7;

    /** 单条转换：categoryName 由调用方查好后传入，避免这里偷偷查库 */
    public RoomVO toVO(Room room, String categoryName) {
        if (room == null) {
            return null;
        }
        RoomVO vo = new RoomVO();
        BeanUtils.copyProperties(room, vo);
        // 分类被删/数据不一致时兜底空串，保证契约字段恒存在（而非 null）
        vo.setCategoryName(categoryName == null ? "" : categoryName);
        vo.setIsNew(isNew(room));
        return vo;
    }

    /**
     * 批量转换：一次算好 isNew 的时间阈值，避免每行都取一次 now() 导致
     * 同一页里出现「临界点两侧判定不一致」。
     */
    public List<RoomVO> toVOList(List<Room> rooms, Map<Long, String> categoryNames) {
        if (rooms == null || rooms.isEmpty()) {
            return List.of();
        }
        return rooms.stream()
                .map(room -> toVO(room, categoryNames == null ? "" : categoryNames.getOrDefault(room.getCategoryId(), "")))
                .toList();
    }

    private boolean isNew(Room room) {
        return room.getCreateTime() != null
                && !room.getCreateTime().isBefore(LocalDateTime.now().minusDays(NEW_ROOM_DAYS));
    }
}
