package com.eleven.studyroom.common;

/**
 * 分页参数归一化（契约 2.6）。
 *
 * <p><b>为什么不用 {@code @RequestParam Integer page}：</b>契约要求
 * 「{@code page<1} 或非整数按 1；{@code pageSize<1} 按 1、{@code >100} 按 100，均不报错」。
 * 若直接声明成 {@code Integer}，`page=abc` 会先被 Spring 的类型转换拦下，
 * 变成 400 + code=0，与契约「静默归一化」不符。因此 query 参数一律按 String 接收，
 * 由本类统一解析。</p>
 *
 * <p>归一化规则集中在这里，后续帖子 / 资讯等分页接口直接复用，避免各 Service 各写一套。</p>
 *
 * @param page     页码，≥1
 * @param pageSize 每页条数，1~100
 */
public record PageParams(long page, long pageSize) {

    /** 默认页码 */
    public static final long DEFAULT_PAGE = 1L;
    /** 默认每页条数 */
    public static final long DEFAULT_PAGE_SIZE = 10L;
    /** 每页条数上限（契约 2.6） */
    public static final long MAX_PAGE_SIZE = 100L;

    /**
     * 解析并归一化。
     *
     * @param page     原始 page 字符串，可为 null/空/非整数
     * @param pageSize 原始 pageSize 字符串，可为 null/空/非整数
     */
    public static PageParams of(String page, String pageSize) {
        return new PageParams(
                normalize(page, DEFAULT_PAGE, Long.MAX_VALUE),
                normalize(pageSize, DEFAULT_PAGE_SIZE, MAX_PAGE_SIZE));
    }

    private static long normalize(String raw, long defaultValue, long max) {
        if (raw == null || raw.isBlank()) {
            return defaultValue;
        }
        long value;
        try {
            value = Long.parseLong(raw.trim());
        } catch (NumberFormatException e) {
            // 非整数：按默认值，不报错（契约 2.6）
            return defaultValue;
        }
        if (value < 1) {
            return 1L;
        }
        return Math.min(value, max);
    }
}
