package com.lms.auth.controller;
import java.util.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import com.lms.auth.dto.request.UpdateUserRolesRequest;
import com.lms.auth.dto.request.UpdateUserStatusRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AdminService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;


/*
    GET	/admin/users	Lấy danh sách tất cả người dùng
    GET	/admin/users/{id}	Xem chi tiết người dùng bất kỳ
    PATCH	/admin/users/{id}/status	Khóa / mở khóa tài khoản
    PUT	/admin/users/{id}/roles	Cấp / thay đổi quyền người dùng
    DELETE	/admin/users/{id}	Xóa tài khoản (nếu nghiệp vụ cho phép)
    GET	/admin/users/{id}/sessions	Xem các phiên đăng nhập (nếu triển khai)
*/

@RestController 
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasAuthority('ROLE_ADMIN')")
@RequiredArgsConstructor 
public class AdminController {
    private final AdminService adminService;
    private final UserService userService;

    // 1. load toàn bộ danh sách người dùng
    @GetMapping("/users")
    public ApiResponse<List<UserResponse>> listUser(){
        List<UserResponse> users = userService.listUsers();
        return ApiResponse.ok(users);
    }

    // 2. update quyền người dung
    @PutMapping("/{userId}/roles")
    public ResponseEntity<Void> updateUserRoles(
        @PathVariable UUID userId, 
        @Valid @RequestBody UpdateUserRolesRequest request) {
        
        adminService.assignRoleToUser(userId, request.getRoles());
        return ResponseEntity.noContent().build();
    }

    // 3. Khóa/ mở khóa tài khoản
    @PatchMapping("/{userId}/status")
    public ApiResponse<Void> updateUserStatus(
        @PathVariable UUID userId, 
        @Valid @RequestBody UpdateUserStatusRequest request) {

        adminService.updateUserStatus(userId, request.getStatus());
        return ApiResponse.ok();
    }

    // 4. xóa người dùng theo user_id
    @DeleteMapping("/delete/{userId}")
    public ApiResponse<Void> deleteUserId(@PathVariable UUID userId) {
        adminService.deleteUser(userId);
        return ApiResponse.ok();
    }
    
    
}
