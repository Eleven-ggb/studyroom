package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改 / 启停管理员请求（契约 B07）。
 *
 * <p>两个字段都可选：只改姓名不改状态、或只启停不改姓名都是合法用法。
 * 但「两个都没传」等同于空操作，服务端会按参数错误处理（400），
 * 避免前端误触发一次什么也没改却写了审计的请求。</p>
 */
@Data
public class AdminUpdateDTO {

    @Size(max = 50, message = "姓名不能超过 50 个字符")
    private String name;

    @Min(value = 0, message = "adminStatus 只能为 0（停用）或 1（启用）")
    @Max(value = 1, message = "adminStatus 只能为 0（停用）或 1（启用）")
    private Integer adminStatus;
}
