package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.exception.BusinessException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * B 端自习室列表查询条件（契约 B17）。
 *
 * <p>与 C 端 {@link RoomQuery} 的差别只在多了一个 {@code roomStatus} 筛选：
 * C 端是「所有未删除的自习室都要展示，关闭态由前端置灰」，而 B 端后台需要单独筛出
 * 「开放 / 关闭」两类来做运营维护，所以这个条件只出现在 B 端。</p>
 *
 * <p>{@code page}/{@code pageSize} 仍用 String 接收：契约 2.6 要求非整数静默归一化，
 * 声明成 Integer 会在类型转换阶段被 Spring 判成 400。</p>
 */
@Getter
public class AdminRoomQuery {

    /** 唯一允许的排序字段（契约 B17：默认 createTime） */
    public static final String SORT_CREATE_TIME = "createTime";

    private final String name;
    private final Long categoryId;
    private final Integer roomStatus;
    private final long page;
    private final long pageSize;
    private final boolean asc;

    private AdminRoomQuery(String name, Long categoryId, Integer roomStatus,
                           long page, long pageSize, boolean asc) {
        this.name = name;
        this.categoryId = categoryId;
        this.roomStatus = roomStatus;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    public static AdminRoomQuery from(String name, Long categoryId, Integer roomStatus,
                                      String page, String pageSize,
                                      String sort, String order) {
        PageParams params = PageParams.of(page, pageSize);
        validateSort(sort);
        return new AdminRoomQuery(
                (name == null || name.isBlank()) ? null : name.trim(),
                categoryId,
                roomStatus,
                params.page(),
                params.pageSize(),
                resolveAsc(order));
    }

    /** 只支持 createTime，其他值按参数错误处理（与 C12 口径一致） */
    private static void validateSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return;
        }
        if (!SORT_CREATE_TIME.equals(sort.trim())) {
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
