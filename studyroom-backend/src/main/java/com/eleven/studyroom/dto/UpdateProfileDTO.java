package com.eleven.studyroom.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改个人信息请求（契约 C07）。
 *
 * <p><b>三个字段全部选填</b>，语义是「传了才改，没传保持原值」：</p>
 * <ul>
 *   <li>字段为 {@code null}（未出现在 JSON 中）→ 不更新；</li>
 *   <li>字段为空串 {@code ""} → 视为清空（phone/avatar 落库为 NULL，name 落库为空串）；</li>
 *   <li>{@code username} 不可修改，本 DTO <b>故意不含该字段</b>，前端多传会被 Jackson 直接忽略。</li>
 * </ul>
 *
 * <p>长度上限直接对齐 DDL（name VARCHAR(50)、avatar VARCHAR(512)、phone VARCHAR(11)），
 * 避免超长才在 DB 层抛 1406 变成 500。</p>
 */
@Data
public class UpdateProfileDTO {

    /** 昵称，VARCHAR(50) */
    @Size(max = 50, message = "昵称最多 50 个字符")
    private String name;

    /** 头像 URL，VARCHAR(512) */
    @Size(max = 512, message = "头像地址最多 512 个字符")
    private String avatar;

    /**
     * 手机号，可空；填则必须 11 位。
     * 正则允许空串，使「清空手机号」与「格式错误」能被区分开。
     */
    @Pattern(regexp = "^$|^1\\d{10}$", message = "手机号格式不正确")
    private String phone;
}
