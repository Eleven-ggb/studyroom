package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.exception.BusinessException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Set;

/**
 * 我的预约查询条件（契约 C16）。
 *
 * <p>与 {@link RoomQuery} 同构：分页归一化交给 {@link PageParams}，
 * 排序字段走白名单。契约 2.6 中「其余列表」只开放 {@code createTime}，
 * 所以 {@code sort=roomName} 之类一律 400 + code=0，不做静默忽略。</p>
 *
 * <p>{@code reserveStatus} 不做取值校验：0/1/2/3 之外的值查出来就是空列表，
 * 属于「查无数据」而不是「参数非法」，报 400 反而会让前端筛选项一改就报错。</p>
 */
@Getter
public class ReservationQuery {

    /** 唯一允许的排序字段 */
    public static final String SORT_CREATE_TIME = "createTime";
    /** 排序字段白名单 */
    private static final Set<String> SORTABLE = Set.of(SORT_CREATE_TIME);

    /** 状态筛选，null 表示全部 */
    private final Integer reserveStatus;
    /** 页码 ≥1 */
    private final long page;
    /** 每页条数 1~100 */
    private final long pageSize;
    /** 是否升序（默认 false = desc） */
    private final boolean asc;

    private ReservationQuery(Integer reserveStatus, long page, long pageSize, boolean asc) {
        this.reserveStatus = reserveStatus;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    /**
     * 由原始 query 参数构造。
     *
     * @param reserveStatus 状态筛选，可空
     * @param page          页码原始串，非整数按 1
     * @param pageSize      每页条数原始串，非整数按 10、>100 按 100
     * @param sort          排序字段，仅允许 createTime
     * @param order         asc / desc，默认 desc
     * @throws BusinessException 400 + code=0（排序字段或方向非法）
     */
    public static ReservationQuery from(Integer reserveStatus, String page, String pageSize,
                                        String sort, String order) {
        PageParams params = PageParams.of(page, pageSize);
        validateSort(sort);
        return new ReservationQuery(reserveStatus, params.page(), params.pageSize(), resolveAsc(order));
    }

    private static void validateSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return;
        }
        if (!SORTABLE.contains(sort.trim())) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序字段：" + sort, HttpStatus.BAD_REQUEST);
        }
    }

    private static boolean resolveAsc(String order) {
        if (order == null || order.isBlank()) {
            return false;
        }
        return switch (order.trim().toLowerCase()) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序方向：" + order + "（仅支持 asc / desc）", HttpStatus.BAD_REQUEST);
        };
    }
}
