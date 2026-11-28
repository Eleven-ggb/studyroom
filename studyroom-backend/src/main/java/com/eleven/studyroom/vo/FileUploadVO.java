package com.eleven.studyroom.vo;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 文件上传结果（C31 响应）。
 *
 * <p>字段严格对齐契约 2.9 / C31 的 data：只有 {@code url} 与 {@code thumbnailUrl}。
 * 两个 URL 都是<b>完整可访问地址</b>（含协议 + host + 端口），前端可直接放进 img src。</p>
 *
 * <p>{@code thumbnailUrl} 指向的缩略图与主图在同一次请求内同步生成完毕，
 * 接口返回时即可访问，不存在「先拿到 URL、稍后才生成」的时间窗。</p>
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.ALWAYS)
public class FileUploadVO {

    /** 原图可访问 URL */
    private String url;

    /** 缩略图可访问 URL（文件名追加 _thumb） */
    private String thumbnailUrl;
}
