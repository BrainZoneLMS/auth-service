package com.lms.auth.service.strategy;

import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.entity.User;
import com.lms.auth.exception.AccountLockedException;
import com.lms.auth.exception.InvalidCredentialsException;
import com.lms.auth.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Chiến lược xác thực tài khoản qua Email và Mật khẩu truyền thống (BCrypt).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PasswordAuthStrategy implements AuthStrategy {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public AuthType getSupportedType() {
        return AuthType.EMAIL_PASSWORD;
    }

    @Override
    public User authenticate(LoginRequest request) {
        log.debug("Bắt đầu xác thực mật khẩu cho email: {}", request.getEmail());

        // 1. Tìm user theo email (không phân biệt hoa/thường qua cột citext trong PostgreSQL)
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> {
                    log.warn("Đăng nhập thất bại: Không tìm thấy tài khoản với email: {}", request.getEmail());
                    return new InvalidCredentialsException("Tài khoản hoặc mật khẩu không chính xác");
                });

        // 2. Kiểm tra trạng thái tài khoản (BR-AUTH-03)
        if (user.getStatus() == User.UserStatus.LOCKED) {
            log.warn("Đăng nhập thất bại: Tài khoản bị khóa với user_id: {}", user.getUserId());
            throw new AccountLockedException("Tài khoản của bạn đã bị khóa. Vui lòng liên hệ quản trị viên");
        }

        // 3. So khớp mật khẩu với BCrypt hash
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            log.warn("Đăng nhập thất bại: Sai mật khẩu với user_id: {}", user.getUserId());
            throw new InvalidCredentialsException("Tài khoản hoặc mật khẩu không chính xác");
        }

        log.info("Xác thực mật khẩu thành công cho user_id: {}", user.getUserId());
        return user;
    }
}
