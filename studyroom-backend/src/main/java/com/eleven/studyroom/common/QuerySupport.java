package com.eleven.studyroom.common;

import com.eleven.studyroom.exception.BusinessException;
import org.springframework.http.HttpStatus;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Set;

/**
 * 查询参数校验与归一化的公共工具。
 *
 * <p><b>为什么单独抽出来：</b>本阶段新增 7 个后台列表接口（B05/B08/B26/B28/B30/B32/B34/
 * B38/B43），每个都要做同一件事 —— 分页归一化、排序字段白名单、排序方向解析。
 * 如果每个 DTO 各抄一份，迟早出现「A 接口支持 sort=id、B 接口不支持」这类不一致，
 * 排查时又得逐个比对。集中一处后口径只有一份。</p>
 *
 * <p><b>为什么排序字段必须走白名单：</b>排序字段最终会拼进 ORDER BY。
 * 直接 {@code ORDER BY ${sort}} 是标准的 SQL 注入面（{@code sort=id;DROP TABLE}）。
 * 这里只接受枚举内的字段名，非白名单一律 400 + code=0，既安全又能让前端及时发现问题，
 * 而不是「传错了没报错但顺序不对」。</p>
 */
public final class QuerySupport {

    private QuerySupport() {
    }

    /**
     * 校验排序字段。
     *
     * @param sort    原始 sort 参数，null/空表示使用默认排序
     * @param allowed 允许的字段集合（真实 DB 列名或实体属性名）
     * @throws BusinessException 400 + code=0（不在白名单）
     */
    public static void validateSort(String sort, Set<String> allowed) {
        if (sort == null || sort.isBlank()) {
            return;
        }
        if (!allowed.contains(sort.trim())) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序字段：" + sort, HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * 解析排序方向，默认降序。
     *
     * @param order 原始 order 参数
     * @throws BusinessException 400 + code=0（不是 asc/desc）
     */
    public static boolean resolveAsc(String order) {
        return resolveAsc(order, false);
    }

    /**
     * 解析排序方向，可指定默认值。
     *
     * <p>轮播图（B34）默认 {@code sort asc}，其余列表默认 {@code createTime desc}，
     * 所以默认方向必须可配。</p>
     */
    public static boolean resolveAsc(String order, boolean defaultAsc) {
        if (order == null || order.isBlank()) {
            return defaultAsc;
        }
        return switch (order.trim().toLowerCase()) {
            case "asc" -> true;
            case "desc" -> false;
            default -> throw new BusinessException(BizCode.FAIL.getCode(),
                    "不支持的排序方向：" + order + "（仅支持 asc / desc）", HttpStatus.BAD_REQUEST);
        };
    }

    /**
     * 空串归一化成 null。
     *
     * <p>模糊查询用：{@code name=} 应该等价于「不筛选」，而不是查 {@code name LIKE '%%'}。
     * 两者结果虽然相同，但前者能少一次 LIKE 条件，也避免把空串透进 SQL。</p>
     */
    public static String trimToNull(String raw) {
        return (raw == null || raw.isBlank()) ? null : raw.trim();
    }

    /**
     * 解析 yyyy-MM-dd 日期筛选参数。
     *
     * <p><b>为什么不直接用 {@code @RequestParam LocalDate}：</b>那样解析失败会被 Spring 抛成
     * {@code MethodArgumentTypeMismatchException}，虽然本项目已统一处理成 400 + code=0，
     * 但错误信息是框架的英文文案（"Failed to convert value..."）。这里自己解析可以给出
     * 「reserveDate 格式应为 yyyy-MM-dd」这样的可读提示。</p>
     *
     * @throws BusinessException 400 + code=0（格式非法）
     */
    public static LocalDate parseDate(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new BusinessException(BizCode.FAIL.getCode(),
                    field + " 格式应为 yyyy-MM-dd", HttpStatus.BAD_REQUEST);
        }
    }
}
