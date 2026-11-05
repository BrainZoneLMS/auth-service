package com.lms.auth.dto.request;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO đăng xuất (POST /api/v1/auth/logout).
 * refreshToken là tùy chọn nếu chỉ muốn thu hồi phiên hiện tại qua Bearer token.
 * allSessions = true nếu muốn thu hồi toàn bộ phiên của người dùng.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LogoutRequest {

    private String refreshToken;
    private String token;

    @Builder.Default
    private boolean allSessions = false;
}
