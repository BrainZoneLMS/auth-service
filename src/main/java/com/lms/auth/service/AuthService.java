package com.lms.auth.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.LoginResponse;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.entity.User;
import com.lms.auth.exception.EmailAlreadyExistsException;
import com.lms.auth.exception.InvalidCredentialsException;
import com.lms.auth.exception.PasswordMismatchException;
import com.lms.auth.repository.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public RegisterResponse register(RegisterRequest request) {
        // 1. Kiểm tra xác nhận mật khẩu khớp
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new PasswordMismatchException("Mật khẩu xác nhận không khớp");
        }

        // 2. Kiểm tra email đã tồn tại chưa
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException(
                "Email đã tồn tại: " + request.getEmail()
            );
        }

        // 3. Băm mật khẩu
        String hashedPassword = passwordEncoder.encode(request.getPassword());

        // 4. Tạo người dùng mới
        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(hashedPassword)
                .status(User.UserStatus.PENDING_VERIFICATION)
                .build();

        User savedUser = userRepository.save(user);

        // 5. Trả về thông tin kết quả đăng ký
        return RegisterResponse.from(savedUser);
    }

    public LoginResponse login(LoginRequest request) {
        // 1. Tìm người dùng theo email
        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new InvalidCredentialsException("Email hoặc mật khẩu không chính xác"));

        // 2. Kiểm tra mật khẩu
        if (passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            // 3. Trả về thông tin kết quả đăng nhập
            return LoginResponse.from(user);
        } else {
            throw new InvalidCredentialsException("Email hoặc mật khẩu không chính xác");
        }
    }
}
