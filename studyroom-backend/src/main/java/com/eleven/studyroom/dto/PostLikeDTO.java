package com.eleven.studyroom.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 点赞请求体（C25）。
 *
 * <p><b>语义是「设置目标状态」而不是 toggle：</b>前端根据当前 liked 取反后明确发 true/false。
 * 如果做成 toggle，重复提交（网络重试、用户连点）会把状态翻回去 —— 幂等无从谈起。</p>
 */
@Data
public class PostLikeDTO {

    @NotNull(message = "liked 不能为空")
    private Boolean liked;
}
