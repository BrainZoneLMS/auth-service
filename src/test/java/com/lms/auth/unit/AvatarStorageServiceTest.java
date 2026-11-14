package com.lms.auth.unit;

import com.lms.auth.service.AvatarStorageService;
import com.lms.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AvatarStorageServiceTest {

    private AvatarStorageService storageService;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        storageService = new AvatarStorageService();
        ReflectionTestUtils.setField(storageService, "avatarDir", tempDir.toString());
        storageService.init();
    }

    @Test
    @DisplayName("saveAvatar - lưu file thành công và trả về tên file duy nhất")
    void saveAvatar_Success() {
        UUID userId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "avatar.png",
                "image/png",
                "test-image-content".getBytes()
        );

        String filename = storageService.saveAvatar(userId, file);

        assertNotNull(filename);
        assertTrue(filename.startsWith("avatar-" + userId));
        assertTrue(filename.endsWith(".png"));
        assertTrue(Files.exists(tempDir.resolve(filename)));
    }

    @Test
    @DisplayName("saveAvatar - ném ngoại lệ khi file rỗng")
    void saveAvatar_EmptyFile_ThrowsException() {
        UUID userId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "empty.jpg",
                "image/jpeg",
                new byte[0]
        );

        assertThrows(IllegalArgumentException.class, () -> storageService.saveAvatar(userId, file));
    }

    @Test
    @DisplayName("saveAvatar - ném ngoại lệ khi định dạng không hỗ trợ (ví dụ PDF)")
    void saveAvatar_InvalidContentType_ThrowsException() {
        UUID userId = UUID.randomUUID();
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "document.pdf",
                "application/pdf",
                "some-content".getBytes()
        );

        assertThrows(IllegalArgumentException.class, () -> storageService.saveAvatar(userId, file));
    }

    @Test
    @DisplayName("loadAvatarAsResource - đọc file thành công khi file tồn tại")
    void loadAvatarAsResource_Success() throws IOException {
        String filename = "sample-avatar.jpg";
        Files.writeString(tempDir.resolve(filename), "fake-image-bytes");

        Resource resource = storageService.loadAvatarAsResource(filename);

        assertNotNull(resource);
        assertTrue(resource.exists());
        assertTrue(resource.isReadable());
    }

    @Test
    @DisplayName("loadAvatarAsResource - ném ResourceNotFoundException khi file không tồn tại")
    void loadAvatarAsResource_NotFound_ThrowsException() {
        assertThrows(ResourceNotFoundException.class, () ->
                storageService.loadAvatarAsResource("non-existent.jpg")
        );
    }

    @Test
    @DisplayName("loadAvatarAsResource - ném ResourceNotFoundException khi filename rỗng hoặc null")
    void loadAvatarAsResource_BlankFilename_ThrowsException() {
        assertThrows(ResourceNotFoundException.class, () ->
                storageService.loadAvatarAsResource("")
        );
    }

    @Test
    @DisplayName("determineContentType - nhận diện đúng định dạng ảnh")
    void determineContentType_Correct() {
        assertEquals(MediaType.IMAGE_PNG, storageService.determineContentType("photo.png"));
        assertEquals(MediaType.IMAGE_JPEG, storageService.determineContentType("photo.jpg"));
        assertEquals(MediaType.IMAGE_JPEG, storageService.determineContentType("photo.jpeg"));
        assertEquals(MediaType.IMAGE_GIF, storageService.determineContentType("anim.gif"));
        assertEquals(MediaType.parseMediaType("image/webp"), storageService.determineContentType("modern.webp"));
    }
}
