package com.eleven.studyroom.security;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.util.JwtUtil;
import com.eleven.studyroom.config.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * JWT 认证过滤器 —— 整个鉴权链路的入口。
 *
 * <p><b>执行顺序（严格对齐契约 2.5）：</b></p>
 * <ol>
 *   <li>取 {@code Authorization: Bearer <token>}（无 token → 匿名继续，由授权阶段决定 401）；</li>
 *   <li>验签 + 有效期 → 失败 401；</li>
 *   <li>校验令牌类型必须是 access（拒绝拿 refreshToken 当 accessToken 用）→ 失败 401；</li>
 *   <li>校验 aud 与接口所属端一致 → 不符 403 + code=0（跨端调用）；</li>
 *   <li>按 uid / aid 实时查库，校验账号状态（封禁 1003 / 停用 1005 / 强改密 1006）→ 403；</li>
 *   <li><b>最后</b>才比对 tokenVersion → 不符 401；</li>
 *   <li>写入 SecurityContext + {@link UserContext}，放行。</li>
 * </ol>
 *
 * <p><b>为什么失败时不直接写响应、也不抛给 GlobalExceptionHandler：</b>
 * 本过滤器在 MVC 之外，{@code @RestControllerAdvice} 捕获不到。统一做法是把失败信息放进
 * request attribute（{@link AuthFailure}），再交给
 * {@link AuthenticationEntryPointImpl} / {@link AccessDeniedHandlerImpl} 渲染，
 * 保证所有 401/403 的响应体格式与业务码透传只有一处实现。</p>
 *
 * <p><b>为什么这里直接调用 Handler，而不是 throw AccessDeniedException 交给
 * ExceptionTranslationFilter：</b>ExceptionTranslationFilter 对「匿名身份」抛出的
 * AccessDeniedException 会统一转成 401（<code>isAnonymous ? entryPoint : accessDeniedHandler</code>）。
 * 而封禁用户此时尚未建立 Authentication，属于匿名态，直接抛会退化成 401，
 * 丢掉了 1003/1005/1006 这些必须是 403 的业务码。故显式调用对应 Handler。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final JwtProperties jwtProperties;
    private final CustomUserDetailsService customUserDetailsService;
    private final AuthenticationEntryPoint authenticationEntryPoint;
    private final AccessDeniedHandler accessDeniedHandler;

    /**
     * 跳过的请求：CORS 预检 + 上传文件的静态访问（{@code /uploads/**}）。
     *
     * <p><b>{@code /uploads/**} 为什么整条跳过：</b>这些请求由 {@code <img src>} 发出，
     * 浏览器不会携带 Authorization 头。如果在这里按普通接口处理，
     * 一旦前端某次请求顺带带上了过期 token，图片就会变成 401 响应体而不是像素，
     * 页面直接裂图。资源本身是公开的（契约 2.9），跳过过滤器最稳。</p>
     *
     * <p><b>公开接口不再整体跳过：</b>契约里 C22（帖子列表）、C24（帖子详情）、
     * C21（资讯详情）都是「公开但登录后行为不同」—— 要派生 {@code liked}、
     * 浏览记录按 uid 去重。如果直接跳过过滤器，永远拿不到登录身份，
     * {@code liked} 就只能恒为 false。因此公开接口改为「可选认证」：
     * token 有效就建立身份，无效/缺失一律按匿名放行，绝不返回 401/403。</p>
     */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return HttpMethod.OPTIONS.matches(request.getMethod())
                || SecurityPaths.isUploadsResource(request.getRequestURI())
                || SecurityPaths.isApiDoc(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = jwtUtil.resolveToken(request.getHeader(jwtProperties.getHeader()));

        // ---------- 公开接口：可选认证，任何失败都按匿名处理 ----------
        if (SecurityPaths.isPublic(request)) {
            optionalAuthenticate(token, request);
            try {
                filterChain.doFilter(request, response);
            } finally {
                UserContext.clear();
            }
            return;
        }

        if (!StringUtils.hasText(token)) {
            // 未携带 token：不视为错误，继续匿名。
            // 需要登录的接口会在授权阶段被拒 → ExceptionTranslationFilter → EntryPoint → 401；
            // 公开接口则正常放行。
            filterChain.doFilter(request, response);
            return;
        }

        // ---------- 1. 验签 + 有效期 ----------
        Claims claims;
        try {
            claims = jwtUtil.parse(token);
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("[鉴权] token 解析失败: {}", ex.getMessage());
            fail(request, response, AuthFailure.unauthorized("登录状态已失效，请重新登录"));
            return;
        }

        // ---------- 2. 令牌类型 ----------
        if (!JwtUtil.TYPE_ACCESS.equals(JwtUtil.readType(claims))) {
            log.debug("[鉴权] 使用非 accessToken 访问业务接口");
            fail(request, response, AuthFailure.unauthorized("请使用访问令牌"));
            return;
        }

        // ---------- 3. 端隔离（aud） ----------
        String aud = JwtUtil.readAud(claims);
        if (!StringUtils.hasText(aud)) {
            fail(request, response, AuthFailure.unauthorized("登录状态已失效，请重新登录"));
            return;
        }
        if (!SecurityPaths.acceptsAud(request, aud)) {
            log.warn("[鉴权] 跨端调用被拒绝 aud={} path={}", aud, request.getRequestURI());
            fail(request, response, AuthFailure.forbidden("无权限访问"));
            return;
        }

        // ---------- 4. 实时查库 + 账号状态（内含 1003/1005/1006） ----------
        LoginUser loginUser;
        try {
            if (JwtUtil.AUD_ADMIN.equals(aud)) {
                Long aid = JwtUtil.readAid(claims);
                if (aid == null) {
                    fail(request, response, AuthFailure.unauthorized("登录状态已失效，请重新登录"));
                    return;
                }
                // 首登强制改密时，仅放行改密接口
                boolean pwdChangeAllowed = SecurityPaths.isAdminPasswordChangeApi(request.getRequestURI());
                loginUser = customUserDetailsService.loadAdmin(aid, pwdChangeAllowed);
            } else {
                Long uid = JwtUtil.readUid(claims);
                if (uid == null) {
                    fail(request, response, AuthFailure.unauthorized("登录状态已失效，请重新登录"));
                    return;
                }
                loginUser = customUserDetailsService.loadUser(uid);
            }
        } catch (BusinessException ex) {
            // 账号状态异常已在加载器中转换为带业务码的异常，此处原样透传给 Handler
            fail(request, response, AuthFailure.from(ex));
            return;
        }

        // ---------- 5. tokenVersion（状态校验之后，顺序不可调换） ----------
        Integer claimVersion = JwtUtil.readTokenVersion(claims);
        if (claimVersion == null || claimVersion != loginUser.getTokenVersion()) {
            log.info("[鉴权] tokenVersion 不匹配 aud={} id={} claim={} db={}",
                    aud, loginUser.getId(), claimVersion, loginUser.getTokenVersion());
            fail(request, response, AuthFailure.unauthorized("登录状态已失效，请重新登录"));
            return;
        }

        // ---------- 6. 建立上下文 ----------
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
        UserContext.set(loginUser);

        try {
            filterChain.doFilter(request, response);
        } finally {
            // 必须清 ThreadLocal：Tomcat 线程复用，不清会把身份泄漏给后续请求
            UserContext.clear();
        }
    }

    /**
     * 公开接口的可选认证：尽力识别身份，识别不出来就匿名放行。
     *
     * <p><b>为什么所有失败都吞掉：</b>公开接口的语义是「对所有人开放」（契约 2.1）。
     * 如果这里因为 token 过期就回 401，会出现「没登录能看帖子，登录过期了反而看不了」的荒谬现象。
     * 因此只有「验签通过 + access 类型 + aud=c + 用户存在且正常 + 版本匹配」五关全过才建立身份，
     * 任一关不过就安静地当匿名。</p>
     *
     * <p><b>{@code SecurityContextHolder.clearContext()} 不能省：</b>认证失败前可能已经
     * 建立了部分状态（如某个 Bean 里读写过上下文），清一次能保证后续业务代码看到的是干净的匿名态。</p>
     */
    private void optionalAuthenticate(String token, HttpServletRequest request) {
        if (!StringUtils.hasText(token)) {
            return;
        }
        try {
            Claims claims = jwtUtil.parse(token);
            if (!JwtUtil.TYPE_ACCESS.equals(JwtUtil.readType(claims))
                    || !JwtUtil.AUD_USER.equals(JwtUtil.readAud(claims))) {
                // 公开接口只认 C 端 accessToken：拿 refreshToken 或管理员 token 来，一律按匿名
                return;
            }
            Long uid = JwtUtil.readUid(claims);
            if (uid == null) {
                return;
            }
            LoginUser loginUser = customUserDetailsService.loadUser(uid);
            Integer claimVersion = JwtUtil.readTokenVersion(claims);
            if (claimVersion == null || claimVersion != loginUser.getTokenVersion()) {
                log.debug("[鉴权] 公开接口 token 版本过期，按匿名处理 uid={}", uid);
                return;
            }

            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(loginUser, null, loginUser.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
            UserContext.set(loginUser);
        } catch (JwtException | IllegalArgumentException | BusinessException ex) {
            // 过期、伪造、账号被封禁 —— 公开接口一律降级为匿名，不阻断访问
            log.debug("[鉴权] 公开接口 token 不可用，按匿名处理: {}", ex.getMessage());
            SecurityContextHolder.clearContext();
            UserContext.clear();
        }
    }

    /**
     * 统一失败出口：写 attribute → 交对应 Handler 渲染 → 终止链。
     */
    private void fail(HttpServletRequest request, HttpServletResponse response,
                      AuthFailure failure) throws IOException, ServletException {
        request.setAttribute(AuthFailure.ATTR, failure);
        if (failure.status().value() == 401) {
            authenticationEntryPoint.commence(request, response,
                    new InsufficientAuthenticationException(failure.msg()));
        } else {
            accessDeniedHandler.handle(request, response, new AccessDeniedException(failure.msg()));
        }
    }
}
