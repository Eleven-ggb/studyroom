package com.eleven.studyroom.security;

import com.eleven.studyroom.util.JwtUtil;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

/**
 * 访问控制规则集中定义处 —— SecurityConfig 与 JwtAuthenticationFilter 共用同一份清单，避免两处漂移。
 *
 * <p><b>路径口径（契约 1.1）：</b>C 端前缀 {@code /api}，B 端前缀 {@code /api/admin}。</p>
 *
 * <p><b>公开接口清单（契约 2.1）：</b>未列出的接口一律需携带对应端 token。
 * 公开接口按契约「对所有人开放，不解析 token 查状态」，因此过滤器对它们直接跳过。</p>
 *
 * <p><b>端隔离（契约 2.5）：</b>先校验 aud 与接口所属端一致，不符返回 403 + code=0；
 * 唯一例外是 {@code POST /api/files/upload}，同时接受 aud=c 与 aud=b。</p>
 */
public final class SecurityPaths {

    /** C 端前缀 */
    public static final String API_PREFIX = "/api";
    /** B 端前缀 */
    public static final String ADMIN_PREFIX = "/api/admin";
    /** 首登强制改密时唯一放行的接口（契约 B02） */
    public static final String ADMIN_CHANGE_PASSWORD = "/api/admin/change-password";
    /** 双端均可调用的唯一接口（契约 C31） */
    public static final String FILE_UPLOAD = "/api/files/upload";
    /** 上传文件的公开访问前缀（契约 2.9：公开 URL 公开可访问，不带 token） */
    public static final String UPLOADS_PREFIX = "/uploads";

    /**
     * Swagger UI / OpenAPI 文档路径。
     *
     * <p>这些资源由 springdoc 以静态资源形式提供，既不在 /api 下，也不该要求 token；
     * 否则打开文档页会被 401 拦在门外，联调第一步就走不通。</p>
     */
    public static final String[] DOC_PATHS = {
            "/swagger-ui.html",
            "/swagger-ui/**",
            "/v3/api-docs",
            "/v3/api-docs/**",
            "/v3/api-docs.yaml",
            "/swagger-resources/**",
            "/webjars/**",
            "/favicon.ico"
    };

    private SecurityPaths() {
    }

    /**
     * 公开接口匹配器。SecurityConfig 用它 permitAll，过滤器用它跳过鉴权。
     *
     * <p>注意这里必须区分 HTTP 方法：{@code GET /api/posts} 公开，
     * 但 {@code POST /api/posts} 需要登录，不能只按路径放行。</p>
     */
    public static final RequestMatcher[] PUBLIC_MATCHERS = {
            // ---------- C 端账户：注册、登录、续期 ----------
            new AntPathRequestMatcher("/api/users/register", HttpMethod.POST.name()),
            new AntPathRequestMatcher("/api/users/login", HttpMethod.POST.name()),
            new AntPathRequestMatcher("/api/users/refresh", HttpMethod.POST.name()),
            // ---------- B 端登录 ----------
            new AntPathRequestMatcher("/api/admin/login", HttpMethod.POST.name()),
            // ---------- 门户字典（非分页） ----------
            new AntPathRequestMatcher("/api/banners", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/time-slots", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/room-categories", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/post-categories", HttpMethod.GET.name()),
            // ---------- 自习室列表 / 详情 / 座位图 ----------
            new AntPathRequestMatcher("/api/rooms", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/rooms/*", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/rooms/*/seats", HttpMethod.GET.name()),
            // ---------- 公告 / 资讯（列表 + 详情） ----------
            new AntPathRequestMatcher("/api/announcements", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/announcements/*", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/news", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/news/*", HttpMethod.GET.name()),
            // ---------- 帖子流（列表 + 详情 + 评论列表） ----------
            new AntPathRequestMatcher("/api/posts", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/posts/*", HttpMethod.GET.name()),
            new AntPathRequestMatcher("/api/posts/*/comments", HttpMethod.GET.name())
    };

    /** 是否公开接口 */
    public static boolean isPublic(HttpServletRequest request) {
        for (RequestMatcher matcher : PUBLIC_MATCHERS) {
            if (matcher.matches(request)) {
                return true;
            }
        }
        return false;
    }

    /** 是否 B 端接口（/api/admin/**） */
    public static boolean isAdminApi(String path) {
        return path.equals(ADMIN_PREFIX) || path.startsWith(ADMIN_PREFIX + "/");
    }

    /** 是否文件上传（双端共用） */
    public static boolean isFileUploadApi(String path) {
        return path.startsWith(FILE_UPLOAD);
    }

    /**
     * 是否上传文件的静态访问路径（{@code /uploads/**}）。
     *
     * <p>这类请求来自 {@code <img src>}，浏览器不会带 Authorization 头，
     * 因此既不能走鉴权过滤器，也不能被授权规则拦下，必须公开放行。</p>
     */
    public static boolean isUploadsResource(String path) {
        return path != null && (path.equals(UPLOADS_PREFIX) || path.startsWith(UPLOADS_PREFIX + "/"));
    }

    /** 是否接口文档资源（Swagger UI / OpenAPI JSON），见 {@link #DOC_PATHS} */
    public static boolean isApiDoc(String path) {
        if (path == null) {
            return false;
        }
        if (path.equals("/swagger-ui.html") || path.equals("/v3/api-docs") || path.equals("/v3/api-docs.yaml")
                || path.equals("/favicon.ico")) {
            return true;
        }
        return path.startsWith("/swagger-ui/") || path.startsWith("/v3/api-docs/")
                || path.startsWith("/swagger-resources/") || path.startsWith("/webjars/");
    }

    /** 是否管理员改密接口（首登强改密时唯一放行） */
    public static boolean isAdminPasswordChangeApi(String path) {
        return ADMIN_CHANGE_PASSWORD.equals(path);
    }

    /**
     * 校验 token 的 aud 与接口所属端是否一致。
     *
     * @param request 当前请求（用路径判定所属端）
     * @param aud     token 中的端类型
     * @return true 允许通过；false 跨端调用（应返回 403 + code=0）
     */
    public static boolean acceptsAud(HttpServletRequest request, String aud) {
        String path = request.getRequestURI();
        // 唯一例外：文件上传双端均可
        if (isFileUploadApi(path)) {
            return JwtUtil.AUD_USER.equals(aud) || JwtUtil.AUD_ADMIN.equals(aud);
        }
        if (isAdminApi(path)) {
            return JwtUtil.AUD_ADMIN.equals(aud);
        }
        return JwtUtil.AUD_USER.equals(aud);
    }
}
