package com.lms.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;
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

    @Builder.Default
    private String tokenType = "Bearer";

    @Builder.Default
    private long expiresIn = 900; // Thời gian sống của access token (tính bằng giây)

    private String refreshToken;

    @Builder.Default
    private long refreshExpiresIn = 604800; // 7 ngày (giây)

    private TokenResponse.UserSummary user;

    @JsonIgnore
    public UUID getUserId() {
        return user != null ? user.getUserId() : null;
    }

    @JsonIgnore
    public UUID getId() {
        return getUserId();
    }

    public static LoginResponse from(
        User user,
        String accessToken,
        String refreshToken,
        long expiresIn
    ) {
        return from(user, null, accessToken, refreshToken, expiresIn);
    }

    public static LoginResponse from(
        User user,
        String fullName,
        String accessToken,
        String refreshToken,
        long expiresIn
    ) {
        Set<String> roleCodes = user.getRoles() == null
                ? Set.of()
                : user.getRoles().stream()
                        .map(Role::getCode)
                        .collect(Collectors.toSet());

        TokenResponse.UserSummary userSummary = TokenResponse.UserSummary.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .fullName(fullName)
                .roles(roleCodes)
                .build();

        return LoginResponse.builder()
                .accessToken(accessToken)
                .tokenType("Bearer")
                .expiresIn(expiresIn)
                .refreshToken(refreshToken)
                .refreshExpiresIn(604800L)
                .user(userSummary)
                .build();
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
        return from(user, accessToken, refreshToken, expiresIn);
    }

    public static class LoginResponseBuilder {
        public LoginResponseBuilder userId(UUID userId) {
            return this;
        }

        public LoginResponseBuilder createdAt(long createdAt) {
            return this;
        }
    }
}
