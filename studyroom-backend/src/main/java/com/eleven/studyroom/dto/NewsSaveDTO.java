package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新建 / 修改资讯请求（契约 B44/B45）。
 *
 * <p>与公告的差别只有 {@code coverImage}（封面 URL，走 C31 上传）。
 * 同样不含 publishStatus —— 发布走 B46 独立接口。</p>
 */
@Data
public class NewsSaveDTO {

    @NotBlank(message = "请输入资讯标题")
    @Size(max = 200, message = "标题不能超过 200 个字符")
    private String title;

    @NotBlank(message = "请输入资讯正文")
    private String content;

    @Size(max = 512, message = "封面 URL 不能超过 512 个字符")
    private String coverImage;
}
