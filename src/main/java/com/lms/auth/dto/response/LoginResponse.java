package com.lms.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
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
 * Chuẩn hóa theo API Contract (CB-01 §3.1, DES-SRV-01 §5.4).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private String accessToken;
    private String refreshToken;

    @Builder.Default
    private long expiresIn = 900; // Thời gian sống của access token (tính bằng giây)

    private long createdAt; // Thời gian tạo access token (tính bằng giây)

    @Builder.Default
    private String tokenType = "Bearer";

    @Builder.Default
    private long refreshExpiresIn = 604800; // 7 ngày (giây)

    private TokenResponse.UserSummary user;

    // Backward-compatible fields
    private UUID userId;
    private User.UserStatus status;
    private Set<String> roles;
    private Instant lastLoginAt;
    private String message;

    @JsonProperty("id")
    public UUID getId() {
        return userId;
    }

    public static LoginResponse from(
        User user,
        String accessToken,
        String refreshToken,
        long expiresIn,
        long createdAt,
        Instant lastLoginAt,
        String message
    ) {
        Set<String> roleCodes = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .map(role -> role.getCode())
                        .collect(Collectors.toSet());

        TokenResponse.UserSummary userSummary = TokenResponse.UserSummary.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .fullName(null)
                .roles(roleCodes)
                .build();

        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .expiresIn(expiresIn)
                .createdAt(createdAt)
                .tokenType("Bearer")
                .refreshExpiresIn(604800L)
                .user(userSummary)
                .userId(user.getUserId())
                .status(user.getStatus())
                .roles(roleCodes)
                .lastLoginAt(lastLoginAt)
                .message(message)
                .build();
    }
}
