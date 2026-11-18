package com.lms.auth.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.lms.auth.dto.request.TokenIntrospectRequest;
import com.lms.auth.dto.response.TokenIntrospectResponse;
import com.lms.auth.service.AuthService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller cung cấp API nội bộ xác thực và thẩm định token cho API Gateway và Microservices nội bộ (CB-01 §3.2, DES-SRV-01 §5.2).
 */
@RestController
@RequestMapping({"/internal/auth", "/api/internal/auth"})
@RequiredArgsConstructor
public class InternalAuthController {

    private final AuthService authService;

    /**
     * Thẩm định trạng thái hiệu lực của Access Token và kiểm tra Redis Blacklist (POST /internal/auth/introspect).
     * Chuẩn hóa theo RFC 7662 OAuth 2.0 Token Introspection.
     */
    @PostMapping("/introspect")
    public ApiResponse<TokenIntrospectResponse> introspectToken(@Valid @RequestBody TokenIntrospectRequest request) {
        TokenIntrospectResponse response = authService.introspectToken(request.getToken());
        return ApiResponse.ok(response);
    }
}
