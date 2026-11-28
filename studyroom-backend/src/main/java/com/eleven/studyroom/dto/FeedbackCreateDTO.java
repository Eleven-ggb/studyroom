package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 提交反馈请求体（C29）。
 *
 * <p><b>userId 不在 DTO 里：</b>身份取 token 的 uid，杜绝「替别人提反馈」。
 * contact 允许为空 —— 前端默认带出手机号但用户可以清空。</p>
 */
@Data
public class FeedbackCreateDTO {

    @NotBlank(message = "反馈内容不能为空")
    @Size(max = 2000, message = "反馈内容不能超过 2000 字")
    private String content;

    @NotNull(message = "反馈类型不能为空")
    @Min(value = 1, message = "反馈类型只能是 1（系统问题）或 2（环境建议）")
    @Max(value = 2, message = "反馈类型只能是 1（系统问题）或 2（环境建议）")
    private Integer type;

    @Size(max = 100, message = "联系方式不能超过 100 字")
    private String contact;
}
