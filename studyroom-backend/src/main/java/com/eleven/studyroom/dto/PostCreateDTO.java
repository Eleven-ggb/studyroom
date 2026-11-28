package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 发帖请求体（C23）。
 *
 * <p><b>注意这里没有 authorId 字段：</b>契约要求作者身份取 token 的 uid，
 * 「忽略传入 authorId」。最彻底的做法是 DTO 里根本不声明这个字段 ——
 * 前端传了也绑不进来，不存在「忘了覆盖」的可能。</p>
 */
@Data
public class PostCreateDTO {

    @NotBlank(message = "标题不能为空")
    @Size(max = 100, message = "标题不能超过 100 字")
    private String title;

    @NotBlank(message = "正文不能为空")
    private String content;

    @NotNull(message = "分类 id 不能为空")
    private Long categoryId;

    /**
     * 配图 URL 数组（不是对象数组）。≤9 张，每项必须是 http/https 开头的可访问地址。
     *
     * <p>{@code @Size} 只管个数，URL 格式在 Service 里逐项校验（要给出「第 3 张不是合法 URL」
     * 这种可定位的提示，注解做不到）。</p>
     */
    @Size(max = 9, message = "配图最多 9 张")
    private List<String> images;
}
