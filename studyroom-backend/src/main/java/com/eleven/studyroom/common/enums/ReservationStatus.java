package com.eleven.studyroom.common.enums;

/**
 * 预约状态（契约三章 ReservationVO.reserveStatus / 附录 B 状态枚举）。
 *
 * <p>数值与 {@code reservation.reserve_status} 列一一对应，<b>不可调整顺序</b>：
 * 0/1/2/3 同时参与生成列 {@code active_key}/{@code user_active_key} 的 CASE 判定，
 * 只有 0（待使用）会生成非 NULL 的唯一键。</p>
 *
 * <p>中文名由后端派生下发（{@code reserveStatusName}），前端不维护码表，
 * 避免两端文案漂移。</p>
 */
public enum ReservationStatus {

    /** 待使用：唯一会占用座位/用户时段的状态 */
    PENDING(0, "待使用"),
    /** 已完成：定时结单写入，settleTime 有值 */
    COMPLETED(1, "已完成"),
    /** 已取消：用户取消或管理员强退，生成列自动置 NULL 释放座位 */
    CANCELED(2, "已取消"),
    /** 已释放：历史占位状态（生成列同样为 NULL，不占用座位） */
    RELEASED(3, "已释放");

    private final int code;
    private final String name;

    ReservationStatus(int code, String name) {
        this.code = code;
        this.name = name;
    }

    public int getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    /** 是否为「待使用」——取消、CAS、占用判定都以它为准 */
    public static boolean isPending(Integer status) {
        return status != null && status == PENDING.code;
    }

    /**
     * 按 code 取中文名。
     *
     * @param code 状态码，可能来自 DB 的历史脏值
     * @return 匹配的中文名；未知码返回空串，保证 VO 字段恒存在且不抛异常
     */
    public static String nameOf(Integer code) {
        if (code == null) {
            return "";
        }
        for (ReservationStatus status : values()) {
            if (status.code == code) {
                return status.name;
            }
        }
        return "";
    }
}
