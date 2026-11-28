package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增 / 修改轮播图请求（契约 B35/B36）。
 *
 * <p>{@code sort} 可空：新增时若未传，由服务端取「当前最大值 + 1」排到末尾 ——
 * 契约要求「默认升序末位」。若交给 DB 默认值 0，新图会插到所有已有图前面，
 * 运营每次加图都得手动调顺序。</p>
 */
@Data
public class BannerSaveDTO {

    @NotBlank(message = "请上传轮播图片")
    @Size(max = 512, message = "图片 URL 不能超过 512 个字符")
    private String imageUrl;

    @Size(max = 512, message = "跳转链接不能超过 512 个字符")
    private String linkUrl;

    @Min(value = 0, message = "排序值不能为负数")
    private Integer sort;
}
