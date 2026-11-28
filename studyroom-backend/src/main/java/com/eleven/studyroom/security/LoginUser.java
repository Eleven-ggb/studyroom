package com.eleven.studyroom.security;

import com.eleven.studyroom.util.JwtUtil;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

/**
 * 登录主体：JWT 解析 + 实时查库后的身份快照。
 *
 * <p>同时作为 Spring Security 的 {@link UserDetails}（放进 SecurityContext）
 * 和 {@link UserContext}（ThreadLocal）的值，保证「框架内」与「业务代码内」拿到的是同一份身份。</p>
 *
 * <p><b>身份来源严格区分：</b>C 端是 {@code uid}，B 端是 {@code aid}，
 * 二者共用 {@link #id} 字段但由 {@link #aud} 标明归属，业务代码必须通过
 * {@code UserContext.getUserId()} / {@code getAdminId()} 取，避免把管理员 id 当用户 id 用。</p>
 */
@Getter
public class LoginUser implements UserDetails {

    /** 用户 id（aud=c）或管理员 id（aud=b） */
    private final Long id;

    /** 端类型：c / b */
    private final String aud;

    /** 库中的令牌版本号（用于校验 JWT 里的 tokenVersion） */
    private final int tokenVersion;

    /** 昵称 / 管理员姓名（审计日志快照用） */
    private final String name;

    /** Spring Security 的用户名，格式 "c:1" / "b:1"，仅用于日志与调试 */
    private final String principal;

    public LoginUser(Long id, String aud, int tokenVersion, String name) {
        this.id = id;
        this.aud = aud;
        this.tokenVersion = tokenVersion;
        this.name = name;
        this.principal = aud + ":" + id;
    }

    /** 是否 B 端（管理员） */
    public boolean isAdmin() {
        return JwtUtil.AUD_ADMIN.equals(aud);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        // C 端 ROLE_USER / B 端 ROLE_ADMIN，配合 SecurityConfig 的 hasRole("ADMIN")
        return isAdmin()
                ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))
                : List.of(new SimpleGrantedAuthority("ROLE_USER"));
    }

    /** JWT 场景不走密码认证，恒为 null（绝不能返回密码哈希） */
    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return principal;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    /** 封禁/停用已在加载阶段拦截并抛出 403 业务码，能走到这里即为可用状态 */
    @Override
    public boolean isEnabled() {
        return true;
    }
}
