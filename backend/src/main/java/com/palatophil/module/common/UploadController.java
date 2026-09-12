package com.palatophil.module.common;

import com.palatophil.common.BizException;
import com.palatophil.common.ErrorCode;
import com.palatophil.common.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Tag(name = "上传")
@RestController
@RequestMapping("/api/upload")
public class UploadController {

    private static final long MAX_SIZE = 2 * 1024 * 1024; // V1.1 9.3: 单图 ≤2MB
    private static final Set<String> ALLOWED = Set.of("image/jpeg", "image/png", "image/webp");

    @Value("${app.upload-dir:./uploads}")
    private String uploadDir;

    @Operation(summary = "上传图片(≤2MB,返回可访问 URL)")
    @PostMapping("/image")
    public Result<Map<String, String>> image(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "文件为空");
        }
        if (file.getSize() > MAX_SIZE) {
            throw new BizException(ErrorCode.BAD_REQUEST, "图片不能超过 2MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED.contains(contentType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "仅支持 jpg/png/webp");
        }
        String ext = switch (contentType) {
            case "image/png" -> ".png";
            case "image/webp" -> ".webp";
            default -> ".jpg";
        };
        try {
            Path dir = Paths.get(uploadDir).toAbsolutePath();
            Files.createDirectories(dir);
            String name = UUID.randomUUID().toString().replace("-", "") + ext;
            file.transferTo(dir.resolve(name).toFile());
            return Result.ok(Map.of("url", "/uploads/" + name));
        } catch (IOException e) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上传失败: " + e.getMessage());
        }
    }
}
