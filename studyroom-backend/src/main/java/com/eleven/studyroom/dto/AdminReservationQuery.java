package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.common.QuerySupport;
import lombok.Getter;

import java.time.LocalDate;
import java.util.Set;

/**
 * B 端预约列表查询条件（契约 B26）。
 *
 * <p>与 C16「我的预约」的区别：C 端只能看自己，条件是 userId 恒等于 JWT 的 uid；
 * B 端可查全部，并且多了 {@code username / roomName} 两个模糊条件 —— 它们作用在
 * JOIN 出来的 user / room 上，不是 reservation 自身的列。</p>
 *
 * <p>{@code userId} 与 {@code username} 同时传时取<b>交集</b>（AND），不冲突；
 * 运营通常只会用其中一个。</p>
 */
@Getter
public class AdminReservationQuery {

    private static final Set<String> SORTABLE = Set.of("createTime", "reserveDate", "settleTime");

    private final Long userId;
    /** 用户名模糊 */
    private final String username;
    /** 自习室名模糊 */
    private final String roomName;
    private final Integer timeSlot;
    private final LocalDate reserveDate;
    private final Integer reserveStatus;
    private final long page;
    private final long pageSize;
    /** 已校验的排序字段 */
    private final String sort;
    private final boolean asc;

    private AdminReservationQuery(Long userId, String username, String roomName, Integer timeSlot,
                                  LocalDate reserveDate, Integer reserveStatus,
                                  long page, long pageSize, String sort, boolean asc) {
        this.userId = userId;
        this.username = username;
        this.roomName = roomName;
        this.timeSlot = timeSlot;
        this.reserveDate = reserveDate;
        this.reserveStatus = reserveStatus;
        this.page = page;
        this.pageSize = pageSize;
        this.sort = sort;
        this.asc = asc;
    }

    public static AdminReservationQuery from(Long userId, String username, String roomName,
                                             Integer timeSlot, String reserveDate, Integer reserveStatus,
                                             String page, String pageSize, String sort, String order) {
        QuerySupport.validateSort(sort, SORTABLE);
        PageParams params = PageParams.of(page, pageSize);
        String effectiveSort = (sort == null || sort.isBlank()) ? "createTime" : sort.trim();
        return new AdminReservationQuery(userId,
                QuerySupport.trimToNull(username),
                QuerySupport.trimToNull(roomName),
                timeSlot,
                QuerySupport.parseDate(reserveDate, "reserveDate"),
                reserveStatus,
                params.page(), params.pageSize(), effectiveSort, QuerySupport.resolveAsc(order));
    }

    /**
     * 供 XML {@code ORDER BY ${orderBy}} 使用的排序片段。
     *
     * <p><b>为什么可以用 {@code ${}}：</b>返回值<b>不是</b>用户输入 —— 它是下面 switch 里
     * 硬编码的常量片段，{@link #sort} 已通过白名单校验，方向也只有 ASC/DESC 两种。
     * 用户的原始字符串从不拼进 SQL。</p>
     *
     * <p>每个片段都追加 {@code r.id} 作次级键：同一秒创建的批量数据在翻页时
     * 若只按单一列排序，MySQL 返回顺序不稳定，会出现「第 2 页又冒出第 1 页的行」。</p>
     */
    public String getOrderBy() {
        String direction = asc ? "ASC" : "DESC";
        String column = switch (sort) {
            case "reserveDate" -> "r.reserve_date";
            case "settleTime" -> "r.settle_time";
            default -> "r.create_time";
        };
        return column + " " + direction + ", r.id " + direction;
    }
}
