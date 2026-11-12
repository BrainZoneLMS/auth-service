package com.lms.auth.unit;

import com.lms.auth.controller.UserController;
import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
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
                .build();

        when(userService.userInfo(userId)).thenReturn(mockUser);

        ApiResponse<UserResponse> response = userController.getMe(jwt);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("Nguyen Van Me", response.getData().getFullName());
    }

    @Test
    @DisplayName("updateProfile - cập nhật và trả về thông tin người dùng mới")
    void updateProfile_ReturnsUpdatedUser() {
        UUID userId = UUID.randomUUID();
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(userId.toString());

        UpdateProfileRequest request = UpdateProfileRequest.builder()
                .fullName("Nguyen Van Updated")
                .bio("My new bio")
                .avatarObjectKey("avatars/u1.png")
                .build();

        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .fullName("Nguyen Van Updated")
                .build();

        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = userController.updateProfile(jwt, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("Nguyen Van Updated", response.getData().getFullName());
        verify(userService).updateProfile(userId, "Nguyen Van Updated", "avatars/u1.png", "My new bio");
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
}
