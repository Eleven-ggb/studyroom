package com.eleven.studyroom.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Web 层配置 —— 目前只做一件事：把上传目录暴露成可直接访问的静态资源。
 *
 * <p><b>为什么必须显式映射：</b>上传的文件写在磁盘任意目录（不是 classpath），
 * Spring Boot 默认的 {@code classpath:/static} 覆盖不到。没有这层映射，
 * 接口返回的 {@code /uploads/2026/11/uuid.png} 会命中
 * {@code NoResourceFoundException} → 404，前端 img 全部裂图。</p>
 *
 * <p><b>为什么用 {@code Path.toUri()} 而不是手拼 {@code file:} 前缀：</b>
 * Windows 绝对路径 {@code D:\...} 手拼会得到 {@code file:D:\...}，
 * 反斜杠与盘符冒号都会让 URL 解析出错；{@code toUri()} 产出的是
 * {@code file:///D:/.../} 这种规范形式，跨平台都不会踩坑。</p>
 *
 * <p>目录在启动时就创建好，避免首次上传才发现路径不可写。</p>
 */
@Slf4j
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Autowired
    private FileUploadProperties properties;

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path root = Paths.get(properties.getDir()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException ex) {
            // 目录不可写属于部署配置问题，启动即失败比运行期上传报错更好排查
            throw new IllegalStateException("上传目录创建失败：" + root, ex);
        }

        String prefix = properties.getUrlPrefix();
        if (!prefix.startsWith("/")) {
            prefix = "/" + prefix;
        }
        while (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }

        String location = root.toUri().toString();
        if (!location.endsWith("/")) {
            location = location + "/";
        }

        registry.addResourceHandler(prefix + "/**")
                .addResourceLocations(location)
                // 文件名带 UUID，内容永不变更，可以放心让浏览器缓存 1 小时
                .setCachePeriod(3600);

        log.info("[静态资源] {} -> {}", prefix + "/**", location);
    }
}
