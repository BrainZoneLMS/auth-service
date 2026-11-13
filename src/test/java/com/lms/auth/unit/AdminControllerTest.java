package com.lms.auth.unit;

import com.lms.auth.controller.AdminController;
import com.lms.auth.dto.request.UpdateUserRolesRequest;
import com.lms.auth.dto.request.UpdateUserStatusRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.User;
import com.lms.auth.service.AdminService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import com.lms.common.dto.api.PageResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminControllerTest {

    @Mock
    private AdminService adminService;

    @Mock
    private UserService userService;

    @InjectMocks
    private AdminController adminController;

    @Test
    @DisplayName("listUsers - trả về ApiResponse bao bọc PageResponse theo chuẩn contract")
    void listUsers_ReturnsPageResponse() {
        Pageable pageable = PageRequest.of(0, 20);
        UserResponse userResponse = UserResponse.builder()
                .userId(UUID.randomUUID())
                .email("student@example.com")
                .build();
        PageResponse<UserResponse> pageResult = PageResponse.of(List.of(userResponse), 0, 20, 1);

        when(userService.searchUsers(any(), any(), any(), any(Pageable.class))).thenReturn(pageResult);

        ApiResponse<PageResponse<UserResponse>> response = adminController.listUsers(null, null, null, pageable);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(1, response.getData().getTotalElements());
        assertEquals(1, response.getData().getContent().size());
    }

    @Test
    @DisplayName("listUsers - truyền đầy đủ bộ lọc q, status, role xuống UserService")
    void listUsers_WithFilters_PassesFiltersToService() {
        Pageable pageable = PageRequest.of(0, 20);
        PageResponse<UserResponse> pageResult = PageResponse.of(List.of(), 0, 20, 0);

        when(userService.searchUsers(eq("john"), eq(User.UserStatus.ACTIVE), eq("ROLE_STUDENT"), any(Pageable.class)))
                .thenReturn(pageResult);

        ApiResponse<PageResponse<UserResponse>> response = adminController.listUsers("john", User.UserStatus.ACTIVE, "ROLE_STUDENT", pageable);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        verify(userService).searchUsers(eq("john"), eq(User.UserStatus.ACTIVE), eq("ROLE_STUDENT"), any(Pageable.class));
    }

    @Test
    @DisplayName("getUserById - trả về ApiResponse chứa UserResponse")
    void getUserById_ReturnsUserResponse() {
        UUID userId = UUID.randomUUID();
        UserResponse userResponse = UserResponse.builder()
                .userId(userId)
                .email("student@example.com")
                .build();

        when(userService.userInfo(userId)).thenReturn(userResponse);

        ApiResponse<UserResponse> response = adminController.getUserById(userId);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(userId, response.getData().getUserId());
    }

    @Test
    @DisplayName("updateUserRoles - trả về ApiResponse chứa UserResponse đã cập nhật (HTTP 200)")
    void updateUserRoles_ReturnsUpdatedUserResponse() {
        UUID userId = UUID.randomUUID();
        UpdateUserRolesRequest request = UpdateUserRolesRequest.builder()
                .roles(Set.of("ROLE_INSTRUCTOR"))
                .build();

        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .roles(Set.of("ROLE_INSTRUCTOR"))
                .build();

        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = adminController.updateUserRoles(userId, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(Set.of("ROLE_INSTRUCTOR"), response.getData().getRoles());
        verify(adminService).assignRoleToUser(eq(userId), eq(Set.of("ROLE_INSTRUCTOR")));
    }

    @Test
    @DisplayName("updateUserStatus - trả về ApiResponse chứa UserResponse đã cập nhật (HTTP 200)")
    void updateUserStatus_ReturnsUpdatedUserResponse() {
        UUID userId = UUID.randomUUID();
        UpdateUserStatusRequest request = UpdateUserStatusRequest.builder()
                .status(User.UserStatus.LOCKED)
                .build();

        UserResponse updatedUser = UserResponse.builder()
                .userId(userId)
                .status(User.UserStatus.LOCKED)
                .build();

        when(userService.userInfo(userId)).thenReturn(updatedUser);

        ApiResponse<UserResponse> response = adminController.updateUserStatus(userId, request);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(User.UserStatus.LOCKED, response.getData().getStatus());
        verify(adminService).updateUserStatus(eq(userId), eq(User.UserStatus.LOCKED));
    }

    @Test
    @DisplayName("deleteUser - trả về ApiResponse thành công")
    void deleteUser_ReturnsSuccess() {
        UUID userId = UUID.randomUUID();

        ApiResponse<Void> response = adminController.deleteUser(userId);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        verify(adminService).deleteUser(userId);
    }
}
