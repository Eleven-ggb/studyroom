package com.eleven.studyroom.common;

import org.springframework.http.HttpStatus;

/**
 * 业务错误码枚举 —— 与接口文档 2.4「业务错误码表（完整）」逐条对齐。
 *
 * <p>分段规则：1xxx 账户 / 2xxx 预约 / 3xxx 帖子 / 4xxx 内容与资源约束。
 * 参数校验类错误一律 HTTP 400 + {@code code=0}，不占用业务码。</p>
 *
 * <p><b>关于 httpStatus 字段：</b>它是该码的「默认」HTTP 状态，仅作默认值参考。
 * 少数错误码在不同场景下 HTTP 状态不同，必须由调用方显式指定，例如：</p>
 * <ul>
 *   <li>1003 账号已被封禁：登录时返回 200（不签发 token），已登录用户调需登录接口时返回 403。
 *       故默认 OK，拦截场景用 {@code BusinessException.of(ACCOUNT_BANNED, HttpStatus.FORBIDDEN)}。</li>
 *   <li>0 操作失败：普通业务失败 200，越权/跨端调用 403。</li>
 * </ul>
 *
 * <p>注意：文档中 4004 之后直接是 4006，<b>不存在 4005</b>，本枚举不臆造该码。</p>
 */
public enum BizCode {

    // ==================== 通用 ====================
    /** 业务成功 */
    SUCCESS(1, "success", HttpStatus.OK),
    /** 通用失败兜底；普通业务失败 200，越权/跨端调 B 端接口时 403 */
    FAIL(0, "操作失败", HttpStatus.OK),

    // ==================== 1xxx 账户 ====================
    /** 注册 username 冲突（uk_username） */
    USERNAME_EXISTS(1001, "用户名已存在", HttpStatus.OK),
    /** 登录用户名或密码错误 */
    LOGIN_FAILED(1002, "用户名或密码错误", HttpStatus.OK),
    /** 账号已被封禁：登录 200；已登录调需登录接口 403 */
    ACCOUNT_BANNED(1003, "账号已被封禁", HttpStatus.OK),
    /** 修改密码时旧密码校验失败 */
    OLD_PASSWORD_ERROR(1004, "旧密码错误", HttpStatus.OK),
    /** 停用管理员持 token 调 B 端接口 */
    ADMIN_DISABLED(1005, "管理员账号已停用", HttpStatus.FORBIDDEN),
    /** 首登管理员访问非改密接口 */
    PASSWORD_CHANGE_REQUIRED(1006, "需强制修改密码", HttpStatus.FORBIDDEN),
    /** 管理员停用自己 */
    CANNOT_DISABLE_SELF(1007, "不能停用当前账号", HttpStatus.OK),
    /** 新增管理员 username 冲突 */
    ADMIN_USERNAME_EXISTS(1008, "管理员用户名已存在", HttpStatus.OK),

