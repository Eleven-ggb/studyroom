package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预约 VO（契约三章 ReservationVO，C15 创建返回 / C16 我的预约 / B26 预约列表共用一个）。
 *
 * 派生字段（4 个）及来源：
 * 字段 | 来源
 * --- | ---
 * roomName | LEFT JOIN room（不过滤 is_deleted，自习室软删后历史预约仍显示原名）
 * seatNo | LEFT JOIN seat（同样不过滤 is_deleted，契约 BR-030）
 * slotName | LEFT JOIN time_slot_dictionary ON t.code = r.time_slot
 * reserveStatusName / timeSlotText | Service 内存派生（纯文案，没必要进 SQL）
 *
 * 为什么 JOIN 故意不加软删条件：历史预约是事实记录，座位/自习室后来被删了，
 * 用户仍需要看到「我当时约的是 A01、静音自习室」。加了 is_deleted=0 会让详情页
 * 出现一整片空白，用户只会以为系统丢了数据。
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

    /** 0 待使用 / 1 已完成 / 2 已取消 / 3 已释放 / 4 已签到 */
    private Integer reserveStatus;

    /** 状态中文名〔派生〕 */
    private String reserveStatusName;

    /**
     * 签到时刻（接口文档字段名固定为 checkinTime，对应列 check_in_time）。
     *
     * 字段名为什么不是 checkInTime：契约自 V1.0 起就写的是 checkinTime，
     * 前端按此取值；改大小写等于破坏已发布字段。DB 列名 check_in_time 由
     * map-underscore-to-camel-case 映射成 checkinTime，二者刚好对上。
     *
     * 可空：null 表示从未签到（待使用 / 已取消 / 已释放，以及 V1.1 上线前的历史已完成记录）。
     * 前端不得用本字段判断「是否已完成」，必须看 reserveStatus。
     */
    private LocalDateTime checkinTime;

    /** 结单时刻（仅 reserveStatus=1 有值） */
    private LocalDateTime settleTime;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 「日期 + 时段名」展示文本〔派生〕，如 "2026-11-22 上午" */
    private String timeSlotText;
}
