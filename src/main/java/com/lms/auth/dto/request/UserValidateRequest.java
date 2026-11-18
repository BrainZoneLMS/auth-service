package com.lms.auth.dto.request;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO kiểm tra tính hợp lệ và quyền hạn người dùng cho các microservices nội bộ (POST /internal/users/validate).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserValidateRequest {

    @NotNull(message = "userId không được để trống")
    private UUID userId;

    /**
     * Vai trò yêu cầu kiểm tra (tùy chọn, ví dụ: ROLE_INSTRUCTOR, ROLE_STUDENT).
     */
    private String requiredRole;
}
