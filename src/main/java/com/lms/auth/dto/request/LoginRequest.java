package com.lms.auth.dto.request;

import com.lms.auth.service.strategy.AuthType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO đăng nhập hệ thống (POST /api/v1/auth/login).
 * Không nhận ID từ client.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoginRequest {

    @NotBlank(message = "Email không được để trống")
    @Email(message = "Email không đúng định dạng")
    private String email;

    @NotBlank(message = "Mật khẩu không được để trống")
    private String password;

    /**
     * Phương thức xác thực (mặc định là EMAIL_PASSWORD).
     */
    @Builder.Default
    private AuthType authType = AuthType.EMAIL_PASSWORD;
}

