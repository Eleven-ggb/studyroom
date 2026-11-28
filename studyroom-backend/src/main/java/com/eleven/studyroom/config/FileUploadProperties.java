package com.eleven.studyroom.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 文件上传配置项（application.yml 的 {@code file.upload.*}）。
 *
 * <p><b>目录口径（契约 2.9）：</b>URL 固定为 {@code /uploads/{yyyy}/{MM}/{uuid}.{ext}}，
 * 物理文件落在 {@link #dir} 下的 {@code {yyyy}/{MM}/} 子目录里。
 * 两者是「URL 前缀 → 物理目录」的映射关系，由 WebMvcConfig 建立。</p>
 *
 * <p>{@link #dir} 支持相对路径，相对的是<b>进程工作目录</b>（IDEA 下通常为模块根目录，
 * jar 部署时为 jar 所在目录）。启动日志会打印解析后的绝对路径，排查时以日志为准。</p>
 */
@Data
@Component
@ConfigurationProperties(prefix = "file.upload")
public class FileUploadProperties {

    /** 物理存储根目录 */
    private String dir = "./uploads";

    /** 对外访问前缀，WebMvcConfig 把它映射到 {@link #dir} */
    private String urlPrefix = "/uploads";

    /** 单文件大小上限（字节），契约 2.9 规定 5MB */
    private long maxSize = 5 * 1024 * 1024L;

    /** 缩略图最长边（像素），等比缩放，不放大原图 */
    private int thumbnailSize = 400;
}
