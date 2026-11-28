package com.eleven.studyroom.service.impl;

import com.eleven.studyroom.common.BizCode;
import com.eleven.studyroom.config.FileUploadProperties;
import com.eleven.studyroom.exception.BusinessException;
import com.eleven.studyroom.service.FileService;
import com.eleven.studyroom.vo.FileUploadVO;
import lombok.extern.slf4j.Slf4j;
import net.coobird.thumbnailator.Thumbnails;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 文件上传实现（契约 2.9 / C31）。
 *
 * <p><b>校验为什么必须做两遍：</b>只看扩展名，把 {@code shell.txt} 改名成 {@code shell.png}
 * 就能过；只看 magic number，则 {@code a.png} 里塞一张 jpg 也能过，
 * 后续按扩展名返回的 Content-Type 与真实内容不符。所以两步都要做，<b>并且要求两者指向同一类型</b>。</p>
 *
 * <p><b>落盘顺序：</b>先写原图，再同步生成缩略图，最后才拼 URL 返回。
 * 契约要求「返回时 thumbnailUrl 已可访问」，因此缩略图生成失败必须视为整次上传失败，
 * 并回滚已写入的原图 —— 否则会留下一个前端永远拿不到缩略图的孤儿文件。</p>
 *
 * <p><b>文件名：</b>客户端文件名完全不可信（可能带路径、可能含中文/控制字符），
 * 只用它取扩展名；实际文件名由 UUID 生成，天然规避路径穿越与同名覆盖。</p>
 */
@Slf4j
@Service
public class FileServiceImpl implements FileService {

