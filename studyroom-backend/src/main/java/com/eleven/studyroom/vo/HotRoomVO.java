package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 热门自习室排行（契约 B53）。
 *
 * <p><b>口径：累计预约单量，含已取消 / 已释放。</b>「热门」衡量的是需求强度，
 * 用户约了又取消，仍然说明这间自习室被需要；只统计有效预约会让热门榜
 * 在取消高峰（例如换座）后失真。KPI 卡片上的「有效预约」另有一套口径，
 * 两者不可互相引用来解释。</p>
 *
 * <p><b>已软删的自习室不参与排名</b>：JOIN 时带 {@code is_deleted = 0}，
 * 否则历史预约会把已经下线的房间顶上榜首，运营看到一个不存在的名字。</p>
 *
 * <p>字段别名与 SQL 的 {@code AS} 保持一致，省掉一层 resultMap。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class HotRoomVO {

    private Long roomId;

    /** 自习室名称（取 room 当前值，改名后看板自动跟随） */
    private String roomName;

    /** 累计预约单量 */
    private Integer count;
}
