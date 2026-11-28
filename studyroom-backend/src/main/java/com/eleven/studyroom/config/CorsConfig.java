package com.eleven.studyroom.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

/**
 * 跨域（CORS）配置。
 *
 * <p><b>为什么配在这一层，而不是 {@code WebMvcConfig#addCorsMappings}：</b>
 * 真正处理跨域的是 Servlet 过滤器里的 {@code CorsFilter}，它由
 * {@code SecurityConfig#cors(...)} 插到 Spring Security 过滤器链的靠前位置
 * （在鉴权之前）。如果只在 MVC 层配，预检请求要先穿过整条安全链才轮到
 * HandlerMapping 处理跨域，一旦某个路径需要认证就会先被 401 拦掉，
 * 浏览器侧表现为「预检失败、报 CORS 错误」而不是 401，极难排查。
 * 放在 Security 链最前面，预检请求会被直接应答，不进入任何鉴权逻辑。</p>
 *
 * <p><b>覆盖范围：</b>注册的是 {@code /**}，即全部接口 + {@code /uploads/**}
 * 静态图片 + Swagger UI。静态图片虽然是 {@code <img>} 直接引用（不受同源策略约束），
 * 但前端若要把图片画进 canvas、或做 file 下载读取，仍然需要响应头齐全。</p>
 */
@Slf4j
@Configuration
public class CorsConfig {

    @Autowired
    private CorsProperties properties;

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();

        if (properties.isEnabled()) {
            applyOrigins(config);
            config.setAllowedMethods(properties.getAllowedMethods());
            config.setAllowedHeaders(properties.getAllowedHeaders());
            config.setExposedHeaders(properties.getExposedHeaders());
            config.setAllowCredentials(properties.isAllowCredentials());
            config.setMaxAge(properties.getMaxAge());

            log.info("[CORS] 已启用 | origins={} | originPatterns={} | credentials={} | maxAge={}s",
                    properties.getAllowedOrigins(),
                    properties.getAllowedOriginPatterns(),
                    properties.isAllowCredentials(),
                    properties.getMaxAge());
        } else {
            // 不配置任何源 = 全部拒绝，响应里不会出现 Access-Control-Allow-Origin
            log.warn("[CORS] 已禁用（cors.enabled=false），浏览器将拦掉所有跨域请求");
        }

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    /**
     * 装配允许的源。
     *
     * <p>两种写法互斥的坑：{@code allowedOrigins=*} 与
     * {@code allowCredentials=true} 同时存在时，Spring 会在运行期抛
     * {@code IllegalArgumentException}，且异常发生在每次请求构造响应头时，
     * 表现为「所有接口 500」。这里提前把 {@code *} 从精确列表里摘掉，
     * 转成 pattern 形式，避免踩这个坑。</p>
     */
    private void applyOrigins(CorsConfiguration config) {
        List<String> origins = properties.getAllowedOrigins();
        if (!CollectionUtils.isEmpty(origins)) {
            for (String origin : origins) {
                if (!StringUtils.hasText(origin)) {
                    continue;
                }
                String trimmed = origin.trim();
                if ("*".equals(trimmed)) {
                    // 等价写法，但不会与 allowCredentials 冲突
                    config.addAllowedOriginPattern("*");
                } else {
                    config.addAllowedOrigin(trimmed);
                }
            }
        }

        List<String> patterns = properties.getAllowedOriginPatterns();
        if (!CollectionUtils.isEmpty(patterns)) {
            for (String pattern : patterns) {
                if (StringUtils.hasText(pattern)) {
                    config.addAllowedOriginPattern(pattern.trim());
                }
            }
        }

        if (CollectionUtils.isEmpty(config.getAllowedOrigins())
                && CollectionUtils.isEmpty(config.getAllowedOriginPatterns())) {
            log.warn("[CORS] 未配置任何允许的源，所有跨域请求都会被浏览器拦截");
        }
    }
}
