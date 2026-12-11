package com.lms.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.test.util.ReflectionTestUtils;

import com.lms.auth.service.TokenBlacklistService;
import com.lms.common.context.filter.GatewayIdentityFilter;
import com.lms.common.context.jwt.JwtTokenDecoder;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

class SecurityConfigTest {

    private static final String SECRET_KEY = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";

    private TokenBlacklistService tokenBlacklistService;
    private JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        tokenBlacklistService = mock(TokenBlacklistService.class);
        SecurityConfig securityConfig = new SecurityConfig();
        ReflectionTestUtils.setField(securityConfig, "secretKey", SECRET_KEY);
        jwtDecoder = securityConfig.jwtDecoder(tokenBlacklistService);
    }

    @Test
    void decodeRejectsBlacklistedToken() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = createToken(userId, "logged-out-token", 0L);
        when(tokenBlacklistService.exists("logged-out-token")).thenReturn(true);

        assertThrows(JwtException.class, () -> jwtDecoder.decode(token));
    }

    @Test
    void decodeAcceptsTokenNotInBlacklist() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = createToken(userId, "active-token", 0L);
        when(tokenBlacklistService.exists("active-token")).thenReturn(false);
        when(tokenBlacklistService.isTokenVersionCurrent(userId, 0L)).thenReturn(true);

        Jwt decoded = jwtDecoder.decode(token);

        assertEquals("active-token", decoded.getId());
    }

    @Test
    void decodeRejectsTokenFromPreviousUserVersion() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = createToken(userId, "old-session-token", 0L);
        when(tokenBlacklistService.isTokenVersionCurrent(userId, 0L)).thenReturn(false);

        assertThrows(JwtException.class, () -> jwtDecoder.decode(token));
    }

    @Test
    void bearerTokenResolver_IgnoresTokenOnLoginButResolvesOnProtectedEndpoints() {
        SecurityConfig securityConfig = new SecurityConfig();
        BearerTokenResolver resolver = securityConfig.bearerTokenResolver();

        MockHttpServletRequest loginRequest = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        loginRequest.addHeader("Authorization", "Bearer stale.expired.token");
        assertNull(resolver.resolve(loginRequest));

        MockHttpServletRequest logoutRequest = new MockHttpServletRequest("POST", "/api/v1/auth/logout");
        logoutRequest.addHeader("Authorization", "Bearer active.token");
        assertEquals("active.token", resolver.resolve(logoutRequest));

        MockHttpServletRequest meRequest = new MockHttpServletRequest("GET", "/api/v1/users/me");
        meRequest.addHeader("Authorization", "Bearer active.token");
        assertEquals("active.token", resolver.resolve(meRequest));
    }

    @Test
    void gatewayIdentityFilter_SkipsStaleBearerValidationOnLogin() throws Exception {
        SecurityConfig securityConfig = new SecurityConfig();
        GatewayIdentityFilter filter = securityConfig.gatewayIdentityFilter(new JwtTokenDecoder(SECRET_KEY));

        MockHttpServletRequest loginRequest = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        loginRequest.addHeader("Authorization", "Bearer invalid.expired.token");
        MockHttpServletResponse loginResponse = new MockHttpServletResponse();
        FilterChain loginChain = mock(FilterChain.class);

        filter.doFilter(loginRequest, loginResponse, loginChain);

        verify(loginChain).doFilter(loginRequest, loginResponse);
        assertEquals(200, loginResponse.getStatus());

        MockHttpServletRequest protectedRequest = new MockHttpServletRequest("GET", "/api/v1/users/me");
        protectedRequest.addHeader("Authorization", "Bearer invalid.expired.token");
        MockHttpServletResponse protectedResponse = new MockHttpServletResponse();
        FilterChain protectedChain = mock(FilterChain.class);

        filter.doFilter(protectedRequest, protectedResponse, protectedChain);

        assertEquals(401, protectedResponse.getStatus());
    }

    private String createToken(UUID userId, String jti, long tokenVersion) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
            .subject(userId.toString())
            .jwtID(jti)
            .claim("tokenVersion", tokenVersion)
            .issueTime(new Date())
            .expirationTime(Date.from(Instant.now().plusSeconds(60)))
            .build();
        SignedJWT signedJWT = new SignedJWT(
            new JWSHeader(JWSAlgorithm.HS512),
            claims
        );
        signedJWT.sign(new MACSigner(SECRET_KEY.getBytes(StandardCharsets.UTF_8)));
        return signedJWT.serialize();
    }
}
