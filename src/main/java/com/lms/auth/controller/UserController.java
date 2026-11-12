package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller quản lý thông tin tài khoản cá nhân của người dùng (CB-01 §3.1, DES-SRV-01 §5.1).
 */
@RestController 
@RequestMapping({"/api/v1/users", "/api/v1/user"})
@RequiredArgsConstructor 
public class UserController {
    private final UserService userService;
    private final AuthService authService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    @PatchMapping("/me")
    public ApiResponse<UserResponse> updateProfile(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UpdateProfileRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        userService.updateProfile(userId, request.getFullName(), request.getAvatarObjectKey(), request.getBio());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    @PostMapping("/me/change-password")
    public ResponseEntity<Void> changePassword(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody ChangePasswordRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        authService.changePassword(userId, request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }
}
