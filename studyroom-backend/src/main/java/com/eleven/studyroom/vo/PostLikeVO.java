package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

/**
 * 点赞结果（C25 响应）。
 *
 * <p>返回「服务端确认后的状态 + 当时的计数」，前端直接用来刷新按钮与数字，
 * 不需要再拉一次详情。重复提交同一状态时，这里的 likeCount 不会变。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class PostLikeVO {

    /** 服务端确认后的点赞状态 */
    private Boolean liked;

    /** 该帖当前点赞数 */
    private Integer likeCount;
}
