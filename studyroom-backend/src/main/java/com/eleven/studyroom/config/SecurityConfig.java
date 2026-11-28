package com.eleven.studyroom.config;

import com.eleven.studyroom.security.AccessDeniedHandlerImpl;
import com.eleven.studyroom.security.AuthenticationEntryPointImpl;
import com.eleven.studyroom.security.JwtAuthenticationFilter;
import com.eleven.studyroom.security.SecurityPaths;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.web.cors.CorsConfigurationSource;

/**
 * Spring Security 配置 —— 无状态 JWT 鉴权的骨架。
 *
 * <p><b>过滤器顺序（关键）：</b>{@code JwtAuthenticationFilter} 通过
 * {@code addFilterBefore(..., AuthorizationFilter.class)} 插在
 * {@code ExceptionTranslationFilter} 之后、{@code AuthorizationFilter} 之前。原因：</p>
 * <ul>
 *   <li>在 AuthorizationFilter 之前 → 先建立认证上下文，授权判断才拿得到身份；</li>
 *   <li>在 ExceptionTranslationFilter 之内 → 授权阶段抛出的 AccessDeniedException
 *       仍能被它翻译成 401（匿名）/ 403（已认证）。</li>
 * </ul>
 *
 * <p><b>授权规则（顺序即优先级）：</b></p>
 * <ol>
 *   <li>CORS 预检放行；</li>
 *   <li>公开接口（注册/登录/续期/字典/自习室列表与详情等，见 {@link SecurityPaths}）放行；</li>
 *   <li>{@code /api/admin/**} 需要 ROLE_ADMIN（即 aud=b）；</li>
 *   <li>其余全部需要登录。</li>
 * </ol>
 *
 * <p>端隔离（aud）放在过滤器里做，比这一层更早也更准：本层只能判断角色，
 * 判断不了「这个 token 是哪一端签发的」。</p>
 */
@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final AuthenticationEntryPointImpl authenticationEntryPoint;
    private final AccessDeniedHandlerImpl accessDeniedHandler;

    /**
     * 跨域规则来源，见 {@link CorsConfig}。
     * 显式注入而不是 {@code Customizer.withDefaults()}：后者依赖
     * 「容器里恰好只有一个 CorsConfigurationSource」这个隐式约定，
     * 将来引入别的 CORS bean（如网关客户端）时会静默失效。
     */
    private final CorsConfigurationSource corsConfigurationSource;

    /**
     * 密码编码器：BCrypt，cost = 12（契约 2.5：bcrypt cost ≥ 12）。
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 前后端分离 + token 鉴权，无 Cookie 会话，不需要 CSRF token
                .csrf(AbstractHttpConfigurer::disable)
                // 无状态：不创建也不使用 HttpSession
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // 跨域：CorsFilter 被插到安全链最前面，预检请求在鉴权之前就被应答，
                // 不会出现「预检被 401 拦掉、浏览器只报 CORS 错误」的经典坑
                .cors(cors -> cors.configurationSource(corsConfigurationSource))
                .authorizeHttpRequests(auth -> auth
                        // 1) CORS 预检
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        // 1.1) 上传文件的静态访问：图片由 <img src> 直接请求，不带 token（契约 2.9）
                        .requestMatchers(SecurityPaths.UPLOADS_PREFIX + "/**").permitAll()
                        // 1.2) 接口文档：Swagger UI 与 OpenAPI JSON 供联调使用，不参与鉴权
                        .requestMatchers(SecurityPaths.DOC_PATHS).permitAll()
                        // 2) 公开接口（区分 HTTP 方法，见 SecurityPaths）
                        .requestMatchers(SecurityPaths.PUBLIC_MATCHERS).permitAll()
                        // 3) B 端接口：过滤器已拦掉 aud=c，这里再兜一层角色校验
                        .requestMatchers(SecurityPaths.ADMIN_PREFIX + "/**").hasRole("ADMIN")
                        // 4) 其余（/api/users/profile、/api/files/upload、/api/reservations/** 等）必须登录
                        .anyRequest().authenticated())
                // 401 / 403 统一出口（过滤器把业务码通过 request attribute 传进来）
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                // JWT 过滤器位置：ExceptionTranslationFilter 之后、AuthorizationFilter 之前
                .addFilterBefore(jwtAuthenticationFilter, AuthorizationFilter.class);

        return http.build();
    }
}
