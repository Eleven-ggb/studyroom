package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预约 VO（契约三章 ReservationVO，C15 创建返回 / C16 我的预约 / B26 预约列表共用一个）。
 *
 * <p><b>派生字段（4 个）及来源：</b></p>
 * <table border="1">
 *   <tr><th>字段</th><th>来源</th></tr>
 *   <tr><td>roomName</td><td>LEFT JOIN room（<b>不过滤 is_deleted</b>，自习室软删后历史预约仍显示原名）</td></tr>
 *   <tr><td>seatNo</td><td>LEFT JOIN seat（同样不过滤 is_deleted，契约 BR-030）</td></tr>
 *   <tr><td>slotName</td><td>LEFT JOIN time_slot_dictionary ON t.code = r.time_slot</td></tr>
 *   <tr><td>reserveStatusName / timeSlotText</td><td>Service 内存派生（纯文案，没必要进 SQL）</td></tr>
 * </table>
 *
 * <p><b>为什么 JOIN 故意不加软删条件：</b>历史预约是事实记录，座位/自习室后来被删了，
 * 用户仍需要看到「我当时约的是 A01、静音自习室」。加了 {@code is_deleted=0} 会让详情页
 * 出现一整片空白，用户只会以为系统丢了数据。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class ReservationVO {

    /** 预约 id */
    private Long id;

    /** 用户 id */
    private Long userId;

    /** 用户名〔派生，B 端列表用；C 端为自己的用户名〕 */
    private String username;

    /** 自习室 id */
    private Long roomId;

    /** 自习室名〔派生〕 */
    private String roomName;

    /** 座位 id */
    private Long seatId;

    /** 座位号〔派生〕 */
    private String seatNo;

    /** 预约日期 yyyy-MM-dd */
    private LocalDate reserveDate;

    /** 时段编码 1/2/3 */
    private Integer timeSlot;

    /** 时段名〔派生〕 */
    private String slotName;

    /** 0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 */
    private Integer reserveStatus;

    /** 状态中文名〔派生〕 */
    private String reserveStatusName;

    /** 结单时刻（仅 reserveStatus=1 有值） */
    private LocalDateTime settleTime;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 「日期 + 时段名」展示文本〔派生〕，如 "2026-11-22 上午" */
    private String timeSlotText;
}
