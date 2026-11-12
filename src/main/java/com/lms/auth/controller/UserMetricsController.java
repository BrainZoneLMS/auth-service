package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import lombok.RequiredArgsConstructor;

/**
 * Controller cung cấp API nội bộ cho Admin BFF / Gateway (CB-01 §3.2, DES-SRV-01 §5.2).
 */
@RestController 
@RequestMapping({"/internal", "/api/internal"})
@RequiredArgsConstructor
public class UserMetricsController {
    private final UserService userService;

    /**
     * Thống kê người dùng dành cho Admin Dashboard (GET /internal/users/metrics).
     */
    @GetMapping("/users/metrics")
    public ApiResponse<UserMetricsResponse> getUserMetrics() {
        UserMetricsResponse metrics = userService.getUserMetrics();
        return ApiResponse.ok(metrics);
    }

    /**
     * Lấy thông tin người dùng theo userId dành cho các microservice nội bộ.
     */
    @GetMapping("/users/{userId}")
    public ApiResponse<UserResponse> getUserInfo(@PathVariable("userId") UUID userId) {
        UserResponse response = userService.userInfo(userId);
        return ApiResponse.ok(response);
    }
}
