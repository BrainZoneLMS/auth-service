package com.lms.auth.dto.response;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO phản hồi kết quả kiểm tra tính hợp lệ người dùng (POST /internal/users/validate).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserValidateResponse {

    private UUID userId;
    private boolean valid;
    private boolean exists;
    private String status;
    private boolean hasRequiredRole;
    private String message;
}
