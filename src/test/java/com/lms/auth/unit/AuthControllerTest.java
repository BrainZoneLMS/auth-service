package com.lms.auth.unit;

import com.lms.auth.controller.AuthController;
import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.LogoutRequest;
import com.lms.auth.dto.request.OtpConfirmRequest;
import com.lms.auth.dto.request.PasswordResetConfirmRequest;
import com.lms.auth.dto.request.PasswordResetRequest;
import com.lms.auth.dto.request.RefreshTokenRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.LoginResponse;
import com.lms.auth.dto.response.MessageResponse;
import com.lms.auth.dto.response.OtpVerifyResponse;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.User;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.CaptchaService;
import com.lms.auth.service.OtpService;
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

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    @Mock
    private UserService userService;

    @Mock
    private CaptchaService captchaService;

    @InjectMocks
    private AuthController authController;

    @Test
    @DisplayName("register - trả về 201 Created và ApiResponse bao bọc RegisterResponse")
    void register_Returns201AndApiResponse() {
        RegisterRequest request = RegisterRequest.builder()
                .email("test@example.com")
                .password("Password123!")
                .confirmPassword("Password123!")
                .fullName("Test User")
                .build();

        RegisterResponse mockResponse = RegisterResponse.builder()
                .userId(UUID.randomUUID())
                .status(User.UserStatus.PENDING_VERIFICATION)
                .message("REGISTRATION_ACCEPTED")
                .build();

        when(authService.register(any(RegisterRequest.class))).thenReturn(mockResponse);

        ResponseEntity<ApiResponse<RegisterResponse>> responseEntity = authController.register(request);

        assertEquals(HttpStatus.CREATED, responseEntity.getStatusCode());
        assertNotNull(responseEntity.getBody());
        assertTrue(responseEntity.getBody().isSuccess());
        assertEquals("REGISTRATION_ACCEPTED", responseEntity.getBody().getData().getMessage());
        assertEquals(User.UserStatus.PENDING_VERIFICATION, responseEntity.getBody().getData().getStatus());
    }

    @Test
    @DisplayName("login - trả về ApiResponse chứa LoginResponse theo đúng hợp đồng DTO")
    void login_ReturnsApiResponse() {
        LoginRequest request = LoginRequest.builder()
                .email("test@example.com")
                .password("Password123!")
                .build();

        UUID userId = UUID.randomUUID();
        LoginResponse mockResponse = LoginResponse.builder()
                .accessToken("mock-access-token")
                .refreshToken("mock-refresh-token")
                .tokenType("Bearer")
                .expiresIn(900)
                .refreshExpiresIn(604800)
                .userId(userId)
                .user(TokenResponse.UserSummary.builder()
                        .userId(userId)
                        .email("test@example.com")
                        .roles(Set.of("ROLE_STUDENT"))
                        .build())
                .build();

        when(authService.login(any(LoginRequest.class))).thenReturn(mockResponse);

        ApiResponse<LoginResponse> response = authController.login(request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("mock-access-token", response.getData().getAccessToken());
        assertEquals(900, response.getData().getExpiresIn());
        assertEquals(604800, response.getData().getRefreshExpiresIn());
        assertEquals("Bearer", response.getData().getTokenType());
        assertNotNull(response.getData().getUser());
        assertEquals(userId, response.getData().getUser().getUserId());
    }

    @Test
    @DisplayName("refreshToken - trả về ApiResponse chứa TokenResponse")
    void refreshToken_ReturnsApiResponse() {
        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken("mock-refresh-token")
                .build();

        TokenResponse mockResponse = TokenResponse.builder()
                .accessToken("new-access-token")
                .refreshToken("new-refresh-token")
                .expiresIn(900)
                .refreshExpiresIn(604800)
                .build();

        when(authService.refreshToken(any(RefreshTokenRequest.class))).thenReturn(mockResponse);

        ApiResponse<TokenResponse> response = authController.refreshToken(request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("new-access-token", response.getData().getAccessToken());
    }

    @Test
    @DisplayName("logout - trả về 204 No Content và trích xuất token từ Authorization header")
    void logout_Returns204NoContent() {
        ResponseEntity<Void> response = authController.logout("Bearer test-token", null);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authService).logout(any(LogoutRequest.class));
    }

    @Test
    @DisplayName("forgotPassword - trả về 202 Accepted và MessageResponse chuẩn, không lộ resetToken")
    void forgotPassword_Returns202Accepted() {
        PasswordResetRequest request = PasswordResetRequest.builder()
                .email("test@example.com")
                .build();

        doNothing().when(authService).forgotPassword("test@example.com");

        ResponseEntity<ApiResponse<MessageResponse>> response = authController.forgotPassword(request);

        assertEquals(HttpStatus.ACCEPTED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertTrue(response.getBody().isSuccess());
        assertEquals("RESET_REQUEST_ACCEPTED", response.getBody().getData().getMessage());
    }

    @Test
    @DisplayName("verifyOtp - trả về 200 OK và ApiResponse bao bọc OtpVerifyResponse")
    void verifyOtp_ReturnsApiResponse() {
        OtpConfirmRequest request = OtpConfirmRequest.builder()
                .email("test@example.com")
                .otpType(OtpService.OtpType.PASSWORD_RESET)
                .otp("123456")
                .build();

        when(authService.verifyOtp("test@example.com", "123456", OtpService.OtpType.PASSWORD_RESET))
                .thenReturn("mock-reset-token");

        ApiResponse<OtpVerifyResponse> response = authController.verifyOtp(request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals("Xác thực OTP thành công.", response.getData().getMessage());
        assertEquals("mock-reset-token", response.getData().getData());
        verify(authService).verifyOtp("test@example.com", "123456", OtpService.OtpType.PASSWORD_RESET);
    }

    @Test
    @DisplayName("resetPassword - trả về 204 No Content")
    void resetPassword_Returns204NoContent() {
        PasswordResetConfirmRequest request = PasswordResetConfirmRequest.builder()
                .resetToken("reset-token")
                .newPassword("NewPass123!")
                .confirmPassword("NewPass123!")
                .build();

        ResponseEntity<Void> response = authController.resetPassword(request);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authService).resetPassword("reset-token", "NewPass123!");
    }

    @Test
    @DisplayName("changePassword - trả về 204 No Content")
    void changePassword_Returns204NoContent() {
        UUID userId = UUID.randomUUID();
        ChangePasswordRequest request = ChangePasswordRequest.builder()
                .userId(userId)
                .currentPassword("OldPass123!")
                .newPassword("NewPass123!")
                .confirmPassword("NewPass123!")
                .build();

        ResponseEntity<Void> response = authController.changePassword(request);

        assertEquals(HttpStatus.NO_CONTENT, response.getStatusCode());
        verify(authService).changePassword(userId, "OldPass123!", "NewPass123!");
    }

    @Test
    @DisplayName("getUserInfo - trả về ApiResponse bao bọc UserResponse")
    void getUserInfo_ReturnsApiResponse() {
        UUID userId = UUID.randomUUID();
        UserResponse mockUser = UserResponse.builder()
                .userId(userId)
                .email("test@example.com")
                .build();

        when(userService.userInfo(userId)).thenReturn(mockUser);

        ApiResponse<UserResponse> response = authController.getUserInfo(userId);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(userId, response.getData().getUserId());
    }
}
