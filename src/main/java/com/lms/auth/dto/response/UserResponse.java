package com.lms.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Response DTO chi tiết người dùng (GET/PATCH /api/v1/users/me, GET /api/v1/admin/users/{userId}).
 * Tuyệt đối không để lộ mật khẩu, mã hash hoặc các secret nội bộ.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserResponse {

    private UUID userId;

    private String email;

    private User.UserStatus status;

    private String fullName;

    private String userName;

    private String phoneNumber;

    private String bio;

    private String avatarUrl;

    private Set<String> roles;

    private Instant createdAt;

    private Instant updatedAt;

    private Instant lastLoginAt;

    @JsonProperty("id")
    public UUID getId() {
        return userId;
    }

    @JsonProperty("id")
    public void setId(UUID id) {
        this.userId = id;
    }

    public String getUserName() {
        return userName != null ? userName : fullName;
    }

    public static UserResponse from(User user) {
        return UserResponse.builder()
                .userId(user.getUserId())
                .email(user.getEmail())
                .status(user.getStatus())
                .roles(
                        user.getRoles() == null
                                ? Set.of()
                                : user.getRoles().stream()
                                        .map(Role::getCode)
                                        .collect(java.util.stream.Collectors.toSet())
                )
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .build();
    }
}
