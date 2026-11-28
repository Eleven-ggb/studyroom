package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 用户信息 VO（契约三章 UserVO）。
 *
 * <p>字段严格限定为 id/username/name/phone/avatar/accountStatus/createTime，
 * <b>绝不包含 password、tokenVersion</b>。</p>
 *
 * <p>{@code @JsonInclude(ALWAYS)}：抵消全局 {@code non_null}。phone/avatar 未填时
 * 字段仍以 {@code null} 出现（而不是整个消失），前端「资料完整度」这类判断
 * 才能稳定地按字段取值。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class UserVO {

    private Long id;

    private String username;

    private String name;

    private String phone;

    private String avatar;

    /** 1 正常 / 0 封禁 */
    private Integer accountStatus;

    private LocalDateTime createTime;
}
