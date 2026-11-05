package com.lms.auth.dto.request;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO gia hạn phiên làm việc (POST /api/v1/auth/refresh-token).
 * Hỗ trợ nhận cả tên trường 'refreshToken' (chuẩn spec) và 'token' (tương thích ngược).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefreshTokenRequest {

    @NotBlank(message = "Refresh token không được để trống")
    @JsonProperty("refreshToken")
    @JsonAlias({"refreshToken", "token"})
    private String refreshToken;

    public String getToken() {
        return this.refreshToken;
    }

    public void setToken(String token) {
        this.refreshToken = token;
    }
}

