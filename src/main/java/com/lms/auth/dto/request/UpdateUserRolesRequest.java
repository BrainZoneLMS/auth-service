package com.lms.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;

/**
 * Request DTO thay thế danh sách vai trò của người dùng dành cho Admin (PUT /api/v1/admin/users/{userId}/roles).
 * Tập role mới phải thuộc tập hợp hợp lệ (ROLE_STUDENT, ROLE_INSTRUCTOR, ROLE_ADMIN).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserRolesRequest {

    @NotEmpty(message = "Danh sách vai trò không được để trống")
    private Set<@NotBlank(message = "Tên vai trò không được để trống") String> roles;
}
