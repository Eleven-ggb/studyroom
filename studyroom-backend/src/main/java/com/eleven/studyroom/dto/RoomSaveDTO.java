package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalTime;

/**
 * 新增 / 修改自习室请求体（契约 B18 / B19 共用）。
 *
 * <p><b>为什么 openTime/closeTime 声明成 {@link LocalTime}</b>：{@code JacksonConfig} 已把
 * LocalTime 的序列化/反序列化统一成 {@code HH:mm}，传 {@code "08:00"} 能直接绑定；
 * 传 {@code "8点"} 这种非法格式会在反序列化阶段失败 → 400 + code=0，符合契约
 * 「openTime ≥ closeTime 等格式问题走 400」。</p>
 *
 * <p><b>跨字段校验（openTime &lt; closeTime）不放在这里</b>：Bean Validation 的类级约束
 * 需要用 {@code @AssertTrue} 造一个伪 getter，报错信息会带上属性名 {@code timeRangeValid}，
 * 前端拿到的是字段级错误、语义不清。放在 Service 里抛 BusinessException 能给出
 * 「开放开始时间必须早于结束时间」这样的明确文案，且同样落到 400。</p>
 */
@Data
public class RoomSaveDTO {

    @NotBlank(message = "自习室名称不能为空")
    @Size(max = 100, message = "自习室名称最多 100 个字符")
    private String name;

    @NotNull(message = "分类不能为空")
    private Long categoryId;

    @NotNull(message = "位置不能为空")
    @Size(max = 200, message = "位置最多 200 个字符")
    private String location;

    @NotNull(message = "开放开始时间不能为空")
    private LocalTime openTime;

    @NotNull(message = "开放结束时间不能为空")
    private LocalTime closeTime;

    @NotNull(message = "介绍不能为空")
    @Size(max = 1000, message = "介绍最多 1000 个字符")
    private String description;

    /** 1 开放 / 0 关闭 */
    @NotNull(message = "状态不能为空")
    @Min(value = 0, message = "状态只能为 0（关闭）或 1（开放）")
    @Max(value = 1, message = "状态只能为 0（关闭）或 1（开放）")
    private Integer roomStatus;

    @Size(max = 512, message = "封面地址最多 512 个字符")
    private String coverImage;
}
