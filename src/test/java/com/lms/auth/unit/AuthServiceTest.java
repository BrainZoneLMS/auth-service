package com.lms.auth.unit;

import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.entity.User;
import com.lms.auth.exception.EmailAlreadyExistsException;
import com.lms.auth.exception.PasswordMismatchException;
import com.lms.auth.repository.UserRepository;
import com.lms.auth.service.AuthService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("register - thành công trả về RegisterResponse với status PENDING_VERIFICATION")
    void testRegisterSuccess() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Nguyen Van A")
                .email("student@example.com")
                .password("Password123@")
                .confirmPassword("Password123@")
                .build();

        UUID generatedId = UUID.randomUUID();

        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123@")).thenReturn("$2a$10$hashedPassword");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setUserId(generatedId);
            return user;
        });

        RegisterResponse response = authService.register(request);

        assertNotNull(response);
        assertEquals(generatedId, response.getUserId());
        assertEquals(User.UserStatus.PENDING_VERIFICATION, response.getStatus());
        assertEquals("REGISTRATION_ACCEPTED", response.getMessage());

        verify(userRepository).existsByEmail("student@example.com");
        verify(passwordEncoder).encode("Password123@");
        verify(userRepository).save(any(User.class));
    }

    @Test
    @DisplayName("register - thất bại khi email đã tồn tại (ném EmailAlreadyExistsException)")
    void testRegisterDuplicateEmail() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Nguyen Van A")
                .email("student@example.com")
                .password("Password123@")
                .confirmPassword("Password123@")
                .build();

        when(userRepository.existsByEmail("student@example.com")).thenReturn(true);

        EmailAlreadyExistsException exception = assertThrows(EmailAlreadyExistsException.class, () -> authService.register(request));
        assertEquals("Email đã tồn tại: student@example.com", exception.getMessage());
    }

    @Test
    @DisplayName("register - thất bại khi mật khẩu xác nhận không khớp")
    void testRegisterPasswordMismatch() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Nguyen Van A")
                .email("student@example.com")
                .password("Password123@")
                .confirmPassword("DifferentPassword123@")
                .build();

        PasswordMismatchException exception = assertThrows(PasswordMismatchException.class, () -> authService.register(request));
        assertEquals("Mật khẩu xác nhận không khớp", exception.getMessage());
    }
}
