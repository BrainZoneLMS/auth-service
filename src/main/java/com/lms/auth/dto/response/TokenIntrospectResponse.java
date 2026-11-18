package com.lms.auth.dto.response;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO kết quả thẩm định token theo chuẩn OAuth 2.0 Token Introspection RFC 7662 (POST /internal/auth/introspect).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenIntrospectResponse {

    private boolean active;
    private UUID userId;
    private String email;
    private List<String> roles;
    private Instant expiresAt;
    private String jti;
    private String message;
}
