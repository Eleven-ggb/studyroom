package com.eleven.studyroom.common.enums;

/**
 * 审计动作枚举（接口文档附录 C）。
 *
 * <p>两个用途：</p>
 * <ol>
 *   <li><b>写</b>：业务代码用 {@code AuditAction.CREATE_ROOM.code()} 而不是手写字符串，
 *       避免出现 {@code createroom} / {@code createRoom } 这类拼写漂移；</li>
 *   <li><b>读</b>：B08 审计日志列表要把 action 转成中文 {@code actionName}，
 *       前端不维护码表（契约明确要求后端派生）。</li>
 * </ol>
 *
 * <p><b>为什么不把中文名写进数据库：</b>action 是码值，中文是展示层信息。
 * 存中文会导致「改一个文案要 UPDATE 全表历史数据」，而且排序/筛选都会跟着变。</p>
 */
public enum AuditAction {

    /** 管理员登录 */
    LOGIN("login", "管理员登录"),
    /** 修改密码（含首登强制改密） */
    CHANGE_PASSWORD("changePassword", "修改密码"),
    /** 强制取消预约（B27） */
    FORCE_CANCEL_RESERVATION("forceCancelReservation", "强制取消预约"),
    /**
     * 强制代核销（B52）：管理员代替无法自助签到的用户完成核销。
     *
     * <p>与 {@link #FORCE_CANCEL_RESERVATION} 同属管理端强制动作，必须可追溯操作人。
     * <b>C32 用户自助签到不写审计</b>——审计只覆盖 B 端敏感操作，
     * 两者写入的是同一个 {@code check_in_time} 字段，来源差异只体现在本枚举。</p>
     */
    FORCE_CHECK_IN("forceCheckIn", "强制代核销"),
    /** 封禁用户 */
    BAN_USER("banUser", "封禁用户"),
    /** 解封用户 */
    UNBAN_USER("unbanUser", "解封用户"),
    /** 新增管理员 */
    CREATE_ADMIN("createAdmin", "新增管理员"),
    /** 修改 / 启停管理员 */
    UPDATE_ADMIN("updateAdmin", "修改管理员"),
    /** 新增自习室 */
    CREATE_ROOM("createRoom", "新增自习室"),
    /** 修改自习室 */
    UPDATE_ROOM("updateRoom", "修改自习室"),
    /** 删除自习室 */
    DELETE_ROOM("deleteRoom", "删除自习室"),
    /** 批量生成座位 */
    GENERATE_SEATS("generateSeats", "批量生成座位"),
    /** 编辑座位 */
    UPDATE_SEAT("updateSeat", "编辑座位"),
    /** 删除座位 */
    DELETE_SEAT("deleteSeat", "删除座位"),
    /** 新增分类 */
    CREATE_CATEGORY("createCategory", "新增分类"),
    /** 修改分类 */
    UPDATE_CATEGORY("updateCategory", "修改分类"),
    /** 删除分类 */
    DELETE_CATEGORY("deleteCategory", "删除分类"),
    /** 发布资讯 / 公告 */
    PUBLISH_CONTENT("publishContent", "发布内容"),
    /** 新建公告（附录 C 未列出，按「新增操作同一命名规则扩展」） */
    CREATE_ANNOUNCEMENT("createAnnouncement", "新建公告"),
    /** 修改公告 */
    UPDATE_ANNOUNCEMENT("updateAnnouncement", "修改公告"),
    /** 新建资讯 */
    CREATE_NEWS("createNews", "新建资讯"),
    /** 修改资讯 */
    UPDATE_NEWS("updateNews", "修改资讯"),
    /** 新增轮播图 */
    CREATE_BANNER("createBanner", "新增轮播图"),
    /** 修改轮播图 */
    UPDATE_BANNER("updateBanner", "修改轮播图"),
    /** 删除内容（帖子 / 评论 / 轮播图 / 资讯 / 公告） */
    DELETE_CONTENT("deleteContent", "删除内容"),
    /** 处理反馈 */
    HANDLE_FEEDBACK("handleFeedback", "处理反馈");

    private final String code;
    private final String cnName;

    AuditAction(String code, String cnName) {
        this.code = code;
        this.cnName = cnName;
    }

    public String getCode() {
        return code;
    }

    public String getCnName() {
        return cnName;
    }

    /**
     * code → 中文名（B08 列表展示用）。
     *
     * <p>未知 code 原样返回，不抛异常也不返回空串：历史数据里如果有早期拼错的 action，
     * 运维至少要能看到那个原始值，而不是一行空白不知道发生过什么。</p>
     */
    public static String nameOf(String code) {
        if (code == null) {
            return "";
        }
        for (AuditAction action : values()) {
            if (action.code.equals(code)) {
                return action.cnName;
            }
        }
        return code;
    }
}
