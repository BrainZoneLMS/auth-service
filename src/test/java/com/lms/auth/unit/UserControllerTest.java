package com.lms.auth.unit;

import com.lms.auth.controller.UserController;
import com.lms.auth.dto.request.AvatarPresignedUrlRequest;
import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.AvatarPresignedUrlResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.MinioPresignedUrlService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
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
    private MinioPresignedUrlService minioPresignedUrlService;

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
    @DisplayName("updateProfile - cập nhật avatarUrl trực tiếp bằng chuỗi URL lưu vào database")
    void updateProfile_WithAvatarUrl_SavesUrlSuccessfully() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        String cdnUrl = "https://cdn.example.com/avatars/user-999.png";
        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("Nguyen Van B")
                .avatarUrl(cdnUrl)
                .build();

        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .fullName("Nguyen Van B")
                .avatarUrl(cdnUrl)
                .build();

        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = userController.updateProfile(jwt, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(cdnUrl, response.getData().getAvatarUrl());
        verify(userService).updateProfile(userId, "Nguyen Van B", cdnUrl, null, null);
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
    @DisplayName("getAvatarPresignedUrl - trả về pre-signed upload URL từ MinioPresignedUrlService")
    void getAvatarPresignedUrl_ReturnsUploadUrl() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        AvatarPresignedUrlRequest request = AvatarPresignedUrlRequest.builder()
                .filename("avatar.png")
                .contentType("image/png")
                .build();

        AvatarPresignedUrlResponse mockResponse = AvatarPresignedUrlResponse.builder()
                .uploadUrl("http://localhost:9000/lms-public-assets/avatars/user/abc.png?sig=123")
                .avatarUrl("http://localhost:9000/lms-public-assets/avatars/user/abc.png")
                .objectKey("avatars/user/abc.png")
                .expiresInSeconds(7200)
                .build();

        when(minioPresignedUrlService.generateAvatarUploadUrl(userId, "avatar.png", "image/png"))
                .thenReturn(mockResponse);

        ApiResponse<AvatarPresignedUrlResponse> response = userController.getAvatarPresignedUrl(jwt, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("http://localhost:9000/lms-public-assets/avatars/user/abc.png?sig=123", response.getData().getUploadUrl());
        assertEquals("avatars/user/abc.png", response.getData().getObjectKey());
        verify(minioPresignedUrlService).generateAvatarUploadUrl(userId, "avatar.png", "image/png");
    }
}
