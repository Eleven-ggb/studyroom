package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户表 user。
 *
 * <p>注意：本表<b>没有</b> is_deleted 列（用户不做删除，封禁用 account_status=0），
 * 也没有乐观锁 version 列；{@code tokenVersion} 是 JWT 吊销版本号，不要与乐观锁混用。</p>
 */
@Data
@TableName("user")
public class User {

    /** 用户 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名，3-20 字符，全表唯一（uk_username） */
    private String username;

    /**
     * bcrypt 哈希（cost ≥ 12，长度 60）。
     * 加 @JsonIgnore 是兜底：万一有人直接把实体透出给前端，密码哈希也不会泄漏。
     */
    @JsonIgnore
    private String password;

    /** 昵称 */
    private String name;

    /** 手机号，可空，11 位 */
    private String phone;

    /** 头像 URL，可空 */
    private String avatar;

    /** 1 正常 / 0 封禁（封禁时级联取消待使用预约） */
    private Integer accountStatus;

    /** 令牌版本号：改密 / 登出 / refresh 续期时递增，用于 JWT 全端失效 */
    private Integer tokenVersion;

    /** 注册时间（DB 默认 CURRENT_TIMESTAMP） */
    private LocalDateTime createTime;
}