    // ==================== 2xxx 预约 ====================
    /** activeKey 命中：座位在该时段已被有效预约占用 */
    SEAT_OCCUPIED(2001, "座位在该时段已被预约", HttpStatus.OK),
    /**
     * 该预约不可取消：非待使用（含已签到 4）/ 已过取消时点 / CAS 影响行数为 0。
     *
     * <p><b>复用范围（接口文档 V1.4 / PRD V2.9）</b>：取消（C17、B27）与管理员代核销（B52）
     * 共用本码——B52 的「不存在 / 状态 1-2-3 / CAS 0 行」本质都是「当前状态不可操作」。
     * 两处 {@code msg} 不同：取消为「该预约不可取消」，代核销由调用方覆写为
     * 「该预约状态不可代核销」。<b>C32 签到链路严禁返回本码</b>（签到冲突走 2010）。</p>
     */
    RESERVATION_NOT_CANCELABLE(2002, "该预约不可取消", HttpStatus.OK),
    /** 自习室 ID 不存在 / 已关闭 / 已软删 */
    ROOM_NOT_AVAILABLE(2003, "自习室不存在或不可预约", HttpStatus.OK),
    /** userActiveKey 命中：同用户同日同时段已有待使用预约（判定优先于 2001） */
    ALREADY_RESERVED_SLOT(2004, "您已预约该时段座位", HttpStatus.OK),
    /** 不在含当天连续 7 个自然日内 */
    INVALID_RESERVE_DATE(2005, "预约日期不合法", HttpStatus.OK),
    /** 时段编码非法 / 已开始 / 已结束 / 未完全落在开放区间 */
    INVALID_TIME_SLOT(2006, "该时段不可预约", HttpStatus.OK),
    /** 用户取消时预约不存在或 userId 不符（防枚举，同码） */
    RESERVATION_NOT_FOUND(2007, "预约不存在或无权操作", HttpStatus.OK),
    /**
     * 未到签到时间：当前时间 &lt; 预约日 + 时段字典 startTime。
     *
     * <p><b>C32 与 B52 共用本码</b>（接口文档 2.4）：C32 的下界是签到窗口开启时刻、
     * B52 的下界是时段开始时刻，两者同为 {@code startTime}。B52 场景 msg 由调用方
     * 覆写为「该预约未到时段开始时间，不可代核销」。</p>
     */
    NOT_REACHED_CHECK_IN(2008, "未到签到时间", HttpStatus.OK),
    /**
     * 已过签到时间：<b>按接口分化</b>。
     * C32 → {@code now > startTime + 30 分钟}；B52 → {@code now > endTime}。
     * 同一个码，两个上界，前端均直接展示 msg。
     */
    PASSED_CHECK_IN(2009, "已过签到时间", HttpStatus.OK),
    /**
     * 该预约不可签到：仅 C32 使用（状态为 1/2/3，或 CAS 0 行且重查非已签到）。
     *
     * <p><b>与 2002 严格分离</b>：2002 用于「取消 + 管理员代核销」，
     * 2010 仅用于「C 端自助签到」。B52 不得返回本码，C32 不得返回 2002。</p>
     */
    CANNOT_CHECK_IN(2010, "该预约不可签到", HttpStatus.OK),

    // ==================== 3xxx 帖子 ====================
    /** 帖子不存在或已删除 */
    POST_NOT_FOUND(3001, "帖子不存在或已删除", HttpStatus.OK),

    // ==================== 4xxx 内容与资源约束 ====================
    /** 资讯/公告详情查询失败（含未发布 ID） */
    CONTENT_NOT_FOUND(4001, "内容不存在或已删除", HttpStatus.OK),
    /** 删除自习室时存在 reserveStatus=0 */
    ROOM_HAS_ACTIVE_RESERVATION(4002, "自习室存在未完成预约，禁止删除", HttpStatus.OK),
    /** 删除自习室分类时其下仍有自习室 */
    ROOM_CATEGORY_IN_USE(4003, "分类下仍有自习室，禁止删除", HttpStatus.OK),
    /** 删除座位时存在 reserveStatus=0 */
    SEAT_HAS_ACTIVE_RESERVATION(4004, "座位存在未完成预约，禁止删除", HttpStatus.OK),
    /** 删除帖子分类时仍有帖子引用（文档无 4005，此处直接 4006） */
    POST_CATEGORY_IN_USE(4006, "分类下仍有内容，禁止删除", HttpStatus.OK),
    /** 新增/修改分类 name 重复 */
    CATEGORY_NAME_EXISTS(4007, "分类名称已存在", HttpStatus.OK);

    private final int code;
    private final String msg;
    private final HttpStatus httpStatus;

    BizCode(int code, String msg, HttpStatus httpStatus) {
        this.code = code;
        this.msg = msg;
        this.httpStatus = httpStatus;
    }

    public int getCode() {
        return code;
    }

    public String getMsg() {
        return msg;
    }

    public HttpStatus getHttpStatus() {
        return httpStatus;
    }

    /**
     * 按 code 反查枚举，用于把历史数据/DB 异常里的码还原成可展示文案。
     *
     * @param code 业务码
     * @return 匹配的枚举；未匹配返回 {@link #FAIL}
     */
    public static BizCode fromCode(int code) {
        for (BizCode value : values()) {
            if (value.code == code) {
                return value;
            }
        }
        return FAIL;
    }
}
