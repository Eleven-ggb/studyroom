package com.eleven.studyroom.common.enums;

/**
 * 预约状态（契约三章 ReservationVO.reserveStatus / 附录 B 状态枚举）。
 *
 * <p>数值与 {@code reservation.reserve_status} 列一一对应，<b>不可调整顺序</b>：
 * 0/4 同时参与生成列 {@code active_key}/{@code user_active_key} 的 CASE 判定
 * （{@code reserve_status IN (0,4)}），两者都会生成非 NULL 的唯一键。
 * 枚举值不连续（4 是后加的），因此<b>任何校验都必须用显式白名单</b>
 * （{@code [0,1,2,3,4]}），不得用范围推导 —— {@code status <= 3} 这类写法会把已签到漏掉。</p>
 *
 * <p>中文名由后端派生下发（{@code reserveStatusName}），前端不维护码表，
 * 避免两端文案漂移。</p>
 */
public enum ReservationStatus {

    /** 待使用：尚未签到，占用座位/用户时段 */
    PENDING(0, "待使用"),
    /** 已完成：时段结束后由定时任务结单，settleTime 有值（来源只有「已签到」一种） */
    COMPLETED(1, "已完成"),
    /** 已取消：用户取消或管理员强退，生成列自动置 NULL 释放座位 */
    CANCELED(2, "已取消"),
    /** 已释放：时段结束仍未签到（爽约），座位回收，不写 settleTime */
    RELEASED(3, "已释放"),
    /** 已签到：自助签到（C32）或管理员代核销（B52）写入，checkinTime 有值，继续占用至 endTime */
    CHECKED_IN(4, "已签到");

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

    /** 是否为「待使用」——取消、预约冲突补查等只认 0 的场景用它 */
    public static boolean isPending(Integer status) {
        return status != null && status == PENDING.code;
    }

    /**
     * 是否为「有效占用」——待使用(0) 或已签到(4)。
     *
     * <p>座位图可选判定、4002/4004 删除保护、2001 冲突补查都应使用本方法：
     * 已签到的人还在座位上，此时把座位标成可选就是重复售卖。
     * 与生成列 {@code IN (0,4)} 的口径严格一致。</p>
     */
    public static boolean isActive(Integer status) {
        return status != null && (status == PENDING.code || status == CHECKED_IN.code);
    }

    /** 是否为「已签到」——签到幂等判定用 */
    public static boolean isCheckedIn(Integer status) {
        return status != null && status == CHECKED_IN.code;
    }

    /**
     * 终态判定：1/2/3 不可再流转。
     *
     * <p>0 与 4 是「进行态」：0 还能签到/取消/超时释放，4 还能结单。
     * 判断顺序里「状态不可操作」用的就是本方法，避免把 0/4 也拦掉。</p>
     */
    public static boolean isTerminal(Integer status) {
        return status != null
                && (status == COMPLETED.code || status == CANCELED.code || status == RELEASED.code);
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
