package com.lms.auth.service;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

@Service
public class TokenBlacklistService {

    private static final String BLACKLIST_KEY_PREFIX = "blacklist:";
    private static final String TOKEN_VERSION_KEY_PREFIX = "token-version:";

    private final StringRedisTemplate redisTemplate;

    public TokenBlacklistService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // Kiểm tra JTI có nằm trong blacklist không
    public boolean exists(String jti) {
        return Boolean.TRUE.equals(
            redisTemplate.hasKey(BLACKLIST_KEY_PREFIX + jti)
        );
    }

    public long getTokenVersion(UUID userId) {
        String version = redisTemplate.opsForValue().get(TOKEN_VERSION_KEY_PREFIX + userId);
        return version == null ? 0L : Long.parseLong(version);
    }

    public boolean isTokenVersionCurrent(UUID userId, long tokenVersion) {
        return getTokenVersion(userId) == tokenVersion;
    }

    public void invalidateAllAccessTokens(UUID userId) {
        Long version = redisTemplate.opsForValue().increment(TOKEN_VERSION_KEY_PREFIX + userId);
        if (version == null) {
            throw new IllegalStateException("Không thể tăng phiên bản token của người dùng");
        }
    }

    public String getOtp(String email, String otp) {
        String redisKey = "password_reset_otp:" + otp;
        // Lấy OTP từ Redis
        String userIdStr = redisTemplate.opsForValue().get(redisKey);
        if (userIdStr == null) {
            return null;
        }
        // Kiểm tra OTP thuộc email nào
        String storedEmail = redisTemplate.opsForValue()
                .get("password_reset_email:" + otp);

        if (storedEmail == null || !storedEmail.equalsIgnoreCase(email)) {
            return null;
        }
        // OTP hợp lệ -> Xóa Redis
        redisTemplate.delete(redisKey);
        redisTemplate.delete("password_reset_email:" + otp);

        return userIdStr;
    }

    // Lưu JTI vào Redis với TTL
    public void invalidate(String jti, Instant expiryTime) {

        long ttl = Duration.between(
            Instant.now(), expiryTime
        ).getSeconds();

        if (ttl > 0) {
            redisTemplate.opsForValue().set(
                BLACKLIST_KEY_PREFIX + jti,
                "invalidated",
                Duration.ofSeconds(ttl)
            );
        }
    }
}
