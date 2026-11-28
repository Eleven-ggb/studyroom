package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增 / 修改分类请求（契约 B10/B11/B14/B15，自习室分类与帖子分类共用）。
 *
 * <p>两类分类的请求结构完全一致（只有一个 name），所以共用同一个 DTO；
 * 校验规则也一致：非空 + ≤50（对齐 {@code uk_name} 的 VARCHAR(50)）。</p>
 */
@Data
public class CategorySaveDTO {

    @NotBlank(message = "请输入分类名称")
    @Size(max = 50, message = "分类名称不能超过 50 个字符")
    private String name;
}
