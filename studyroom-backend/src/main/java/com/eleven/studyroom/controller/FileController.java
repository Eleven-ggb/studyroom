package com.eleven.studyroom.controller;

import com.eleven.studyroom.common.Result;
import com.eleven.studyroom.service.FileService;
import com.eleven.studyroom.vo.FileUploadVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * 文件接口（契约 C31）—— 双端通用，C 端与 B 端 token 均可调用。
 *
 * <p>Controller 只做三件事：收文件、算出本次请求的 baseUrl、把结果包成统一响应体。
 * 校验、落盘、缩略图全部在 {@link FileService} 内完成。</p>
 *
 * <p><b>为什么必须写 {@code consumes = MULTIPART_FORM_DATA_VALUE}：</b>
 * springdoc 生成 OpenAPI 时，若 {@code @PostMapping} 没声明 consumes，
 * 会回退到全局默认值 {@code application/json}，于是文档里的 requestBody 变成
 * 「application/json + 一个 type=string/format=binary 的字段」。
 * Swagger UI 拿到这种描述只会渲染一个 JSON 编辑框，<b>不会出现「选择文件」按钮</b>，
 * 联调时根本传不了文件。声明 consumes 后，requestBody 才会是
 * {@code multipart/form-data}，UI 才切换成文件选择控件。</p>
 *
 * <p><b>为什么用 {@code @RequestPart} 而不是 {@code @RequestParam}：</b>
 * 两者对 {@link MultipartFile} 都能取值，但 {@code @RequestPart} 明确表达
 * 「这是一个 multipart 分段」，springdoc 据此稳定识别为文件字段，
 * 也不会把参数错误地登记成 query 参数；同时对「非 multipart 请求」给出更明确的 400。</p>
 */
@RestController
@RequestMapping("/api/files")
@Tag(name = "文件", description = "图片上传（双端通用）")
public class FileController {

    @Autowired
    private FileService fileService;

    /**
     * POST /api/files/upload —— 上传图片并同步生成缩略图。
     *
     * <p>返回的 url / thumbnailUrl 由 {@code 当前协议 + host + 端口} 拼成，
     * 前端不配代理也能直接打开；服务部署在 Nginx 之后时，
     * 需开启 {@code server.forward-headers-strategy=framework} 才能拿到真实域名。</p>
     */
    @Operation(
            summary = "上传图片（jpg / png，≤5MB，同步生成缩略图）",
            description = """
                    双端通用：C 端 token 与 B 端 token 均可调用，需登录。
                    表单字段名固定为 file；仅支持 jpg/jpeg/png，且会校验文件头（magic number），
                    改后缀的伪装文件会被拒绝。单文件不超过 5MB。
                    成功返回原图 url 与缩略图 thumbnailUrl（均已生成、可直接访问）。
                    """)
    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<FileUploadVO> upload(@RequestPart("file") MultipartFile file) {
        String baseUrl = ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        return Result.success(fileService.upload(file, baseUrl));
    }
}
