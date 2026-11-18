package com.lms.auth.config;

import io.minio.MinioClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Cấu hình kết nối MinIO S3 Client cho Auth Service (CB-01 §7.2, DES-SRV-01 §6.4).
 */
@Configuration
public class MinioConfig {

    @Value("${lms.minio.endpoint:http://localhost:9000}")
    private String endpoint;

    @Value("${lms.minio.access-key:lms_minio_admin}")
    private String accessKey;

    @Value("${lms.minio.secret-key:lms_minio_secure_pass_2026}")
    private String secretKey;

    @Bean
    public MinioClient minioClient() {
        return MinioClient.builder()
                .endpoint(endpoint)
                .credentials(accessKey, secretKey)
                .build();
    }
}
