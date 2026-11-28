package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建 / 修改公告请求（契约 B39/B40）。
 *
 * <p>不含 {@code publishStatus}：公告的发布是独立动作（B41），
 * 创建/修改永远是草稿内容编辑。如果允许在正文里顺手把状态置 1，
 * 就会出现「发布时没写 publishTime」的坏数据。</p>
 */
@Data
public class AnnouncementSaveDTO {

    @NotBlank(message = "请输入公告标题")
    @Size(max = 200, message = "标题不能超过 200 个字符")
    private String title;

    @NotBlank(message = "请输入公告正文")
    private String content;
}
