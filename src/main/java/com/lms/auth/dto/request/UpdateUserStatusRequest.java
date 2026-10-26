package com.lms.auth.dto.request;

import com.lms.auth.entity.User;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO cập nhật trạng thái người dùng dành cho Admin (PATCH /api/v1/admin/users/{userId}/status).
 * Khóa (LOCKED) hoặc mở khóa (ACTIVE) tài khoản.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateUserStatusRequest {

    @NotNull(message = "Trạng thái người dùng không được để trống")
    private User.UserStatus status;

    @Size(max = 500, message = "Lý do cập nhật trạng thái không được vượt quá 500 ký tự")
    private String reason;
}
