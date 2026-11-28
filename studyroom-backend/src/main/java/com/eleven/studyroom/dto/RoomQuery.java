package com.eleven.studyroom.dto;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.common.PageParams;
import com.eleven.studyroom.exception.BusinessException;
import lombok.Getter;
import org.springframework.http.HttpStatus;

import java.util.Set;

/**
 * 自习室列表查询条件（契约 C12）。
 *
 * <p>把「query 参数解析 + 归一化 + 排序白名单校验」收在 DTO 里，Controller 只管收串、
 * Service 只管用，三层职责不互相污染。</p>
 *
 * <p><b>排序白名单：</b>契约 2.6 规定「排序字段非实体字段或约定别名 → 400 + code=0」。
 * 自习室列表只开放 {@code createTime}（默认 desc），传 {@code sort=name} 之类一律拒绝，
 * 而不是静默忽略 —— 静默忽略会让前端以为排序生效，排查成本更高。</p>
 */
@Getter
public class RoomQuery {

    /** 唯一允许的排序字段 */
    public static final String SORT_CREATE_TIME = "createTime";
    /** 允许的排序字段集合（后续如需按名称排序，在此追加即可） */
    private static final Set<String> SORTABLE = Set.of(SORT_CREATE_TIME);

    /** 名称模糊查询，已 trim；为空表示不过滤 */
    private final String name;
    /** 分类精确筛选，null 表示不过滤 */
    private final Long categoryId;
    /** 页码 ≥1 */
    private final long page;
    /** 每页条数 1~100 */
    private final long pageSize;
    /** 是否升序（默认 false = desc） */
    private final boolean asc;

    private RoomQuery(String name, Long categoryId, long page, long pageSize, boolean asc) {
        this.name = name;
        this.categoryId = categoryId;
        this.page = page;
        this.pageSize = pageSize;
        this.asc = asc;
    }

    /**
     * 由原始 query 参数构造。
     *
     * @param name       名称模糊查询，可空
     * @param categoryId 分类 id，可空（非数字会被 Spring 类型转换拦成 400）
     * @param page       页码原始串，非整数按 1
     * @param pageSize   每页条数原始串，非整数按 10、>100 按 100
     * @param sort       排序字段，仅允许 createTime
     * @param order      asc / desc，默认 desc
     * @throws BusinessException 400 + code=0（排序字段或方向非法）
     */
    public static RoomQuery from(String name, Long categoryId,
                                 String page, String pageSize,
                                 String sort, String order) {
        PageParams params = PageParams.of(page, pageSize);
        validateSort(sort);
        return new RoomQuery(
                (name == null || name.isBlank()) ? null : name.trim(),
                categoryId,
                params.page(),
                params.pageSize(),
                resolveAsc(order));
    }

    private static void validateSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return; // 未传 → 走默认 createTime desc
        }
        if (!SORTABLE.contains(sort.trim())) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序字段：" + sort, HttpStatus.BAD_REQUEST);
        }
    }

    private static boolean resolveAsc(String order) {
        if (order == null || order.isBlank()) {
            return false; // 契约 2.6：order 默认 desc
        }
        String normalized = order.trim().toLowerCase();
        return switch (normalized) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序方向：" + order + "（仅支持 asc / desc）", HttpStatus.BAD_REQUEST);
        };
    }
}
