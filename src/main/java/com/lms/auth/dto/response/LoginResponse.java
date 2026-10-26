package com.lms.auth.dto.response;

import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Response DTO phản hồi kết quả đăng nhập tài khoản (POST /api/v1/auth/login).
 * Trả về HTTP 200 OK cùng ID tài khoản và trạng thái đăng nhập.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginResponse {

    private UUID userId;

    private User.UserStatus status;

    private String message;

    public static LoginResponse from(User user, String message) {
        return LoginResponse.builder()
                .userId(user.getUserId())
                .status(user.getStatus())
                .message(message)
                .build();
    }

    public static LoginResponse from(User user) {
        return from(user, "LOGIN_SUCCESSFUL");
    }
}