    /** 允许的扩展名（小写），jpeg 与 jpg 等价 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("jpg", "jpeg", "png");

    /** PNG 文件头：89 50 4E 47 0D 0A 1A 0A */
    private static final byte[] PNG_MAGIC = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    /** JPEG 文件头：FF D8 FF（SOI + 首个段标记） */
    private static final byte[] JPEG_MAGIC = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};

    /** 缩略图文件名后缀，插在扩展名之前：uuid_thumb.png */
    private static final String THUMB_SUFFIX = "_thumb";

    /** 日期分目录格式：/uploads/{yyyy}/{MM}/ */
    private static final DateTimeFormatter DATE_DIR = DateTimeFormatter.ofPattern("yyyy/MM");

    /** 目录按东八区切分，避免服务器时区不同导致跨月文件落在不同目录 */
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    @Autowired
    private FileUploadProperties properties;

    @Override
    public FileUploadVO upload(MultipartFile file, String baseUrl) {
        String ext = validate(file);

        String datePath = LocalDate.now(ZONE).format(DATE_DIR);
        String uuid = UUID.randomUUID().toString().replace("-", "");
        String fileName = uuid + "." + ext;
        String thumbName = uuid + THUMB_SUFFIX + "." + ext;

        Path targetDir = resolveBaseDir().resolve(datePath);
        Path originalPath = targetDir.resolve(fileName);
        Path thumbPath = targetDir.resolve(thumbName);

        try {
            Files.createDirectories(targetDir);
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, originalPath, StandardCopyOption.REPLACE_EXISTING);
            }
            createThumbnail(originalPath, thumbPath, ext);
        } catch (IOException ex) {
            deleteQuietly(originalPath);
            deleteQuietly(thumbPath);
            log.error("[文件上传] 落盘失败 dir={}", targetDir, ex);
            throw new BusinessException(BizCode.FAIL.getCode(), "文件保存失败，请稍后重试",
                    HttpStatus.INTERNAL_SERVER_ERROR);
        } catch (RuntimeException ex) {
            // 缩略图阶段抛出的 400（图片损坏等）也要清掉已写入的原图
            deleteQuietly(originalPath);
            deleteQuietly(thumbPath);
            throw ex;
        }

        String relativePath = datePath + "/" + fileName;
        String thumbRelativePath = datePath + "/" + thumbName;
        log.info("[文件上传] {} ({} bytes) -> {}/{}", file.getOriginalFilename(), file.getSize(),
                properties.getUrlPrefix(), relativePath);

        return new FileUploadVO(
                buildUrl(baseUrl, relativePath),
                buildUrl(baseUrl, thumbRelativePath));
    }

    // ==================== 校验 ====================

    /**
     * 三步校验，全部通过后返回归一化扩展名（jpg / png）。
     *
     * @return 落盘使用的扩展名
     */
    private String validate(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw badRequest("请选择要上传的图片");
        }

        long maxSize = properties.getMaxSize();
        if (file.getSize() > maxSize) {
            throw badRequest("图片大小不能超过 " + (maxSize / 1024 / 1024) + "MB");
        }

        String originalName = file.getOriginalFilename();
        String ext = extractExtension(originalName);
        if (!StringUtils.hasText(ext) || !ALLOWED_EXTENSIONS.contains(ext)) {
            throw badRequest("仅支持 jpg/png 格式的图片");
        }

        // 扩展名声明的类型（jpeg 归一化为 jpg）
        String declaredType = "png".equals(ext) ? "png" : "jpg";
        // 文件头实际类型
        String actualType = detectType(readHead(file));
        if (actualType == null) {
            throw badRequest("文件内容不是合法的 jpg/png 图片");
        }
        if (!declaredType.equals(actualType)) {
            throw badRequest("文件扩展名与内容不一致");
        }
        return declaredType;
    }

    /**
     * 取扩展名：小写、不含点。客户端可能传 {@code C:\fakepath\a.PNG} 这类全路径，
     * 因此先截掉目录部分再取最后一个点之后的内容。
     */
    private static String extractExtension(String originalName) {
        if (!StringUtils.hasText(originalName)) {
            return null;
        }
        String name = originalName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0 || dot == name.length() - 1) {
            return null;
        }
        return name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 读文件头 8 字节（不足 8 字节按实际长度返回，交由类型判定判负） */
    private static byte[] readHead(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(PNG_MAGIC.length);
        } catch (IOException ex) {
            throw badRequest("文件读取失败，请重新上传");
        }
    }

    /** 按 magic number 判定真实类型：png / jpg / null（非法） */
    private static String detectType(byte[] head) {
        if (startsWith(head, PNG_MAGIC)) {
            return "png";
        }
        if (startsWith(head, JPEG_MAGIC)) {
            return "jpg";
        }
        return null;
    }

    private static boolean startsWith(byte[] data, byte[] prefix) {
        if (data == null || data.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    // ==================== 缩略图 ====================

    /**
     * 同步生成缩略图，方法返回时文件已存在。
     *
     * <p>不放大原图：原图本身小于阈值时直接复制一份（重编码只会掉画质）。
     * 走 ImageIO 先解码一次，同时也拦住了「文件头正确但内容损坏」的图片。</p>
     */
    private void createThumbnail(Path originalPath, Path thumbPath, String ext) throws IOException {
        BufferedImage source = ImageIO.read(originalPath.toFile());
        if (source == null) {
            throw badRequest("图片已损坏或格式不受支持");
        }

        int max = properties.getThumbnailSize();
        if (source.getWidth() <= max && source.getHeight() <= max) {
            Files.copy(originalPath, thumbPath, StandardCopyOption.REPLACE_EXISTING);
            return;
        }

        Thumbnails.of(source)
                .size(max, max)
                .outputFormat(ext)
                .outputQuality(0.85)
                .toFile(thumbPath.toFile());
    }

    // ==================== 路径与 URL ====================

    /** 物理根目录：相对路径按进程工作目录解析，并规整为绝对路径 */
    private Path resolveBaseDir() {
        return Paths.get(properties.getDir()).toAbsolutePath().normalize();
    }

    /**
     * 拼出完整可访问 URL：{@code {baseUrl}{urlPrefix}/{yyyy}/{MM}/{name}}。
     *
     * <p>不能用相对路径返回 —— 前端与后端常常不同源（Vite 5173 / 后端 8080），
     * 相对路径会被解析到前端域名下，图片直接 404。</p>
     */
    private String buildUrl(String baseUrl, String relativePath) {
        String base = baseUrl == null ? "" : baseUrl.trim();
        while (base.endsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        String prefix = properties.getUrlPrefix();
        if (!prefix.startsWith("/")) {
            prefix = "/" + prefix;
        }
        while (prefix.endsWith("/")) {
            prefix = prefix.substring(0, prefix.length() - 1);
        }
        return base + prefix + "/" + relativePath;
    }

    private static void deleteQuietly(Path path) {
        if (path == null) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (IOException ex) {
            log.warn("[文件上传] 清理临时文件失败 {}", path, ex);
        }
    }

    private static BusinessException badRequest(String msg) {
        return new BusinessException(BizCode.FAIL.getCode(), msg, HttpStatus.BAD_REQUEST);
    }
}
