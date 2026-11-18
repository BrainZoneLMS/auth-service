package com.lms.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO thẩm định token cho API Gateway và Microservices nội bộ (POST /internal/auth/introspect).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenIntrospectRequest {

    @NotBlank(message = "Token không được để trống")
    private String token;
}
