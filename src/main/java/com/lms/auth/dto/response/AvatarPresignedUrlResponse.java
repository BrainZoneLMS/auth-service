package com.lms.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO trả về Pre-signed URL cho client upload ảnh trực tiếp lên MinIO S3 (DES-SRV-01 §6.4).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvatarPresignedUrlResponse {

    /**
     * URL tạm thời có chữ ký bảo mật dùng để gọi PUT đẩy file lên MinIO.
     */
    private String uploadUrl;

    /**
     * URL công khai để truy cập và hiển thị ảnh đại diện sau khi upload thành công.
     */
    private String avatarUrl;

    /**
     * Khóa định danh đối tượng trong bucket MinIO (ví dụ: avatars/{userId}/{filename}).
     */
    private String objectKey;

    /**
     * Thời gian sống của link upload tính bằng giây (TTL).
     */
    private long expiresInSeconds;
}
