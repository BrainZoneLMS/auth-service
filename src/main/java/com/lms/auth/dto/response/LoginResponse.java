package com.lms.auth.dto.response;

import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Response DTO phản hồi kết quả đăng nhập tài khoản (POST /api/v1/auth/login).
 * Trả về HTTP 200 OK cùng ID tài khoản và trạng thái đăng nhập.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String accessToken;
    private String refreshToken;
    private long expiresIn; // Thời gian sống của access token (tính bằng giây)
    private long createdAt; // Thời gian tạo access token (tính bằng giây)
    private String tokenType;

    private UUID userId;
    private User.UserStatus status;
    private Set<String> roles;
    private Instant lastLoginAt;
    private String message;

    public static LoginResponse from(
        User user,
        String accessToken,
        String refreshToken,
        long expiresIn,
        long createdAt,
        Instant lastLoginAt,
        String message
    ) {
    return LoginResponse.builder()
            .accessToken(accessToken)
            .refreshToken(refreshToken)
            .expiresIn(expiresIn)
            .createdAt(createdAt)
            .tokenType("Bearer")
            .userId(user.getUserId())
            .status(user.getStatus())
            .roles(user.getRoles() == null
                    ? Set.of()
                    : user.getRoles().stream()
                            .map(role -> role.getCode())
                            .collect(Collectors.toSet()))
            .lastLoginAt(Instant.now())
            .message(message)
            .build();
    }
}
