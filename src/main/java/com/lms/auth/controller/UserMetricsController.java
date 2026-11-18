package com.lms.auth.controller;

import java.util.List;
import java.util.UUID;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.UserBatchRequest;
import com.lms.auth.dto.request.UserValidateRequest;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.dto.response.UserValidateResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller cung cấp API nội bộ quản lý và truy vấn người dùng cho Admin BFF, Gateway và Microservices nội bộ (CB-01 §3.2, DES-SRV-01 §5.2).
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
     * Lấy thông tin một người dùng theo userId dành cho các microservice nội bộ.
     */
    @GetMapping("/users/{userId}")
    public ApiResponse<UserResponse> getUserInfo(@PathVariable("userId") UUID userId) {
        UserResponse response = userService.userInfo(userId);
        return ApiResponse.ok(response);
    }

    /**
     * Truy vấn thông tin hàng loạt người dùng theo danh sách userIds (POST /internal/users/batch).
     * Loại bỏ triệt để bài toán N+1 REST Feign calls cho Course, Community và Enrollment Service.
     */
    @PostMapping("/users/batch")
    public ApiResponse<List<UserResponse>> getUsersBatch(@Valid @RequestBody UserBatchRequest request) {
        List<UserResponse> responses = userService.getUsersBatch(request.getUserIds());
        return ApiResponse.ok(responses);
    }

    /**
     * Tra cứu thông tin người dùng theo địa chỉ email (GET /internal/users/by-email).
     * Phục vụ Notification Service và các luồng liên dịch vụ cần ánh xạ danh tính từ email.
     */
    @GetMapping("/users/by-email")
    public ApiResponse<UserResponse> getUserByEmail(@RequestParam("email") String email) {
        UserResponse response = userService.getUserByEmail(email);
        return ApiResponse.ok(response);
    }

    /**
     * Thẩm định trạng thái và vai trò của người dùng (POST /internal/users/validate).
     * Cho phép Course Service xác thực Giảng viên, Enrollment Service xác thực Học viên trước khi giao dịch.
     */
    @PostMapping("/users/validate")
    public ApiResponse<UserValidateResponse> validateUser(@Valid @RequestBody UserValidateRequest request) {
        UserValidateResponse response = userService.validateUser(request.getUserId(), request.getRequiredRole());
        return ApiResponse.ok(response);
    }
}
