package com.lms.auth.unit;

import com.lms.auth.dto.response.AvatarPresignedUrlResponse;
import com.lms.auth.service.MinioPresignedUrlService;
import io.minio.GetPresignedObjectUrlArgs;
import io.minio.MinioClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MinioPresignedUrlServiceTest {

    @Mock
    private MinioClient minioClient;

    @InjectMocks
    private MinioPresignedUrlService minioPresignedUrlService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(minioPresignedUrlService, "endpoint", "http://localhost:9000");
        ReflectionTestUtils.setField(minioPresignedUrlService, "bucketName", "lms-public-assets");
        ReflectionTestUtils.setField(minioPresignedUrlService, "presignedUrlTtlSeconds", 7200);
    }

    @Test
    @DisplayName("generateAvatarUploadUrl - thành công sinh pre-signed upload URL và public avatar URL")
    void generateAvatarUploadUrl_Success() throws Exception {
        UUID userId = UUID.randomUUID();
        String mockUploadUrl = "http://localhost:9000/lms-public-assets/avatars/" + userId + "/abc.png?X-Amz-Signature=123";

        when(minioClient.getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class))).thenReturn(mockUploadUrl);

        AvatarPresignedUrlResponse response = minioPresignedUrlService.generateAvatarUploadUrl(
                userId, "photo.png", "image/png"
        );

        assertNotNull(response);
        assertEquals(mockUploadUrl, response.getUploadUrl());
        assertTrue(response.getAvatarUrl().startsWith("http://localhost:9000/lms-public-assets/avatars/" + userId + "/"));
        assertTrue(response.getAvatarUrl().endsWith(".png"));
        assertTrue(response.getObjectKey().startsWith("avatars/" + userId + "/"));
        assertEquals(7200, response.getExpiresInSeconds());

        verify(minioClient).getPresignedObjectUrl(any(GetPresignedObjectUrlArgs.class));
    }

    @Test
    @DisplayName("generateAvatarUploadUrl - ném IllegalArgumentException khi định dạng file không hợp lệ")
    void generateAvatarUploadUrl_InvalidExtension_ThrowsException() {
        UUID userId = UUID.randomUUID();

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () ->
                minioPresignedUrlService.generateAvatarUploadUrl(userId, "script.sh", "application/x-sh")
        );

        assertTrue(ex.getMessage().contains("Định dạng file không hợp lệ"));
    }
}
