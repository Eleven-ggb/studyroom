package com.eleven.studyroom.service;

import com.eleven.studyroom.vo.FileUploadVO;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传（契约 2.9 / C31，双端通用）。
 */
public interface FileService {

    /**
     * 上传一张图片并同步生成缩略图。
     *
     * <p>校验口径：扩展名（jpg/jpeg/png）+ magic number 二次校验、且两者必须一致；
     * 单文件 ≤ 5MB。任一不满足抛 400 + code=0。</p>
     *
     * @param file    上传文件，不能为空
     * @param baseUrl 当前请求的协议 + host + 端口（如 {@code http://localhost:8080}），
     *                用于拼出前端可直接访问的完整 URL
     * @return 原图 URL + 缩略图 URL，返回时两个文件均已落盘
     */
    FileUploadVO upload(MultipartFile file, String baseUrl);
}
