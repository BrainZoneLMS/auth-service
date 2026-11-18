package com.lms.auth.unit;

import com.lms.auth.controller.InternalAuthController;
import com.lms.auth.dto.request.TokenIntrospectRequest;
import com.lms.auth.dto.response.TokenIntrospectResponse;
import com.lms.auth.service.AuthService;
import com.lms.common.dto.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalAuthControllerTest {

    @Mock
    private AuthService authService;

    @InjectMocks
    private InternalAuthController internalAuthController;

    @Test
    @DisplayName("introspectToken - trả về ApiResponse bao bọc TokenIntrospectResponse theo chuẩn RFC 7662")
    void introspectToken_ReturnsIntrospectResponse() {
        String token = "valid-jwt-token";
        UUID userId = UUID.randomUUID();
        TokenIntrospectResponse mockResponse = TokenIntrospectResponse.builder()
                .active(true)
                .userId(userId)
                .email("student@lms.com")
                .roles(List.of("ROLE_STUDENT"))
                .expiresAt(Instant.now().plusSeconds(900))
                .jti(UUID.randomUUID().toString())
                .message("Token hợp lệ")
                .build();

        when(authService.introspectToken(token)).thenReturn(mockResponse);

        ApiResponse<TokenIntrospectResponse> response = internalAuthController.introspectToken(
                TokenIntrospectRequest.builder().token(token).build());

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertTrue(response.getData().isActive());
        assertEquals(userId, response.getData().getUserId());
        assertEquals("student@lms.com", response.getData().getEmail());
    }
}
