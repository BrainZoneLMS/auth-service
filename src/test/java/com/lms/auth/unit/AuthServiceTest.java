package com.lms.auth.unit;

import com.lms.auth.config.JwtTokenProvider;
import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.LogoutRequest;
import com.lms.auth.dto.request.RefreshTokenRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.LoginResponse;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.entity.PasswordReset;
import com.lms.auth.entity.RefreshToken;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.exception.EmailAlreadyExistsException;
import com.lms.auth.exception.InvalidCredentialsException;
import com.lms.auth.exception.PasswordMismatchException;
import com.lms.auth.repository.PasswordResetRepository;
import com.lms.auth.repository.RefreshTokenRepository;
import com.lms.auth.repository.RoleRepository;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.AuditLogService;
import com.lms.auth.service.CaptchaService;
import com.lms.auth.service.OtpService;
import com.lms.auth.service.OutboxEventPublisher;
import com.lms.auth.service.TokenBlacklistService;
import com.lms.common.event.EventType;
import com.lms.common.exception.UnauthorizedException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.util.Date;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import org.mockito.ArgumentCaptor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordResetRepository passwordResetRepository;

    @Mock
    private UserProfileRepository userProfileRepository;

    @Mock
    private TokenBlacklistService tokenBlacklistService;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private OutboxEventPublisher outboxEventPublisher;

    @Mock
    private OtpService otpService;

    @Mock
    private CaptchaService captchaService;

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private AuthService authService;

    @Test
    @DisplayName("createResetToken - dùng lại token còn hạn mà không tạo token mới")
    void testCreateResetTokenReusesActiveToken() {
        String email = "student@example.com";
        UUID userId = UUID.randomUUID();
        String activeToken = "existing-reset-token";
        User user = User.builder()
                .userId(userId)
                .email(email)
                .build();
        PasswordReset passwordReset = PasswordReset.builder()
                .passwordResetId(UUID.randomUUID())
                .userId(userId)
                .tokenHash(activeToken)
                .status(PasswordReset.ResetStatus.ACTIVE)
                .expiresAt(Instant.now().plus(10, ChronoUnit.MINUTES))
                .build();

        when(userRepository.findByEmailForUpdate(email)).thenReturn(Optional.of(user));
        when(passwordResetRepository.findFirstByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(userId), eq(PasswordReset.ResetStatus.ACTIVE), any(Instant.class)))
                .thenReturn(Optional.of(passwordReset));

        String returnedToken = authService.createResetToken(email);

        assertEquals(activeToken, returnedToken);
        verify(passwordResetRepository, never()).save(any(PasswordReset.class));
        verify(auditLogService).record(
                isNull(),
                eq(userId),
                eq("PASSWORD_RESET_REQUESTED"),
                eq("AUTH"),
                eq(email),
                any()
        );
    }

    @Test
    @DisplayName("createResetToken - tạo mới reset token khi chưa có token active")
    void testCreateResetTokenCreatesNewToken() {
        String email = "student@example.com";
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .userId(userId)
                .email(email)
                .build();

        when(userRepository.findByEmailForUpdate(email)).thenReturn(Optional.of(user));
        when(passwordResetRepository.findFirstByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(userId), eq(PasswordReset.ResetStatus.ACTIVE), any(Instant.class)))
                .thenReturn(Optional.empty());

        String returnedToken = authService.createResetToken(email);

        assertNotNull(returnedToken);
        ArgumentCaptor<PasswordReset> resetCaptor = ArgumentCaptor.forClass(PasswordReset.class);
        verify(passwordResetRepository).save(resetCaptor.capture());
        assertNotNull(resetCaptor.getValue().getExpiresAt());
        assertTrue(resetCaptor.getValue().getExpiresAt().isAfter(Instant.now()), "PasswordReset phải có hạn trong tương lai");

        verify(auditLogService).record(
                isNull(),
                eq(userId),
                eq("PASSWORD_RESET_REQUESTED"),
                eq("AUTH"),
                eq(email),
                any()
        );
    }

    @Test
    @DisplayName("forgotPassword - thành công gọi OtpService và gửi Outbox Event OTP_SENT")
    void testForgotPasswordSuccess() {
        String email = "student@example.com";
        UUID userId = UUID.randomUUID();
        User mockUser = User.builder().userId(userId).email(email).build();
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));
        when(otpService.createOtp(email, OtpService.OtpType.PASSWORD_RESET)).thenReturn("123456");

        authService.forgotPassword(email);

        verify(otpService).createOtp(email, OtpService.OtpType.PASSWORD_RESET);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventPublisher).enqueue(eq("User"), eq(userId), eq(EventType.OTP_SENT), isNull(), payloadCaptor.capture());
        assertEquals(email, payloadCaptor.getValue().get("email"));
        assertEquals("123456", payloadCaptor.getValue().get("otp"));
        assertEquals("PASSWORD_RESET", payloadCaptor.getValue().get("otpType"));
    }

    @Test
    @DisplayName("forgotPassword - thất bại khi email không tồn tại")
    void testForgotPasswordUserNotFound() {
        String email = "notfound@example.com";
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> authService.forgotPassword(email));
        verifyNoInteractions(otpService, outboxEventPublisher);
    }

    @Test
    @DisplayName("resendOtp - thành công gọi OtpService sau khi kiểm tra user và gửi Outbox Event")
    void testResendOtpSuccess() {
        String email = "student@example.com";
        UUID userId = UUID.randomUUID();
        User mockUser = User.builder().userId(userId).email(email).build();
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));
        when(otpService.createOtp(email, OtpService.OtpType.PASSWORD_RESET)).thenReturn("654321");

        authService.resendOtp(email, OtpService.OtpType.PASSWORD_RESET);

        verify(otpService).createOtp(email, OtpService.OtpType.PASSWORD_RESET);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> payloadCaptor = ArgumentCaptor.forClass(Map.class);
        verify(outboxEventPublisher).enqueue(eq("User"), eq(userId), eq(EventType.OTP_SENT), isNull(), payloadCaptor.capture());
        assertEquals(email, payloadCaptor.getValue().get("email"));
        assertEquals("654321", payloadCaptor.getValue().get("otp"));
        assertEquals("PASSWORD_RESET", payloadCaptor.getValue().get("otpType"));
    }

    @Test
    @DisplayName("resendOtp - thất bại khi email không tồn tại và không tạo OTP trong Redis")
    void testResendOtpUserNotFound() {
        String email = "notfound@example.com";
        when(userRepository.findByEmail(email)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> authService.resendOtp(email, OtpService.OtpType.PASSWORD_RESET));
        verifyNoInteractions(otpService, outboxEventPublisher);
    }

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
        Role mockRole = Role.builder()
                .roleId(UUID.randomUUID())
                .code("ROLE_STUDENT")
                .name("Student")
                .build();

        when(userRepository.existsByEmail("student@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123@")).thenReturn("$2a$10$hashedPassword");
        when(roleRepository.findByCode("ROLE_STUDENT")).thenReturn(Optional.of(mockRole));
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
        verify(roleRepository).findByCode("ROLE_STUDENT");
        verify(userRepository).save(any(User.class));

        ArgumentCaptor<UserProfile> profileCaptor = ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        assertEquals("Nguyen Van A", profileCaptor.getValue().getFullName());
    }

    @Test
    @DisplayName("register - thành công khi truyền userName và phoneNumber lưu đúng vào UserProfile thay vì mặc định new_user")
    void testRegisterWithUserNameAndPhoneNumber() {
        RegisterRequest request = RegisterRequest.builder()
                .userName("johndoe")
                .phoneNumber("0912345678")
                .email("john@example.com")
                .password("Password123@")
                .confirmPassword("Password123@")
                .build();

        UUID generatedId = UUID.randomUUID();
        Role mockRole = Role.builder()
                .roleId(UUID.randomUUID())
                .code("ROLE_STUDENT")
                .name("Student")
                .build();

        when(userRepository.existsByEmail("john@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Password123@")).thenReturn("$2a$10$hashedPassword");
        when(roleRepository.findByCode("ROLE_STUDENT")).thenReturn(Optional.of(mockRole));
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setUserId(generatedId);
            return user;
        });

        RegisterResponse response = authService.register(request);

        assertNotNull(response);
        assertEquals(generatedId, response.getUserId());

        ArgumentCaptor<UserProfile> profileCaptor = ArgumentCaptor.forClass(UserProfile.class);
        verify(userProfileRepository).save(profileCaptor.capture());
        assertEquals("johndoe", profileCaptor.getValue().getFullName());
        assertEquals("0912345678", profileCaptor.getValue().getPhoneNumber());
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

    @Test
    @DisplayName("login - thành công trả về LoginResponse với access token và refresh token")
    void testLoginSuccess() {
        LoginRequest request = LoginRequest.builder()
                .email("student@example.com")
                .password("Password123@")
                .build();

        UUID userId = UUID.randomUUID();
        User mockUser = User.builder()
                .userId(userId)
                .email("student@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .build();

        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("Password123@", "$2a$10$hashedPassword")).thenReturn(true);
        when(jwtTokenProvider.generateToken(userId, Set.of())).thenReturn("mock.jwt.token");

        LoginResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("mock.jwt.token", response.getAccessToken());
        assertNotNull(response.getRefreshToken());
        assertEquals(userId, response.getUserId());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("login - thất bại khi sai mật khẩu (ném InvalidCredentialsException)")
    void testLoginInvalidPassword() {
        LoginRequest request = LoginRequest.builder()
                .email("student@example.com")
                .password("WrongPassword")
                .build();

        User mockUser = User.builder()
                .userId(UUID.randomUUID())
                .email("student@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .status(User.UserStatus.ACTIVE)
                .build();

        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("WrongPassword", "$2a$10$hashedPassword")).thenReturn(false);

        assertThrows(InvalidCredentialsException.class, () -> authService.login(request));
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("logout - blacklists access token and revokes refresh token family")
    void testLogoutRevokesTokens() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();
        String jti = UUID.randomUUID().toString();
        Instant expiry = Instant.now().plus(15, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        SignedJWT signedAccessToken = createSignedAccessToken(userId, jti, expiry);
        String rawRefreshToken = UUID.randomUUID().toString();
        RefreshToken currentToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .familyId(familyId)
                .tokenHash(RefreshToken.hashToken(rawRefreshToken))
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();
        RefreshToken siblingToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .familyId(familyId)
                .tokenHash("sibling-hash")
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();
        when(jwtTokenProvider.verifyToken("access-token", false)).thenReturn(signedAccessToken);
        when(refreshTokenRepository.findByTokenHash(RefreshToken.hashToken(rawRefreshToken)))
                .thenReturn(Optional.of(currentToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId))
                .thenReturn(List.of(currentToken, siblingToken));

        authService.logout(LogoutRequest.builder()
                .token("access-token")
                .refreshToken(rawRefreshToken)
                .build());

        assertEquals(RefreshToken.TokenStatus.REVOKED, currentToken.getStatus());
        assertEquals(RefreshToken.TokenStatus.REVOKED, siblingToken.getStatus());
        verify(refreshTokenRepository).saveAllAndFlush(any());
        verify(tokenBlacklistService).invalidate(jti, expiry);
    }

    @Test
    @DisplayName("logout - allSessions revokes every refresh and access token for the user")
    void testLogoutRevokesAllSessions() throws Exception {
        UUID userId = UUID.randomUUID();
        String jti = UUID.randomUUID().toString();
        Instant expiry = Instant.now().plus(15, ChronoUnit.MINUTES).truncatedTo(ChronoUnit.SECONDS);
        SignedJWT signedAccessToken = createSignedAccessToken(userId, jti, expiry);
        RefreshToken sessionToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .familyId(UUID.randomUUID())
                .tokenHash("session-hash")
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();
        when(jwtTokenProvider.verifyToken("access-token", false)).thenReturn(signedAccessToken);
        when(refreshTokenRepository.findAllByUserId(userId)).thenReturn(List.of(sessionToken));

        authService.logout(LogoutRequest.builder()
                .token("access-token")
                .allSessions(true)
                .build());

        assertEquals(RefreshToken.TokenStatus.REVOKED, sessionToken.getStatus());
        verify(refreshTokenRepository).saveAllAndFlush(any());
        verify(tokenBlacklistService).invalidateAllAccessTokens(userId);
        verify(tokenBlacklistService).invalidate(jti, expiry);
    }

    @Test
    @DisplayName("refreshToken - thành công thực hiện token rotation và trả về token mới")
    void testRefreshTokenSuccess() {
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = RefreshToken.hashToken(rawToken);
        UUID userId = UUID.randomUUID();
        UUID familyId = UUID.randomUUID();

        RefreshToken existingToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .familyId(familyId)
                .tokenHash(tokenHash)
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();

        User mockUser = User.builder()
                .userId(userId)
                .email("student@example.com")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .build();

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken(rawToken)
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(existingToken));
        when(userRepository.findById(userId)).thenReturn(Optional.of(mockUser));
        when(jwtTokenProvider.generateToken(userId, Set.of())).thenReturn("mock.new.access.token");
        when(refreshTokenRepository.save(any(RefreshToken.class))).thenAnswer(inv -> {
            RefreshToken t = inv.getArgument(0);
            if (t.getRefreshTokenId() == null) {
                t.setRefreshTokenId(UUID.randomUUID());
            }
            return t;
        });

        TokenResponse response = authService.refreshToken(request);

        assertNotNull(response);
        assertEquals("mock.new.access.token", response.getAccessToken());
        assertNotNull(response.getRefreshToken());
        assertEquals(RefreshToken.TokenStatus.ROTATED, existingToken.getStatus());
        assertNotNull(existingToken.getReplacedById());
    }

    @Test
    @DisplayName("refreshToken - thất bại khi token không tồn tại (ném UnauthorizedException)")
    void testRefreshTokenNotFound() {
        String rawToken = "non-existent-token";
        String tokenHash = RefreshToken.hashToken(rawToken);

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken(rawToken)
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.empty());

        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(request));
    }

    @Test
    @DisplayName("refreshToken - phát hiện reuse khi token đã ROTATED (thu hồi cả family)")
    void testRefreshTokenReuseDetection() {
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = RefreshToken.hashToken(rawToken);
        UUID familyId = UUID.randomUUID();

        RefreshToken rotatedToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .familyId(familyId)
                .tokenHash(tokenHash)
                .status(RefreshToken.TokenStatus.ROTATED)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();

        RefreshToken activeTokenInFamily = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(rotatedToken.getUserId())
                .familyId(familyId)
                .tokenHash("another-hash")
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken(rawToken)
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(rotatedToken));
        when(refreshTokenRepository.findAllByFamilyId(familyId)).thenReturn(List.of(rotatedToken, activeTokenInFamily));

        assertThrows(UnauthorizedException.class, () -> authService.refreshToken(request));
        assertEquals(RefreshToken.TokenStatus.REVOKED, activeTokenInFamily.getStatus());
        verify(refreshTokenRepository).saveAll(any());
    }

    @Test
    @DisplayName("refreshToken - thất bại khi token đã hết hạn (ném UnauthorizedException với TOKEN_EXPIRED)")
    void testRefreshTokenExpired() {
        String rawToken = UUID.randomUUID().toString();
        String tokenHash = RefreshToken.hashToken(rawToken);

        RefreshToken expiredToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .familyId(UUID.randomUUID())
                .tokenHash(tokenHash)
                .status(RefreshToken.TokenStatus.ACTIVE)
                .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS)) // Đã quá hạn 1 ngày
                .build();

        RefreshTokenRequest request = RefreshTokenRequest.builder()
                .refreshToken(rawToken)
                .build();

        when(refreshTokenRepository.findByTokenHash(tokenHash)).thenReturn(Optional.of(expiredToken));

        UnauthorizedException ex = assertThrows(UnauthorizedException.class, () -> authService.refreshToken(request));
        assertEquals(RefreshToken.TokenStatus.EXPIRED, expiredToken.getStatus());
        verify(refreshTokenRepository).save(expiredToken);
    }

    @Test
    @DisplayName("login - thất bại khi tài khoản chưa kích hoạt (PENDING_VERIFICATION theo BR-AUTH-06)")
    void testLoginAccountPendingVerificationThrowsUnauthorizedException() {
        LoginRequest request = LoginRequest.builder()
                .email("pending@example.com")
                .password("Password123@")
                .build();

        UUID userId = UUID.randomUUID();
        User mockUser = User.builder()
                .userId(userId)
                .email("pending@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .status(User.UserStatus.PENDING_VERIFICATION)
                .roles(Set.of())
                .build();

        when(userRepository.findByEmail("pending@example.com")).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("Password123@", "$2a$10$hashedPassword")).thenReturn(true);

        assertThrows(UnauthorizedException.class, () -> authService.login(request));
        verify(refreshTokenRepository, never()).save(any(RefreshToken.class));
    }

    @Test
    @DisplayName("login - lấy fullName từ UserProfile khi có sẵn")
    void testLoginPopulatesFullNameFromProfile() {
        LoginRequest request = LoginRequest.builder()
                .email("student@example.com")
                .password("Password123@")
                .build();

        UUID userId = UUID.randomUUID();
        User mockUser = User.builder()
                .userId(userId)
                .email("student@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .build();

        UserProfile profile = new UserProfile();
        profile.setUserId(userId);
        profile.setFullName("Nguyen Van A");

        when(userRepository.findByEmail("student@example.com")).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("Password123@", "$2a$10$hashedPassword")).thenReturn(true);
        when(jwtTokenProvider.generateToken(userId, Set.of())).thenReturn("mock.jwt.token");
        when(userProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        LoginResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("Nguyen Van A", response.getUser().getFullName());
    }

    @Test
    @DisplayName("changePassword - đổi mật khẩu thành công và thu hồi tất cả phiên cũ")
    void testChangePasswordRevokesSessionsAndInvalidatesTokens() {
        UUID userId = UUID.randomUUID();
        User mockUser = User.builder()
                .userId(userId)
                .passwordHash("$2a$10$oldHashedPassword")
                .build();

        RefreshToken activeToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .status(RefreshToken.TokenStatus.ACTIVE)
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("OldPass123!", "$2a$10$oldHashedPassword")).thenReturn(true);
        when(passwordEncoder.encode("NewPass123!")).thenReturn("$2a$10$newHashedPassword");
        when(refreshTokenRepository.findAllByUserId(userId)).thenReturn(List.of(activeToken));

        authService.changePassword(userId, "OldPass123!", "NewPass123!");

        assertEquals("$2a$10$newHashedPassword", mockUser.getPasswordHash());
        assertEquals(RefreshToken.TokenStatus.REVOKED, activeToken.getStatus());
        verify(refreshTokenRepository).saveAllAndFlush(any());
        verify(tokenBlacklistService).invalidateAllAccessTokens(userId);
    }

    @Test
    @DisplayName("resetPassword - đặt lại mật khẩu thành công và thu hồi tất cả phiên cũ")
    void testResetPasswordRevokesSessionsAndInvalidatesTokens() {
        UUID userId = UUID.randomUUID();
        String resetToken = "valid-reset-token";

        PasswordReset passwordReset = PasswordReset.builder()
                .passwordResetId(UUID.randomUUID())
                .userId(userId)
                .tokenHash(resetToken)
                .status(PasswordReset.ResetStatus.ACTIVE)
                .expiresAt(Instant.now().plus(5, ChronoUnit.MINUTES))
                .build();

        User mockUser = User.builder()
                .userId(userId)
                .passwordHash("$2a$10$oldHashedPassword")
                .build();

        RefreshToken activeToken = RefreshToken.builder()
                .refreshTokenId(UUID.randomUUID())
                .userId(userId)
                .status(RefreshToken.TokenStatus.ACTIVE)
                .build();

        when(passwordResetRepository.findByTokenHashAndStatus(resetToken, PasswordReset.ResetStatus.ACTIVE))
                .thenReturn(Optional.of(passwordReset));
        when(userRepository.findByUserId(userId)).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.encode("NewPass123!")).thenReturn("$2a$10$newHashedPassword");
        when(refreshTokenRepository.findAllByUserId(userId)).thenReturn(List.of(activeToken));

        authService.resetPassword(resetToken, "NewPass123!");

        assertEquals(PasswordReset.ResetStatus.USED, passwordReset.getStatus());
        assertEquals("$2a$10$newHashedPassword", mockUser.getPasswordHash());
        assertEquals(RefreshToken.TokenStatus.REVOKED, activeToken.getStatus());
        verify(refreshTokenRepository).saveAllAndFlush(any());
        verify(tokenBlacklistService).invalidateAllAccessTokens(userId);
    }

    @Test
    @DisplayName("login - yêu cầu MFA OTP khi người dùng không phải ROLE_STUDENT")
    void testLoginMfaRequiredForNonStudent() {
        LoginRequest request = LoginRequest.builder()
                .email("teacher@example.com")
                .password("Password123@")
                .build();

        UUID userId = UUID.randomUUID();
        Role teacherRole = Role.builder().code("ROLE_INSTRUCTOR").name("Instructor").build();
        User mockUser = User.builder()
                .userId(userId)
                .email("teacher@example.com")
                .passwordHash("$2a$10$hashedPassword")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of(teacherRole))
                .build();

        when(userRepository.findByEmail("teacher@example.com")).thenReturn(Optional.of(mockUser));
        when(passwordEncoder.matches("Password123@", "$2a$10$hashedPassword")).thenReturn(true);
        when(otpService.createOtp("teacher@example.com", OtpService.OtpType.LOGIN_MFA)).thenReturn("654321");

        LoginResponse response = authService.login(request);

        assertNotNull(response);
        assertEquals("MFA_REQUIRED", response.getTokenType());
        assertNull(response.getAccessToken());
        assertNull(response.getRefreshToken());
        assertEquals(userId, response.getUser().getUserId());
        verify(otpService).createOtp("teacher@example.com", OtpService.OtpType.LOGIN_MFA);
        verify(outboxEventPublisher).enqueue(eq("User"), eq(userId), eq(EventType.OTP_SENT), isNull(), any());
    }

    @Test
    @DisplayName("verifyOtp - thành công cho LOGIN_MFA và trả về LoginResponse chứa token")
    void testVerifyOtpLoginMfaSuccess() {
        String email = "teacher@example.com";
        String otp = "654321";
        UUID userId = UUID.randomUUID();
        Role teacherRole = Role.builder().code("ROLE_INSTRUCTOR").name("Instructor").build();
        User mockUser = User.builder()
                .userId(userId)
                .email(email)
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of(teacherRole))
                .build();

        when(otpService.verifyOtp(email, OtpService.OtpType.LOGIN_MFA, otp)).thenReturn(true);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));
        when(jwtTokenProvider.generateToken(eq(userId), any())).thenReturn("mock.jwt.token");

        Object result = authService.verifyOtp(email, otp, OtpService.OtpType.LOGIN_MFA);

        assertNotNull(result);
        assertTrue(result instanceof LoginResponse);
        LoginResponse loginResponse = (LoginResponse) result;
        assertEquals("mock.jwt.token", loginResponse.getAccessToken());
        assertNotNull(loginResponse.getRefreshToken());
        assertEquals(userId, loginResponse.getUser().getUserId());
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        verify(userRepository).updateLastLoginAt(eq(userId), any());
    }

    @Test
    @DisplayName("verifyOtp - thành công cho PASSWORD_RESET và trả về reset token")
    void testVerifyOtpPasswordResetSuccess() {
        String email = "student@example.com";
        String otp = "123456";
        UUID userId = UUID.randomUUID();
        User mockUser = User.builder().userId(userId).email(email).build();

        when(otpService.verifyOtp(email, OtpService.OtpType.PASSWORD_RESET, otp)).thenReturn(true);
        when(userRepository.findByEmailForUpdate(email)).thenReturn(Optional.of(mockUser));
        when(passwordResetRepository.findFirstByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                eq(userId), eq(PasswordReset.ResetStatus.ACTIVE), any(Instant.class)))
                .thenReturn(Optional.empty());

        Object result = authService.verifyOtp(email, otp, OtpService.OtpType.PASSWORD_RESET);

        assertNotNull(result);
        assertTrue(result instanceof String);
        verify(passwordResetRepository).save(any(PasswordReset.class));
    }

    @Test
    @DisplayName("verifyOtp - thành công cho REGISTER kích hoạt tài khoản ACTIVE")
    void testVerifyOtpRegisterSuccess() {
        String email = "newuser@example.com";
        String otp = "112233";
        User mockUser = User.builder()
                .userId(UUID.randomUUID())
                .email(email)
                .status(User.UserStatus.PENDING_VERIFICATION)
                .build();

        when(otpService.verifyOtp(email, OtpService.OtpType.REGISTER, otp)).thenReturn(true);
        when(userRepository.findByEmail(email)).thenReturn(Optional.of(mockUser));

        Object result = authService.verifyOtp(email, otp, OtpService.OtpType.REGISTER);

        assertNotNull(result);
        assertEquals(User.UserStatus.ACTIVE, mockUser.getStatus());
        verify(userRepository).save(mockUser);
    }

    @Test
    @DisplayName("verifyOtp - thất bại khi mã OTP không hợp lệ")
    void testVerifyOtpInvalidOtpThrowsException() {
        when(otpService.verifyOtp("test@example.com", OtpService.OtpType.LOGIN_MFA, "000000")).thenReturn(false);

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> authService.verifyOtp("test@example.com", "000000", OtpService.OtpType.LOGIN_MFA));
        assertEquals("OTP không hợp lệ hoặc đã hết hạn", ex.getMessage());
    }

    @Test
    @DisplayName("introspectToken - trả về active=true khi token hợp lệ")
    void testIntrospectTokenSuccess() throws Exception {
        UUID userId = UUID.randomUUID();
        String jti = UUID.randomUUID().toString();
        Instant expiry = Instant.now().plusSeconds(900);
        SignedJWT signedJWT = createSignedAccessToken(userId, jti, expiry);

        when(jwtTokenProvider.verifyToken("valid-token", false)).thenReturn(signedJWT);
        when(userRepository.findById(userId)).thenReturn(Optional.of(User.builder().userId(userId).email("user@lms.com").build()));

        var response = authService.introspectToken("valid-token");

        assertNotNull(response);
        assertTrue(response.isActive());
        assertEquals(userId, response.getUserId());
        assertEquals("user@lms.com", response.getEmail());
    }

    @Test
    @DisplayName("introspectToken - trả về active=false khi token rỗng hoặc không hợp lệ")
    void testIntrospectTokenInvalid() throws Exception {
        var res1 = authService.introspectToken("");
        assertFalse(res1.isActive());

        when(jwtTokenProvider.verifyToken("invalid-token", false)).thenThrow(new IllegalArgumentException("Token đã bị vô hiệu hóa"));
        var res2 = authService.introspectToken("invalid-token");
        assertFalse(res2.isActive());
    }

    private SignedJWT createSignedAccessToken(UUID userId, String jti, Instant expiry) throws Exception {
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(userId.toString())
                .jwtID(jti)
                .issueTime(new Date())
                .expirationTime(Date.from(expiry))
                .build();
        SignedJWT signedJWT = new SignedJWT(
                new JWSHeader(JWSAlgorithm.HS512),
                claims
        );
        signedJWT.sign(new MACSigner(new byte[64]));
        return signedJWT;
    }
}
