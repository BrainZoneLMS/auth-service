package com.lms.auth.unit;

import com.lms.auth.config.JwtTokenProvider;
import com.lms.auth.service.TokenBlacklistService;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;
    private byte[] secretBytes;
    private String validSecretBase64;

    @BeforeEach
    void setUp() {
        // Tạo secret key chuẩn 64 bytes (512 bits) cho thuật toán HS512
        secretBytes = new byte[64];
        Arrays.fill(secretBytes, (byte) 'k');
        validSecretBase64 = Base64.getEncoder().encodeToString(secretBytes);

        jwtTokenProvider = new JwtTokenProvider(validSecretBase64, mock(TokenBlacklistService.class));
    }

    @Test
    @DisplayName("generateToken - sinh JWT token hợp lệ với thuật toán HS512 và các claims mong đợi")
    void testGenerateTokenSuccess() throws Exception {
        UUID userId = UUID.randomUUID();
        Set<String> roles = Set.of("ROLE_STUDENT");

        String token = jwtTokenProvider.generateToken(userId, roles);

        assertNotNull(token);
        assertFalse(token.isBlank());

        // Token phải gồm 3 phần: Header.Payload.Signature
        String[] parts = token.split("\\.");
        assertEquals(3, parts.length);

        // Parse SignedJWT để xác thực nội dung
        SignedJWT signedJWT = SignedJWT.parse(token);

        // 1. Kiểm tra Header
        assertEquals(JWSAlgorithm.HS512, signedJWT.getHeader().getAlgorithm());

        // 2. Kiểm tra chữ ký HS512
        assertTrue(signedJWT.verify(new MACVerifier(secretBytes)), "Chữ ký JWT HS512 phải hợp lệ với secret key");

        // 3. Kiểm tra Claims trong Payload
        JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
        assertEquals(userId.toString(), claims.getSubject());
        assertEquals("lms-auth-service", claims.getIssuer());
        assertEquals(List.of("ROLE_STUDENT"), claims.getStringListClaim("roles"));
        assertEquals(0L, claims.getLongClaim("tokenVersion"));
        assertNotNull(claims.getIssueTime());
        assertNotNull(claims.getExpirationTime());
        assertTrue(claims.getExpirationTime().after(claims.getIssueTime()));
    }

    @Test
    @DisplayName("constructor - ném IllegalArgumentException khi secret key nhỏ hơn 64 bytes")
    void testConstructorWithShortSecretThrowsException() {
        // Tạo secret 32 bytes (nhỏ hơn yêu cầu tối thiểu 64 bytes của HS512)
        byte[] shortBytes = new byte[32];
        Arrays.fill(shortBytes, (byte) 's');
        String shortSecretBase64 = Base64.getEncoder().encodeToString(shortBytes);

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> new JwtTokenProvider(shortSecretBase64, mock(TokenBlacklistService.class))
        );

        assertEquals("JWT secret must be at least 64 bytes for HS512", ex.getMessage());
    }

    @Test
    @DisplayName("constructor - ném IllegalArgumentException khi secret không phải Base64 hợp lệ")
    void testConstructorWithInvalidBase64ThrowsException() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new JwtTokenProvider("!@#invalid_base64_string", mock(TokenBlacklistService.class))
        );
    }
}
