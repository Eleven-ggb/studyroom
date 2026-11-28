package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 封禁 / 解封请求（契约 B04）：{@code { "accountStatus": 0 }}。
 */
@Data
public class UpdateUserStatusRequest {

    /** 0 封禁 / 1 解封 */
    @NotNull(message = "accountStatus 不能为空")
    @Min(value = 0, message = "accountStatus 只能为 0（封禁）或 1（解封）")
    @Max(value = 1, message = "accountStatus 只能为 0（封禁）或 1（解封）")
    private Integer accountStatus;
}
