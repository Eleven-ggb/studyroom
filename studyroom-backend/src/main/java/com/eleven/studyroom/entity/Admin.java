package com.eleven.studyroom.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 管理员表 admin。
 *
 * <p>无逻辑删除列：管理员只有「停用（admin_status=0）」，没有删除接口。</p>
 */
@Data
@TableName("admin")
public class Admin {

    /** 管理员 id */
    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名，全表唯一（uk_username） */
    private String username;

    /** bcrypt 哈希（cost ≥ 12） */
    @JsonIgnore
    private String password;

    /** 姓名 */
    private String name;

    /** 1 启用 / 0 停用；停用后其 token 立即失效（403 + 1005） */
    private Integer adminStatus;

    /** 1 需强制改密（初始账号与全部新增账号）/ 0 正常；为 1 时仅放行改密接口（403 + 1006） */
    private Integer pwdChangeRequired;

    /** 令牌版本号 */
    private Integer tokenVersion;

    /** 创建时间 */
    private LocalDateTime createTime;
}
