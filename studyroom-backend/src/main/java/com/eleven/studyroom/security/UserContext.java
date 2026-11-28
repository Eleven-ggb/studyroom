package com.eleven.studyroom.security;

import com.eleven.studyroom.exception.BusinessException;

/**
 * 当前请求的登录上下文（ThreadLocal）。
 *
 * <p>由 {@code JwtAuthenticationFilter} 在鉴权成功后写入、请求结束时清除；
 * 业务层通过本类取当前身份，<b>禁止从请求参数取 userId</b>（契约 2.5：身份一律取自 token）。</p>
 *
 * <p><b>内存泄漏防护：</b>Tomcat 线程池复用线程，若不清除会把上一个请求的身份带给下一个请求
 * （越权事故）。清除动作放在 Filter 的 finally 里，见 {@code JwtAuthenticationFilter}。</p>
 */
public final class UserContext {

    private static final ThreadLocal<LoginUser> HOLDER = new ThreadLocal<>();

    private UserContext() {
    }

    public static void set(LoginUser loginUser) {
        HOLDER.set(loginUser);
    }

    public static LoginUser get() {
        return HOLDER.get();
    }

    /**
     * 取当前身份，未登录直接抛 401。
     *
     * <p>正常情况下过滤器已经拦住未认证请求，走到这里还为空说明是代码路径问题
     * （比如异步线程、定时任务里误用），此时抛 401 比返回 null 更安全。</p>
     */
    public static LoginUser require() {
        LoginUser loginUser = HOLDER.get();
        if (loginUser == null) {
            throw BusinessException.unauthorized("登录状态已失效，请重新登录");
        }
        return loginUser;
    }

    /** 当前 C 端用户 id */
    public static Long getUserId() {
        return require().getId();
    }

    /**
     * 当前 C 端用户 id，未登录返回 {@code null}。
     *
     * <p>专供「公开但登录后行为不同」的接口：C22 帖子列表要派生 {@code liked}、
     * C24 详情要算 {@code liked}、C21 资讯详情的浏览记录要按 uid 去重。
     * 这些接口不登录也能访问，所以不能用 {@link #getUserId()} 的 401 口径。</p>
     *
     * <p><b>为什么管理员身份也返回 null：</b>这些是 C 端语义（点赞、浏览去重），
     * 管理员 token 调过来只应看到匿名视角，不能把 admin id 当成用户 id 写进 post_like。</p>
     */
    public static Long getUserIdOrNull() {
        LoginUser loginUser = HOLDER.get();
        return (loginUser == null || loginUser.isAdmin()) ? null : loginUser.getId();
    }

    /** 当前 B 端管理员 id */
    public static Long getAdminId() {
        return require().getId();
    }

    public static void clear() {
        HOLDER.remove();
    }
}
