package com.lms.auth.unit;

import com.lms.auth.controller.UserController;
import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.AvatarStorageService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserControllerTest {

    @Mock
    private UserService userService;

    @Mock
    private AuthService authService;

    @Mock
    private AvatarStorageService avatarStorageService;

    @InjectMocks
    private UserController userController;

    @Test
    @DisplayName("getMe - trả về thông tin người dùng hiện tại bao bọc trong ApiResponse")
    void getMe_ReturnsApiResponse() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        UserResponse mockUser = UserResponse.builder()
                .userId(userId)
                .email("me@example.com")
                .fullName("Nguyen Van Me")
                .phoneNumber("0912345678")
                .build();

        when(userService.userInfo(userId)).thenReturn(mockUser);

        ApiResponse<UserResponse> response = userController.getMe(jwt);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("Nguyen Van Me", response.getData().getFullName());
        assertEquals("0912345678", response.getData().getPhoneNumber());
    }

    @Test
    @DisplayName("updateProfile - cập nhật và trả về thông tin người dùng mới kèm số điện thoại")
    void updateProfile_ReturnsUpdatedUser() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("Nguyen Van Updated")
                .bio("My new bio")
                .avatarObjectKey("avatars/u1.png")
                .phoneNumber("0987654321")
                .build();

        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .fullName("Nguyen Van Updated")
                .phoneNumber("0987654321")
                .build();

        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = userController.updateProfile(jwt, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("Nguyen Van Updated", response.getData().getFullName());
        assertEquals("0987654321", response.getData().getPhoneNumber());
        verify(userService).updateProfile(userId, "Nguyen Van Updated", "avatars/u1.png", "My new bio", "0987654321");
    }

    @Test
    @DisplayName("changePassword - đổi mật khẩu thành công trả về 204 No Content")
    void changePassword_Returns204NoContent() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .currentPassword("OldPass123!")
                .newPassword("NewPass123!")
                .confirmPassword("NewPass123!")
                .build();

        ResponseEntity<Void> response = userController.changePassword(jwt, request);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authService).changePassword(userId, "OldPass123!", "NewPass123!");
    }

    @Test
    @DisplayName("getAvatarImage - lấy ảnh avatar từ file/thư mục thành công")
    void getAvatarImage_ReturnsImageResource() {
        String filename = "sample-avatar.png";
        Resource mockResource = new ByteArrayResource(new byte[]{1, 2, 3});

        when(avatarStorageService.loadAvatarAsResource(filename)).thenReturn(mockResource);
        when(avatarStorageService.determineContentType(filename)).thenReturn(MediaType.IMAGE_PNG);

        ResponseEntity<Resource> response = userController.getAvatarImage(filename);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.IMAGE_PNG, response.getHeaders().getContentType());
        assertNotNull(response.getBody());
    }

    @Test
    @DisplayName("getUserAvatar - lấy ảnh avatar theo userId thành công")
    void getUserAvatar_ReturnsImageResource() {
        UUID userId = UUID.randomUUID();
        String avatarKey = "user-avatar.jpg";
        Resource mockResource = new ByteArrayResource(new byte[]{4, 5, 6});

        UserResponse mockUser = UserResponse.builder()
                .userId(userId)
                .avatarUrl(avatarKey)
                .build();

        when(userService.userInfo(userId)).thenReturn(mockUser);
        when(avatarStorageService.loadAvatarAsResource(avatarKey)).thenReturn(mockResource);
        when(avatarStorageService.determineContentType(avatarKey)).thenReturn(MediaType.IMAGE_JPEG);

        ResponseEntity<Resource> response = userController.getUserAvatar(userId);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(MediaType.IMAGE_JPEG, response.getHeaders().getContentType());
        assertNotNull(response.getBody());
    }

    @Test
    @DisplayName("uploadAvatar - tải lên ảnh avatar lưu vào thư mục và cập nhật profile")
    void uploadAvatar_Success() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        MockMultipartFile file = new MockMultipartFile(
                "file", "my-avatar.png", "image/png", new byte[]{1, 2, 3, 4}
        );
        String savedFilename = "avatar-" + userId + "-123456.png";

        when(avatarStorageService.saveAvatar(userId, file)).thenReturn(savedFilename);
        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .avatarUrl(savedFilename)
                .build();
        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = userController.uploadAvatar(jwt, file);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        verify(userService).updateProfile(userId, null, savedFilename, null, null);
    }
}
