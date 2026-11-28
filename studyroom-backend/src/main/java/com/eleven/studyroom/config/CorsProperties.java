package com.eleven.studyroom.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 跨域配置项（application.yml 的 {@code cors.*}）。
 *
 * <p><b>为什么用 originPatterns 而不是 origins：</b>前端本地起服务的端口不固定
 * （Vite 5173 被占会自动跳 5174，手机真机预览还要用局域网 IP），
 * 用固定白名单每次都要改代码。{@code CorsConfiguration#setAllowedOriginPatterns}
 * 支持 {@code http://localhost:[*]} 这种「端口通配」写法，既能覆盖任意本地端口，
 * 又不像 {@code *} 那样把生产域名也一并放开。</p>
 *
 * <p><b>为什么 allowCredentials 默认 false：</b>本项目鉴权走
 * {@code Authorization: Bearer xxx} 请求头，不依赖 Cookie / Session。
 * 关掉 credentials 后，浏览器不会带上凭据，跨域面更小；
 * 且此时允许用 {@code *} 通配而不会触发 Spring 的
 * 「allowedOrigins=* 与 allowCredentials=true 不可共存」异常。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "cors")
public class CorsProperties {

    /** 总开关，false 时等于关闭所有跨域（浏览器会拦掉一切非同源请求） */
    private boolean enabled = true;

    /**
     * 精确匹配的源，例如 {@code https://admin.example.com}。
     * 生产环境应在这里写死域名，不要用通配。
     */
    private List<String> allowedOrigins = new ArrayList<>();

    /**
     * 通配模式的源。默认覆盖本机任意端口 + 局域网 192.168.x.x（手机/平板真机预览）。
     * 语法：{@code *} 匹配任意字符，{@code [*]} 匹配任意端口。
     */
    private List<String> allowedOriginPatterns = new ArrayList<>(Arrays.asList(
            "http://localhost:[*]",
            "http://127.0.0.1:[*]",
            "http://192.168.*:[*]"));

    /** 允许的请求方法；预检请求里的 Access-Control-Request-Method 必须命中这里 */
    private List<String> allowedMethods = new ArrayList<>(Arrays.asList(
            "GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS"));

    /**
     * 允许的请求头。{@code *} 表示回显浏览器请求的头名，
     * 这样新增自定义头（如 X-Trace-Id）不用改配置。
     */
    private List<String> allowedHeaders = new ArrayList<>(Arrays.asList("*"));

    /**
     * 允许前端 JS 读取的响应头。默认只暴露跨域下语法上「可见」的安全头，
     * Content-Disposition 用于前端识别导出文件的文件名。
     */
    private List<String> exposedHeaders = new ArrayList<>(Arrays.asList("Content-Disposition"));

    /** 是否允许携带 Cookie / HTTP 认证信息（本项目不依赖，默认关闭） */
    private boolean allowCredentials = false;

    /** 预检结果缓存秒数（浏览器在该时间内不再重复发 OPTIONS） */
    private long maxAge = 3600L;
}
