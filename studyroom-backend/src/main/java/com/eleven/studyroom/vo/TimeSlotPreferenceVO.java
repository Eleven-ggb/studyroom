package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 时段偏好（契约 B54）。
 *
 * <p>回答「用户最爱约上午、下午还是晚间」。数据源是时段字典 LEFT JOIN 预约，
 * 因此<b>三个时段恒定返回 3 条</b>，没有预约的时段 count=0 也会出现 ——
 * 环形图少一块比显示 0 更容易被误读成「该时段不存在」。</p>
 *
 * <p><b>起止时刻从字典带出</b>（08:00–12:00 之类），前端图例直接展示，
 * 不在前端硬编码：字典改了，图例跟着改。</p>
 *
 * <p>口径与 B53 一致：累计预约单量，含已取消 / 已释放（偏好是需求侧画像，
 * 不是履约率）。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class TimeSlotPreferenceVO {

    /** 时段编码：1 上午 / 2 下午 / 3 晚间 */
    private Integer timeSlot;

    private String slotName;

    /** HH:mm */
    private String startTime;

    /** HH:mm */
    private String endTime;

    /** 该时段的累计预约单量 */
    private Integer count;
}
