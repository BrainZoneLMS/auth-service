package com.lms.auth.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO xin cấp Pre-signed URL để tải ảnh avatar trực tiếp lên MinIO S3 (DES-SRV-01 §6.4).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AvatarPresignedUrlRequest {

    private String filename;

    private String contentType;
}
