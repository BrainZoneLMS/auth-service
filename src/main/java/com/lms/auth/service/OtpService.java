package com.lms.auth.service;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpService {

    private final StringRedisTemplate redisTemplate;

    // Tái sử dụng SecureRandom để tối ưu hiệu năng
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final Duration OTP_TTL = Duration.ofMinutes(15);
    private static final long COOLDOWN_SECONDS = 60;

    public enum OtpType {
        REGISTER,
        PASSWORD_RESET,
        LOGIN_MFA
    }

    // Tạo và lưu mã OTP vào Redis kèm Cooldown chống spam
    public String createOtp(String email, OtpType otpType) {
        // 1. Kiểm tra Cooldown: nếu đang trong thời gian chờ 60s thì ném lỗi
        checkCooldown(email, otpType);

        // 2. Sinh mã 6 chữ số ngẫu nhiên an toàn
        String otp = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));

        // 3. Lưu OTP vào Redis với thời hạn 15 phút
        String redisKey = buildOtpKey(otpType, email);
        redisTemplate.opsForValue().set(redisKey, otp, OTP_TTL);

        // 4. Kích hoạt cờ Cooldown 60s -- sau 60s, người dùng mới có thể yêu cầu OTP mới
        setCooldown(email, otpType, COOLDOWN_SECONDS);

        log.info("OTP [{}] created for email: {} with type: {}", otp, email, otpType);
        return otp;
    }

    // Xác thực mã OTP người dùng gửi lên
    public boolean verifyOtp(String email, OtpType otpType, String inputOtp) {
        String redisKey = buildOtpKey(otpType, email);
        String cachedOtp = redisTemplate.opsForValue().get(redisKey);

        if (cachedOtp != null && cachedOtp.equals(inputOtp)) {
            // Xóa ngay mã OTP sau khi xác thực thành công (chống replay attack)
            redisTemplate.delete(redisKey);
            return true;
        }

        return false;
    }

    // Kiểm tra xem email có đang trong thời gian đếm ngược 60s hay không

    private void checkCooldown(String email, OtpType otpType) {
        String cooldownKey = buildCooldownKey(otpType, email);
        Long remainingSeconds = redisTemplate.getExpire(cooldownKey, TimeUnit.SECONDS);

        // Nếu key tồn tại và thời gian còn lại > 0
        if (remainingSeconds != null && remainingSeconds > 0) {
            throw new IllegalStateException(
                String.format("Vui lòng đợi %d giây trước khi yêu cầu mã mới.", remainingSeconds)
            );
            // Ghi chú: Bạn có thể thay bằng Custom Exception của dự án (ví dụ RateLimitException)
        }
    }

    // Đặt cờ Cooldown
    private void setCooldown(String email, OtpType otpType, long seconds) {
        String cooldownKey = buildCooldownKey(otpType, email);
        redisTemplate.opsForValue().set(cooldownKey, "1", Duration.ofSeconds(seconds));
    }

    private String buildOtpKey(OtpType type, String email) {
        return String.format("otp:%s:%s", type.name(), email.toLowerCase());
    }

    private String buildCooldownKey(OtpType type, String email) {
        return String.format("otp:cooldown:%s:%s", type.name(), email.toLowerCase());
    }
}