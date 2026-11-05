
package com.lms.auth.config;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Date;
import java.util.Set;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.lms.auth.service.TokenBlacklistService;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.JWSVerifier;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

/**
   Quản lý vòng đời JSON Web Token (JWT).
 
   JWT gồm 3 phần:
   1. Header: thuật toán ký và loại token.
   2. Payload: thông tin người dùng và các claims.
   3. Signature: chữ ký xác minh tính toàn vẹn của token.
  
   Sử dụng Nimbus JOSE + JWT với thuật toán HS512.
 */
@Component
public class JwtTokenProvider {

    private final String SECRET_KEY;
    private final TokenBlacklistService tokenBlacklistService;

    public JwtTokenProvider(
            @Value("${lms.jwt.secret-key:${jwt.secret:}}") String secret, TokenBlacklistService tokenBlacklistService) {

        this.tokenBlacklistService = tokenBlacklistService;
        byte[] keyBytes;
        try {
            byte[] decoded = Base64.getDecoder().decode(secret);
            keyBytes = (decoded.length >= 64) ? decoded : secret.getBytes();
        } catch (IllegalArgumentException e) {
            keyBytes = secret.getBytes();
        }

        this.SECRET_KEY = new String(keyBytes);

        // HS512 yêu cầu khóa tối thiểu 64 bytes (512 bits).
        if (this.SECRET_KEY.length() < 64) {
            throw new IllegalArgumentException("JWT secret must be at least 64 bytes for HS512");
        }
    }

    public String generateToken(UUID userId, Set<String>roles) {
        try {
            // 1. HEADER: xác định thuật toán ký JWT.
            JWSHeader header = new JWSHeader(JWSAlgorithm.HS512);

            // 2. PAYLOAD: xây dựng các claims của JWT.
            Date now = new Date();
            Date expiration = new Date(
                    now.getTime() + 15 * 60 * 1000L
            );

            // Tạo claims cho JWT. JWTClaimsSet.Builder đối tượng chứa tập hợp các claims.
            JWTClaimsSet claimsSet = new JWTClaimsSet.Builder() 
                    .subject(userId.toString())
                    .issuer("lms-auth-service")
                    .claim("roles", roles)
                    .claim("tokenVersion", tokenBlacklistService.getTokenVersion(userId))
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(now)
                    .expirationTime(expiration)
                    .build();

            // Chuyển claims thành Payload.
            Payload payload = new Payload(claimsSet.toJSONObject());

            // 3. TẠO JWT: kết hợp Header và Payload.
            JWSObject jwsObject = new JWSObject(header,payload);

            // 4. SIGNATURE: ký Header và Payload bằng secret key.
            jwsObject.sign(new MACSigner(SECRET_KEY.getBytes()));

            // 5. Xuất JWT thành chuỗi Header.Payload.Signature.
            return jwsObject.serialize();

        } catch (JOSEException e) {
            throw new IllegalStateException("Cannot sign JWT", e);
        }
    }
    public JWTClaimsSet decodeToken(String token) {
        try {
            JWSObject jwsObject = JWSObject.parse(token);
            Payload payload = jwsObject.getPayload();
            return JWTClaimsSet.parse(payload.toJSONObject());
        } catch (Exception e) {
            throw new IllegalArgumentException("Invalid JWT token", e);
        }
    }

    public SignedJWT verifyToken(String token, boolean isRefresh)
            throws JOSEException, java.text.ParseException {

        JWSVerifier verifier = new MACVerifier(
            SECRET_KEY.getBytes(StandardCharsets.UTF_8)
        );

        SignedJWT signedJWT = SignedJWT.parse(token);

        Date expiryTime = signedJWT
                .getJWTClaimsSet()
                .getExpirationTime();

        var verified = signedJWT.verify(verifier);

        if (!(verified
                && expiryTime != null
                && expiryTime.after(new Date()))) {

            throw new IllegalArgumentException("Token không hợp lệ hoặc đã hết hạn");
        }

        String jti = signedJWT
                .getJWTClaimsSet()
                .getJWTID();

        JWTClaimsSet claims = signedJWT.getJWTClaimsSet();
        Long tokenVersion = claims.getLongClaim("tokenVersion");
        long currentTokenVersion = tokenVersion == null ? 0L : tokenVersion;
        UUID userId = UUID.fromString(claims.getSubject());

        if (jti == null
                || tokenBlacklistService.exists(jti)
                || !tokenBlacklistService.isTokenVersionCurrent(userId, currentTokenVersion)) {
            throw new IllegalArgumentException("Token đã bị vô hiệu hóa");
        }

        return signedJWT;
    }
}
