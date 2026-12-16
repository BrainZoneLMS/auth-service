package com.lms.auth.controller;

import jakarta.validation.Valid;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.LogoutRequest;
import com.lms.auth.dto.request.OtpConfirmRequest;
import com.lms.auth.dto.request.OtpRequest;
import com.lms.auth.dto.request.PasswordResetConfirmRequest;
import com.lms.auth.dto.request.PasswordResetRequest;
import com.lms.auth.dto.request.RefreshTokenRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.CaptchaResponse;
import com.lms.auth.dto.response.LoginResponse;
import com.lms.auth.dto.response.MessageResponse;
import com.lms.auth.dto.response.OtpVerifyResponse;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.CaptchaService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import lombok.RequiredArgsConstructor;

/**
 * Controller xử lý luồng xác thực người dùng (CB-01 §3.1, DES-SRV-01 §5.1).
 * Toàn bộ response tuân thủ ApiResponse envelope hoặc mã HTTP chuẩn (201, 202, 204).
 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final UserService userService;
    private final CaptchaService captchaService;

    @GetMapping("/captcha")
    public ApiResponse<CaptchaResponse> generateCaptcha() {
        return ApiResponse.ok(captchaService.generateCaptcha());
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<RegisterResponse>> register(@Valid @RequestBody RegisterRequest request) {
        RegisterResponse response = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(response));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginResponse response = authService.login(request);
        return ApiResponse.ok(response); 
    }

    @PostMapping("/refresh-token")
    public ApiResponse<TokenResponse> refreshToken(@Valid @RequestBody RefreshTokenRequest request) {
        TokenResponse response = authService.refreshToken(request);
        return ApiResponse.ok(response);
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @RequestHeader(value = "Authorization", required = false) String authHeader,
            @RequestBody(required = false) LogoutRequest request) {
        if (request == null) {
            request = new LogoutRequest();
        }
        if ((request.getToken() == null || request.getToken().isBlank()) && authHeader != null && authHeader.startsWith("Bearer ")) {
            request.setToken(authHeader.substring(7));
        }
        authService.logout(request);
        return ResponseEntity.noContent().build();
    }
    
    @PostMapping("/forgot-password")
    public ResponseEntity<ApiResponse<MessageResponse>> forgotPassword(@RequestBody PasswordResetRequest request) {
        authService.forgotPassword(request.getEmail());
        MessageResponse response = MessageResponse.builder()
            .message("RESET_REQUEST_ACCEPTED")
            .build();
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(ApiResponse.ok(response));
    }

    @PostMapping ("/resend-otp")
    public ResponseEntity<ApiResponse<MessageResponse>> resendOtp(@RequestBody OtpRequest request) {
        authService.resendOtp(request.getEmail(), request.getOtpType());
        MessageResponse response = MessageResponse.builder()
            .message("OTP_RESENT")
            .build();
        return ResponseEntity.ok(ApiResponse.ok(response));
    }

    @PostMapping("/verify-otp")
    public ApiResponse<OtpVerifyResponse> verifyOtp(@RequestBody OtpConfirmRequest request) {
        Object data = authService.verifyOtp(request.getEmail(), request.getOtp(), request.getOtpType());
        
        return ApiResponse.ok(OtpVerifyResponse.builder()
            .message("Xác thực OTP thành công.")
            .data(data)
            .build());
    }

    @PostMapping({"/password-reset/confirm", "/reset-password"})
    public ResponseEntity<Void> resetPassword(@Valid @RequestBody PasswordResetConfirmRequest request) {
        authService.resetPassword(request.getResetToken(), request.getNewPassword());
        return ResponseEntity.noContent().build(); 
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@RequestBody ChangePasswordRequest request) {
        authService.changePassword(request.getUserId(), request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/users/{userId}")
    public ApiResponse<UserResponse> getUserInfo(@PathVariable("userId") UUID userId) {
        UserResponse response = userService.userInfo(userId);
        return ApiResponse.ok(response);
    }
}
