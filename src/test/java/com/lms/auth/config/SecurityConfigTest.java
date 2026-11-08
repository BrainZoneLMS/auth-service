package com.lms.auth.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import com.lms.auth.service.TokenBlacklistService;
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
