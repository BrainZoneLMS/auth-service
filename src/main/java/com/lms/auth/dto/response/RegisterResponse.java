package com.lms.auth.dto.response;

import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

/**
 * Response DTO phản hồi kết quả đăng ký tài khoản (POST /api/v1/auth/register).
 * Trả về HTTP 201 Created cùng ID tài khoản và trạng thái chờ kích hoạt.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterResponse {

    private UUID userId;

    private User.UserStatus status;

    private String message;

    public static RegisterResponse from(User user, String message) {
        return RegisterResponse.builder()
                .userId(user.getUserId())
                .status(user.getStatus())
                .message(message)
                .build();
    }

    public static RegisterResponse from(User user) {
        return from(user, "REGISTRATION_ACCEPTED");
    }
}
