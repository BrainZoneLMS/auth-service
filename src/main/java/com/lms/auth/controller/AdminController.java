package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.UpdateUserRolesRequest;
import com.lms.auth.dto.request.UpdateUserStatusRequest;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.User;
import com.lms.auth.service.AdminService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import com.lms.common.dto.api.PageResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller quản trị tài khoản người dùng dành cho Admin (CB-01 §3.1, DES-SRV-01 §5.1).
 */
@RestController 
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor 
public class AdminController {
    private final AdminService adminService;
    private final UserService userService;

    // 0. Số liệu thống kê người dùng cho Admin Dashboard (GET /api/v1/admin/users/metrics)
    @GetMapping("/users/metrics")
    public ApiResponse<UserMetricsResponse> getUserMetrics(
            @RequestParam(defaultValue = "7d") String range) {
        return ApiResponse.ok(userService.getUserMetrics(range));
    }

    // 1. Load danh sách người dùng có phân trang và bộ lọc động (q, status, role)
    @GetMapping("/users")
    public ApiResponse<PageResponse<UserResponse>> listUsers(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) User.UserStatus status,
            @RequestParam(required = false) String role,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        PageResponse<UserResponse> response = userService.searchUsers(q, status, role, pageable);
        return ApiResponse.ok(response);
    }

    // 2. Xem chi tiết người dùng theo userId
    @GetMapping("/users/{userId}")
    public ApiResponse<UserResponse> getUserById(@PathVariable UUID userId) {
        UserResponse response = userService.userInfo(userId);
        return ApiResponse.ok(response);
    }

    // 3. Cập nhật quyền người dùng
    @PutMapping({"/users/{userId}/roles", "/{userId}/roles"})
    public ApiResponse<UserResponse> updateUserRoles(
            @PathVariable UUID userId, 
            @Valid @RequestBody UpdateUserRolesRequest request) {
        adminService.assignRoleToUser(userId, request.getRoles());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    // 4. Khóa / mở khóa tài khoản người dùng
    @PatchMapping({"/users/{userId}/status", "/{userId}/status"})
    public ApiResponse<UserResponse> updateUserStatus(
            @PathVariable UUID userId, 
            @Valid @RequestBody UpdateUserStatusRequest request) {
        adminService.updateUserStatus(userId, request.getStatus());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    // 5. Xóa người dùng theo userId
    @DeleteMapping({"/users/{userId}", "/delete/{userId}"})
    public ApiResponse<Void> deleteUser(@PathVariable UUID userId) {
        adminService.deleteUser(userId);
        return ApiResponse.ok();
    }
}
