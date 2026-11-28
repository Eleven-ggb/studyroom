package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员 VO（契约三章 AdminVO，B05 列表 / B06 新增 / B07 修改共用）。
 *
 * <p><b>为什么不直接返回 Admin 实体：</b>实体带 password（虽已 {@code @JsonIgnore}）
 * 和 tokenVersion。tokenVersion 是鉴权内部状态，泄露给前端属于无意义的信息暴露 ——
 * 万一将来有人把它做成可写字段，等于给了「伪造任意 token 版本」的入口。
 * VO 只保留展示需要的列。</p>
 */
@Data
@JsonInclude(JsonInclude.Include.ALWAYS)
public class AdminVO {

    /** 管理员 id */
    private Long id;

    /** 登录用户名 */
    private String username;

    /** 姓名 */
    private String name;

    /** 1 启用 / 0 停用 */
    private Integer adminStatus;

    /** 1 需强制改密 / 0 正常 */
    private Integer pwdChangeRequired;

    /** 创建时间 */
    private LocalDateTime createTime;
}
