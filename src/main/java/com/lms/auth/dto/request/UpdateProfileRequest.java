package com.lms.auth.dto.request;

import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO cập nhật hồ sơ cá nhân (PATCH /api/v1/users/me).
 * Không được phép sửa đổi email, roles hoặc status tại endpoint này.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProfileRequest {

    @Size(max = 150, message = "Họ và tên không được vượt quá 150 ký tự")
    private String fullName;

    @Size(max = 500, message = "Tiểu sử không được vượt quá 500 ký tự")
    private String bio;

    @Size(max = 500, message = "Khóa đối tượng avatar không được vượt quá 500 ký tự")
    private String avatarObjectKey;
}
