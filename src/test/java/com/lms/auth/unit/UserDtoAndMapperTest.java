package com.lms.auth.unit;

import com.lms.auth.dto.mapper.UserMapper;
import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.AuditLogResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.AuditLog;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserDtoAndMapperTest {

    private static Validator validator;
    private final UserMapper userMapper = new UserMapper();

    @BeforeAll
    static void setUpValidator() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @Test
    @DisplayName("RegisterRequest validation - fail when missing required fields")
    void testRegisterRequestValidationFail() {
        RegisterRequest request = RegisterRequest.builder()
                .email("not-an-email")
                .password("")
                .fullName("")
                .build();

        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
        assertFalse(violations.isEmpty());
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("email")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("password")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("fullName")));
        assertTrue(violations.stream().anyMatch(v -> v.getPropertyPath().toString().equals("confirmPassword")));
    }

    @Test
    @DisplayName("RegisterRequest validation - pass with valid inputs")
    void testRegisterRequestValidationPass() {
        RegisterRequest request = RegisterRequest.builder()
                .fullName("Nguyen Van A")
                .email("user@example.com")
                .password("StrongPassword#1")
                .confirmPassword("StrongPassword#1")
                .build();

        Set<ConstraintViolation<RegisterRequest>> violations = validator.validate(request);
        assertTrue(violations.isEmpty());
    }

    @Test
    @DisplayName("LoginRequest validation - fail when blank")
    void testLoginRequestValidationFail() {
        LoginRequest request = LoginRequest.builder().build();
        Set<ConstraintViolation<LoginRequest>> violations = validator.validate(request);
        assertEquals(2, violations.size());
    }

    @Test
    @DisplayName("UserMapper - toUserResponse maps userId, roles, and profile correctly")
    void testUserMapperToUserResponse() {
        UUID userId = UUID.randomUUID();
        Role studentRole = Role.builder()
                .roleId(UUID.randomUUID())
                .code(Role.ROLE_STUDENT)
                .name("Học viên")
                .build();

        User user = User.builder()
                .userId(userId)
                .email("student@example.com")
                .passwordHash("$2a$12$secureBcryptHash")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of(studentRole))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        UserProfile profile = UserProfile.builder()
                .userId(userId)
                .fullName("Nguyen Van A")
                .bio("LMS Student")
                .avatarObjectKey("avatars/u1.png")
                .phoneNumber("0912345678")
                .build();

        UserResponse response = userMapper.toUserResponse(user, profile);

        assertNotNull(response);
        assertEquals(userId, response.getUserId());
        assertEquals("student@example.com", response.getEmail());
        assertEquals(User.UserStatus.ACTIVE, response.getStatus());
        assertEquals("Nguyen Van A", response.getFullName());
        assertEquals("Nguyen Van A", response.getUserName());
        assertEquals("0912345678", response.getPhoneNumber());
        assertEquals("LMS Student", response.getBio());
        assertEquals("avatars/u1.png", response.getAvatarUrl());
        assertTrue(response.getRoles().contains(Role.ROLE_STUDENT));
    }

    @Test
    @DisplayName("UserMapper - toUserSummary maps user info correctly for TokenResponse")
    void testUserMapperToUserSummary() {
        UUID userId = UUID.randomUUID();
        Role instructorRole = Role.builder()
                .roleId(UUID.randomUUID())
                .code(Role.ROLE_INSTRUCTOR)
                .name("Giảng viên")
                .build();

        User user = User.builder()
                .userId(userId)
                .email("teacher@example.com")
                .roles(Set.of(instructorRole))
                .build();

        UserProfile profile = UserProfile.builder()
                .userId(userId)
                .fullName("Tran Thi B")
                .build();

        TokenResponse.UserSummary summary = userMapper.toUserSummary(user, profile);

        assertNotNull(summary);
        assertEquals(userId, summary.getUserId());
        assertEquals("teacher@example.com", summary.getEmail());
        assertEquals("Tran Thi B", summary.getFullName());
        assertTrue(summary.getRoles().contains(Role.ROLE_INSTRUCTOR));
    }

    @Test
    @DisplayName("UserMapper - toAuditLogResponse maps audit log correctly")
    void testUserMapperToAuditLogResponse() {
        UUID auditId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        AuditLog log = AuditLog.builder()
                .auditLogId(auditId)
                .actorUserId(actorId)
                .action("LOGIN_SUCCEEDED")
                .ipAddress("192.168.1.100")
                .userAgent("Mozilla/5.0")
                .metadata("{\"loginMethod\":\"password\"}")
                .createdAt(Instant.now())
                .build();

        AuditLogResponse response = userMapper.toAuditLogResponse(log);

        assertNotNull(response);
        assertEquals(auditId, response.getAuditLogId());
        assertEquals(actorId, response.getActorUserId());
        assertEquals("LOGIN_SUCCEEDED", response.getAction());
        assertEquals("192.168.1.100", response.getIpAddress());
    }
}
