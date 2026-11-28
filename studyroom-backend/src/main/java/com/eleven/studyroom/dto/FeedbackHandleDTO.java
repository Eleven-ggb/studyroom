package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 处理反馈请求（契约 B33）。
 *
 * <p>{@code handleStatus} 只允许 1（已处理）：本接口的语义就是「处理并回复」，
 * 允许传 0 等于提供了「撤回处理」的能力，而契约没有这个动作，界面上也没有入口。
 * 真要回退，属于数据订正，不该走业务接口。</p>
 */
@Data
public class FeedbackHandleDTO {

    @NotNull(message = "handleStatus 不能为空")
    @Min(value = 1, message = "handleStatus 只能为 1（已处理）")
    @Max(value = 1, message = "handleStatus 只能为 1（已处理）")
    private Integer handleStatus;

    @NotBlank(message = "请填写处理回复")
    @Size(max = 2000, message = "处理回复不能超过 2000 个字符")
    private String reply;
}
