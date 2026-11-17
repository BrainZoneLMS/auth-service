package com.lms.auth.service;

import com.lms.auth.dto.response.AvatarPresignedUrlResponse;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import io.minio.http.Method;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * Service cấp phát Pre-signed URL cho việc tải và hiển thị ảnh đại diện từ MinIO S3 (CB-01 §3.2, DES-SRV-01 §6.4).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MinioPresignedUrlService {

    private final MinioClient minioClient;

    @Value("${lms.minio.endpoint:http://localhost:9000}")
    private String endpoint;

    @Value("${lms.minio.bucket-public-assets:lms-public-assets}")
    private String bucketName;

    @Value("${lms.minio.presigned-url-ttl-seconds:7200}")
    private int presignedUrlTtlSeconds;

    private static final List<String> ALLOWED_EXTENSIONS = List.of(".jpg", ".jpeg", ".png", ".webp", ".gif");

    /**
     * Sinh Pre-signed PUT URL cho phép client đẩy file ảnh đại diện trực tiếp lên bucket MinIO.
     *
     * @param userId           ID của người dùng cần đổi avatar
     * @param originalFilename Tên file gốc của người dùng tải lên
     * @param contentType      Kiểu MIME type của file ảnh
     * @return DTO chứa uploadUrl có chữ ký bảo mật và avatarUrl công khai
     */
    public AvatarPresignedUrlResponse generateAvatarUploadUrl(UUID userId, String originalFilename, String contentType) {
        String ext = extractExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(ext.toLowerCase())) {
            throw new IllegalArgumentException("Định dạng file không hợp lệ. Chỉ chấp nhận JPG, PNG, WEBP, GIF");
        }

        String objectKey = String.format("avatars/%s/%s%s", userId, UUID.randomUUID().toString().substring(0, 8), ext);

        try {
            String uploadUrl = minioClient.getPresignedObjectUrl(
                    GetPresignedObjectUrlArgs.builder()
                            .method(Method.PUT)
                            .bucket(bucketName)
                            .object(objectKey)
                            .expiry(presignedUrlTtlSeconds, TimeUnit.SECONDS)
                            .build()
            );

            String normalizedEndpoint = endpoint.endsWith("/") ? endpoint.substring(0, endpoint.length() - 1) : endpoint;
            String avatarUrl = String.format("%s/%s/%s", normalizedEndpoint, bucketName, objectKey);

            log.info("Tạo thành công presigned upload URL cho userId {} với objectKey: {}", userId, objectKey);

            return AvatarPresignedUrlResponse.builder()
                    .uploadUrl(uploadUrl)
                    .avatarUrl(avatarUrl)
                    .objectKey(objectKey)
                    .expiresInSeconds(presignedUrlTtlSeconds)
                    .build();
        } catch (Exception e) {
            log.error("Lỗi khi sinh pre-signed URL cho userId {}: {}", userId, e.getMessage(), e);
            throw new RuntimeException("Không thể tạo liên kết tải ảnh lên kho lưu trữ MinIO", e);
        }
    }

    private String extractExtension(String filename) {
        if (filename == null || !filename.contains(".")) {
            return ".png";
        }
        return filename.substring(filename.lastIndexOf("."));
    }
}
