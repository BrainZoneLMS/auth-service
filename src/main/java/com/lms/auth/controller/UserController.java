package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController 
@RequestMapping("/api/v1/user")
@RequiredArgsConstructor 
public class UserController {
    private final UserService userService;

    @GetMapping({"/me"})
    public ApiResponse<UserResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    @PatchMapping({"/me"})
    public ApiResponse<UserResponse> updateProfile(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UpdateProfileRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        userService.updateProfile(userId, request.getFullName(), request.getAvatarObjectKey(), request.getBio());
        return ApiResponse.ok(userService.userInfo(userId));
    }
}
