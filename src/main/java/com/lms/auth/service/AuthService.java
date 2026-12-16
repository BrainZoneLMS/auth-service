package com.lms.auth.service;

import java.security.SecureRandom;
import java.text.ParseException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.config.JwtTokenProvider;
import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.dto.request.LogoutRequest;
import com.lms.auth.dto.request.RefreshTokenRequest;
import com.lms.auth.dto.request.RegisterRequest;
import com.lms.auth.dto.response.LoginResponse;
import com.lms.auth.dto.response.RegisterResponse;
import com.lms.auth.dto.response.TokenIntrospectResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.entity.PasswordReset;
import com.lms.auth.entity.RefreshToken;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.exception.AccountLockedException;
import com.lms.auth.exception.EmailAlreadyExistsException;
import com.lms.auth.exception.InvalidCredentialsException;
import com.lms.auth.exception.PasswordMismatchException;
import com.lms.auth.repository.PasswordResetRepository;
import com.lms.auth.repository.RefreshTokenRepository;
import com.lms.auth.repository.RoleRepository;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.common.enums.ErrorCode;
import com.lms.common.event.EventType;
import com.lms.common.exception.UnauthorizedException;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final long OTP_EXPIRATION_MINUTES = 15L;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    private final JwtTokenProvider jwtTokenProvider;
    private final RefreshTokenRepository refreshTokenRepository;
    private final UserProfileRepository userProfileRepository;
    private final TokenBlacklistService tokenBlacklistService;
    private final PasswordResetRepository passwordResetRepository;
    private final AuditLogService auditLogService;
    private final OutboxEventPublisher outboxEventPublisher;
    private final OtpService otpService;
    private final CaptchaService captchaService;

    @Transactional
    public RegisterResponse register(RegisterRequest request) {

        // 0. Xác thực mã CAPTCHA (Redis one-time use) chống bot spam đăng ký
        captchaService.verifyAndConsume(request.getCaptchaId(), request.getCaptchaAnswer());

        // 1. Kiểm tra email đã tồn tại chưa
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new EmailAlreadyExistsException(
                "Email đã tồn tại: " + request.getEmail()
            );
        }

        // 2. Kiểm tra xác nhận mật khẩu khớp
        if (!request.getPassword().equals(request.getConfirmPassword())) {
            throw new PasswordMismatchException("Mật khẩu xác nhận không khớp");
        }

        // 3. Băm mật khẩu
        String hashedPassword = passwordEncoder.encode(request.getPassword());

        // 4. Tìm role mặc định cho người dùng mới
        Role studentRole = roleRepository.findByCode("ROLE_STUDENT")
            .orElseThrow(() -> new IllegalStateException("Role mặc định không tồn tại"));
        
        // 5. Tạo người dùng mới
        User user = User.builder()
                .email(request.getEmail())
                .passwordHash(hashedPassword)
                .status(User.UserStatus.PENDING_VERIFICATION)
                .roles(Set.of(studentRole))
                .build();

        User savedUser = userRepository.save(user);

        // 6. Tạo UserProfile
        String displayName = "new_user";
        if (request.getUserName() != null && !request.getUserName().isBlank()) {
            displayName = request.getUserName().trim();
        } else if (request.getFullName() != null && !request.getFullName().isBlank()) {
            displayName = request.getFullName().trim();
        }

        UserProfile userProfile = new UserProfile();
        userProfile.setUserId(savedUser.getUserId());
        userProfile.setFullName(displayName);
        if (request.getPhoneNumber() != null && !request.getPhoneNumber().isBlank()) {
            userProfile.setPhoneNumber(request.getPhoneNumber().trim());
        }
        userProfileRepository.save(userProfile);

        // 7. Ghi nhận sự kiện Outbox (RabbitMQ) và nhật ký kiểm toán (Audit Log)
        recordUserRegisteredOutboxAndAudit(savedUser, studentRole.getCode(), displayName);

        // 8. Tạo OTP qua OtpService (dùng chung cho cả api create-otp và verify-otp)
        String otp = otpService.createOtp(savedUser.getEmail(), OtpService.OtpType.REGISTER);
        // 9. Ghi Outbox Event
        recordSendOtpOutboxEvent(savedUser.getEmail(), otp, OtpService.OtpType.REGISTER, savedUser.getUserId());

        return RegisterResponse.from(savedUser);
    }

    @Transactional
    public LoginResponse login(LoginRequest request) {
        // 1. Tìm người dùng theo email
        User user = userRepository.findByEmail(request.getEmail()).orElse(null);

        if (user == null) {
            recordLoginFailedAudit(null, request.getEmail(), "USER_NOT_FOUND");
            throw new InvalidCredentialsException("Email hoặc mật khẩu không chính xác");
        }

        // 2. Kiểm tra mật khẩu
        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            recordLoginFailedAudit(user.getUserId(), request.getEmail(), "INVALID_PASSWORD");
            throw new InvalidCredentialsException("Email hoặc mật khẩu không chính xác");
        }

        // 3. Kiểm tra trạng thái người dùng
        if (user.getStatus() == User.UserStatus.LOCKED) {
            recordLoginFailedAudit(user.getUserId(), request.getEmail(), "ACCOUNT_LOCKED");
            throw new AccountLockedException("Tài khoản của bạn đã bị khóa");
        }
        if (user.getStatus() == User.UserStatus.PENDING_VERIFICATION) {
            recordLoginFailedAudit(user.getUserId(), request.getEmail(), "ACCOUNT_PENDING_VERIFICATION");
            throw new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được kích hoạt. Vui lòng xác thực email trước khi đăng nhập.");
        }

        // 4. Nếu tài khoản không thuộc ROLE_STUDENT (giảng viên, quản trị viên,...) -> Yêu cầu MFA OTP
        if (user.getRoles() != null && !user.getRoles().isEmpty()
                && !user.getRoles().stream().anyMatch(role -> "ROLE_STUDENT".equalsIgnoreCase(role.getCode()))) {
            String otp = otpService.createOtp(user.getEmail(), OtpService.OtpType.LOGIN_MFA);
            recordSendOtpOutboxEvent(user.getEmail(), otp, OtpService.OtpType.LOGIN_MFA, user.getUserId());

            String fullName = null;
            if (userProfileRepository != null) {
                fullName = userProfileRepository.findById(user.getUserId())
                        .map(UserProfile::getFullName)
                        .orElse(null);
            }

            return LoginResponse.builder()
                    .tokenType("MFA_REQUIRED")
                    .expiresIn(0)
                    .refreshExpiresIn(0)
                    .user(TokenResponse.UserSummary.builder()
                            .userId(user.getUserId())
                            .email(user.getEmail())
                            .fullName(fullName)
                            .roles(user.getRoles().stream().map(Role::getCode).collect(Collectors.toSet()))
                            .build())
                    .build();
        }

        // 5. Tạo access token và refresh token cho đăng nhập trực tiếp
        return generateLoginResponse(user);
    }

    private LoginResponse generateLoginResponse(User user) {
        Set<String> roles = user.getRoles() == null ? Set.of() :
                user.getRoles().stream()
                        .map(Role::getCode)
                        .collect(Collectors.toSet());

        String accessToken = jwtTokenProvider.generateToken(user.getUserId(), roles);
        String rawRefreshToken = UUID.randomUUID().toString();
        String tokenHash = RefreshToken.hashToken(rawRefreshToken);
        UUID familyId = UUID.randomUUID();
        Instant lastLoginAt = Instant.now();

        RefreshToken refreshTokenEntity = RefreshToken.builder()
                .userId(user.getUserId())
                .familyId(familyId)
                .tokenHash(tokenHash)
                .status(RefreshToken.TokenStatus.ACTIVE)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
                .build();
        refreshTokenRepository.save(refreshTokenEntity);
        userRepository.updateLastLoginAt(user.getUserId(), lastLoginAt);

        // Lấy thông tin fullName từ UserProfile
        String fullName = null;
        if (userProfileRepository != null) {
            fullName = userProfileRepository.findById(user.getUserId())
                    .map(UserProfile::getFullName)
                    .orElse(null);
        }

        // Ghi nhận nhật ký kiểm toán đăng nhập thành công
        recordLoginSucceededAudit(user);

        return LoginResponse.from(
            user,
            fullName,
            accessToken,
            rawRefreshToken,
            900
        );
    }
    
    @Transactional
    public void logout(LogoutRequest request) {
        if (request == null || request.getToken() == null || request.getToken().isBlank()) {
            throw new IllegalArgumentException("Access token không được để trống");
        }

        try {
            // 1. Xác minh Access Token
            var signedJWT = jwtTokenProvider.verifyToken(request.getToken(), false);

            // 2. Lấy thông tin từ JWT
            String jti = signedJWT.getJWTClaimsSet().getJWTID();
            Date expiryTime = signedJWT.getJWTClaimsSet().getExpirationTime();
            UUID userId = UUID.fromString(signedJWT.getJWTClaimsSet().getSubject());

            String rawRefreshToken = request.getRefreshToken();
            if (request.isAllSessions()) {
                List<RefreshToken> userTokens = refreshTokenRepository.findAllByUserId(userId);
                userTokens.forEach(RefreshToken::revoke);
                refreshTokenRepository.saveAllAndFlush(userTokens);
                tokenBlacklistService.invalidateAllAccessTokens(userId);
            } else if (rawRefreshToken != null) {
                if (rawRefreshToken.isBlank()) {
                    throw new IllegalArgumentException("Refresh token không được để trống");
                }

                RefreshToken refreshToken = refreshTokenRepository
                    .findByTokenHash(RefreshToken.hashToken(rawRefreshToken))
                    .filter(token -> token.getUserId().equals(userId))
                    .orElseThrow(() -> new UnauthorizedException(
                        ErrorCode.UNAUTHORIZED,
                        "Refresh token không hợp lệ"
                    ));
                List<RefreshToken> familyTokens = refreshTokenRepository.findAllByFamilyId(refreshToken.getFamilyId());
                familyTokens.forEach(RefreshToken::revoke);
                refreshTokenRepository.saveAllAndFlush(familyTokens);
            }

            // 3. Thêm JTI vào Redis blacklist
            if (jti != null && expiryTime != null) {
                tokenBlacklistService.invalidate(jti, expiryTime.toInstant());
            }

            // 4. Ghi nhận nhật ký kiểm toán đăng xuất
            recordLogoutAudit(userId, request.isAllSessions());
        } catch (JOSEException | ParseException e) {
            throw new IllegalArgumentException("Token không hợp lệ");
        }
    }

    @Transactional
    public void forgotPassword(String email) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));

        // Tạo OTP qua OtpService (dùng chung cho cả api create-otp và verify-otp)
        String otp = otpService.createOtp(email, OtpService.OtpType.PASSWORD_RESET);
        // Ghi Outbox Event
        recordSendOtpOutboxEvent(email, otp, OtpService.OtpType.PASSWORD_RESET, user.getUserId());
    }

    @Transactional 
    public String createResetToken(String email) {
        User user = userRepository.findByEmailForUpdate(email)
            .orElseThrow(() ->
                new IllegalArgumentException("Người dùng không tồn tại")
            );
        Instant now = Instant.now();

        PasswordReset activePasswordReset = passwordResetRepository
            .findFirstByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
                user.getUserId(),
                PasswordReset.ResetStatus.ACTIVE,
                now
            )
            .orElse(null);

        if (activePasswordReset != null) {
            // Sử dụng reset token còn hiệu lực
            recordPasswordResetRequestedAudit(user);
            return activePasswordReset.getTokenHash();
        }

        // Tạo reset token mới
        String resetToken = UUID.randomUUID().toString();

        PasswordReset passwordReset = new PasswordReset();
        passwordReset.setPasswordResetId(UUID.randomUUID());
        passwordReset.setUserId(user.getUserId());
        passwordReset.setTokenHash(resetToken);
        passwordReset.setStatus(PasswordReset.ResetStatus.ACTIVE);
        passwordReset.setExpiresAt(now.plus(OTP_EXPIRATION_MINUTES, ChronoUnit.MINUTES));

        passwordResetRepository.save(passwordReset);

        // Ghi Audit Log
        recordPasswordResetRequestedAudit(user);
        
        return resetToken;
    }

    @Transactional
    public Object verifyOtp(String email, String otp, OtpService.OtpType otpType) {
        boolean isValid = otpService.verifyOtp(email, otpType, otp);
        if (!isValid) {
            throw new IllegalArgumentException("OTP không hợp lệ hoặc đã hết hạn");
        }
        switch (otpType) {
            case PASSWORD_RESET -> {
               return createResetToken(email);
            } 
            case REGISTER -> {
                User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));
                user.setStatus(User.UserStatus.ACTIVE);
                userRepository.save(user);
                return "Xác thực OTP thành công. Tài khoản đã được kích hoạt.";
            }
            case LOGIN_MFA -> {
                User user = userRepository.findByEmail(email)
                    .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));
                if (user.getStatus() == User.UserStatus.LOCKED) {
                    recordLoginFailedAudit(user.getUserId(), user.getEmail(), "ACCOUNT_LOCKED");
                    throw new AccountLockedException("Tài khoản của bạn đã bị khóa");
                }
                if (user.getStatus() == User.UserStatus.PENDING_VERIFICATION) {
                    recordLoginFailedAudit(user.getUserId(), user.getEmail(), "ACCOUNT_PENDING_VERIFICATION");
                    throw new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được kích hoạt. Vui lòng xác thực email trước khi đăng nhập.");
                }
                return generateLoginResponse(user);
            }
            default -> throw new IllegalArgumentException("Loại OTP không hợp lệ");
        }
    }

    @Transactional
    public void resendOtp(String email, OtpService.OtpType otpType) {
        User user = userRepository.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));
        String otp = otpService.createOtp(email, otpType);
        // Ghi Outbox Event
        recordSendOtpOutboxEvent(email, otp, otpType, user.getUserId());
    }

    @Transactional 
    public void resetPassword(String resetToken, String newPassword) {
        PasswordReset passwordReset = passwordResetRepository.findByTokenHashAndStatus(resetToken, PasswordReset.ResetStatus.ACTIVE)
            .orElseThrow(() -> new IllegalArgumentException("Reset token không hợp lệ hoặc đã hết hạn"));

        // Kiểm tra thời hạn của reset token
        if (passwordReset.getExpiresAt().isBefore(Instant.now())) {
            passwordReset.setStatus(PasswordReset.ResetStatus.EXPIRED);
            passwordResetRepository.save(passwordReset);
            throw new IllegalArgumentException("Reset token đã hết hạn");
        }        

        User user = userRepository.findByUserId(passwordReset.getUserId())
            .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));

        String hashedNewPassword = passwordEncoder.encode(newPassword);

        user.setPasswordHash(hashedNewPassword);
        userRepository.save(user);

        // Đánh dấu reset token đã được sử dụng
        passwordReset.setStatus(PasswordReset.ResetStatus.USED);
        passwordReset.setUsedAt(Instant.now());
        passwordResetRepository.save(passwordReset);

        // Thu hồi toàn bộ refresh token và vô hiệu hóa access token cũ của người dùng
        if (refreshTokenRepository != null) {
            List<RefreshToken> userTokens = refreshTokenRepository.findAllByUserId(user.getUserId());
            userTokens.forEach(RefreshToken::revoke);
            refreshTokenRepository.saveAllAndFlush(userTokens);
        }
        if (tokenBlacklistService != null) {
            tokenBlacklistService.invalidateAllAccessTokens(user.getUserId());
        }

        // Ghi nhận nhật ký hoàn tất đặt lại mật khẩu
        recordPasswordResetCompletedAudit(user.getUserId());
    }

    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new IllegalArgumentException("Người dùng không tồn tại"));
        // kiểm tra mật khẩu hiện tại người dùng nhập với mật khẩu được lưu trong csdl
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            recordPasswordChangeFailedAudit(userId);
            throw new IllegalArgumentException("Mật khẩu hiện tại không chính xác");
        }
        
        String hashedNewPassword = passwordEncoder.encode(newPassword);

        user.setPasswordHash(hashedNewPassword);
        userRepository.save(user);

        // Thu hồi toàn bộ refresh token và vô hiệu hóa access token cũ của người dùng
        if (refreshTokenRepository != null) {
            List<RefreshToken> userTokens = refreshTokenRepository.findAllByUserId(userId);
            userTokens.forEach(RefreshToken::revoke);
            refreshTokenRepository.saveAllAndFlush(userTokens);
        }
        if (tokenBlacklistService != null) {
            tokenBlacklistService.invalidateAllAccessTokens(userId);
        }

        // Ghi nhận nhật ký đổi mật khẩu thành công
        recordPasswordChangedAudit(userId);
    }

    @Transactional
    public TokenResponse refreshToken(RefreshTokenRequest request) {
        // 1. Lấy refresh token gốc từ request
        String rawToken = request.getRefreshToken();
        if (rawToken == null || rawToken.isBlank()) {
            throw new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Refresh token không được để trống");
        }

        // 2. Hash refresh token
        String tokenHash = RefreshToken.hashToken(rawToken);

        // 3. Tìm refresh token trong database
        RefreshToken currentToken = refreshTokenRepository
            .findByTokenHash(tokenHash)
            .orElseThrow(() ->
                new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Refresh token không hợp lệ hoặc không tồn tại")
            );

        // 4. Phát hiện reuse (token đã bị rotate mà dùng lại) -> thu hồi cả family
        if (currentToken.getStatus() == RefreshToken.TokenStatus.ROTATED) {
            log.warn("Cảnh báo bảo mật: Phát hiện reuse RefreshToken cho familyId={}", currentToken.getFamilyId());
            List<RefreshToken> familyTokens = refreshTokenRepository.findAllByFamilyId(currentToken.getFamilyId());
            for (RefreshToken t : familyTokens) {
                t.revoke();
            }
            refreshTokenRepository.saveAll(familyTokens);

            // Ghi nhận nhật ký kiểm toán phát hiện tái sử dụng token
            recordRefreshTokenReuseDetectedAudit(currentToken.getUserId(), currentToken.getFamilyId());

            throw new UnauthorizedException(
                ErrorCode.UNAUTHORIZED,
                "Phát hiện tái sử dụng refresh token. Tất cả phiên đã bị thu hồi vì lý do an toàn."
            );
        }

        // 5. Kiểm tra trạng thái và thời hạn
        if (!currentToken.isActive()) {
            if (currentToken.getExpiresAt() != null && Instant.now().isAfter(currentToken.getExpiresAt())) {
                currentToken.setStatus(RefreshToken.TokenStatus.EXPIRED);
                refreshTokenRepository.save(currentToken);
                throw new UnauthorizedException(ErrorCode.TOKEN_EXPIRED, "Refresh token đã hết hạn");
            }
            throw new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Refresh token đã bị thu hồi hoặc không còn hiệu lực");
        }

        // 6. Lấy thông tin user
        UUID userId = currentToken.getUserId();
        User user = userRepository.findById(userId)
            .orElseThrow(() -> new UnauthorizedException(ErrorCode.USER_NOT_FOUND, "Người dùng không tồn tại"));

        if (user.getStatus() == User.UserStatus.LOCKED) {
            throw new AccountLockedException("Tài khoản của bạn đã bị khóa");
        }
        if (user.getStatus() == User.UserStatus.PENDING_VERIFICATION) {
            throw new UnauthorizedException(ErrorCode.UNAUTHORIZED, "Tài khoản chưa được kích hoạt");
        }

        Set<String> roles = user.getRoles() == null ? Set.of() :
            user.getRoles().stream().map(Role::getCode).collect(Collectors.toSet());
        // 7. Tạo cặp token mới (Access Token + Raw Refresh Token)
        String newAccessToken = jwtTokenProvider.generateToken(userId, roles);
        String newRawRefreshToken = UUID.randomUUID().toString();
        String newTokenHash = RefreshToken.hashToken(newRawRefreshToken);

        RefreshToken nextToken = RefreshToken.builder()
            .userId(userId)
            .familyId(currentToken.getFamilyId())
            .tokenHash(newTokenHash)
            .status(RefreshToken.TokenStatus.ACTIVE)
            .issuedAt(Instant.now())
            .expiresAt(Instant.now().plus(7, ChronoUnit.DAYS))
            .build();
        RefreshToken savedNextToken = refreshTokenRepository.save(nextToken);

        // 8. Rotate token cũ và liên kết với token mới
        currentToken.rotate(savedNextToken.getRefreshTokenId());
        refreshTokenRepository.save(currentToken);

        // Lấy thông tin fullName từ UserProfile
        String fullName = null;
        if (userProfileRepository != null) {
            fullName = userProfileRepository.findById(userId)
                    .map(UserProfile::getFullName)
                    .orElse(null);
        }

        // 9. Chuẩn bị UserSummary và trả về TokenResponse
        TokenResponse.UserSummary userSummary = TokenResponse.UserSummary.builder()
            .userId(user.getUserId())
            .email(user.getEmail())
            .fullName(fullName)
            .roles(roles)
            .build();

        return TokenResponse.builder()
            .accessToken(newAccessToken)
            .tokenType("Bearer")
            .expiresIn(900)
            .refreshToken(newRawRefreshToken)
            .refreshExpiresIn(604800)
            .user(userSummary)
            .build();
    }

    /*------------- HÀM TIỆN ÍCH GHI NHẬT KÝ KIỂM TOÁN VÀ OUTBOX EVENT --------------*/
    // 1. Ghi nhận Outbox Event USER_REGISTERED sang RabbitMQ và ghi Audit Log khi đăng ký tài khoản.
    private void recordUserRegisteredOutboxAndAudit(User user, String defaultRole, String fullName) {
        String profileName = (fullName != null && !fullName.isBlank()) ? fullName : "new_user";
        if (outboxEventPublisher != null) {
            Map<String, Object> payload = Map.of(
                    "userId", user.getUserId().toString(),
                    "email", user.getEmail(),
                    "fullName", profileName,
                    "defaultRole", defaultRole,
                    "status", user.getStatus().name(),
                    "activationRequired", true
            );
            outboxEventPublisher.enqueue("User", user.getUserId(), EventType.USER_REGISTERED, null, payload);
        }

        if (auditLogService != null) {
            Map<String, Object> metadata = Map.of(
                    "email", user.getEmail(),
                    "fullName", profileName,
                    "role", defaultRole,
                    "status", user.getStatus().name()
            );
            auditLogService.record(user.getUserId(), user.getUserId(), "USER_REGISTERED", "USER", user.getUserId().toString(), metadata);
        }
    }

    // 2. Ghi nhận Audit Log khi người dùng đăng nhập thành công.
    private void recordLoginSucceededAudit(User user) {
        if (auditLogService == null) return;
        Set<String> roles = user.getRoles() == null ? Set.of() :
                user.getRoles().stream().map(Role::getCode).collect(Collectors.toSet());
        Map<String, Object> metadata = Map.of(
                "email", user.getEmail(),
                "roles", roles,
                "loginMethod", "PASSWORD"
        );
        auditLogService.record(user.getUserId(), user.getUserId(), "LOGIN_SUCCEEDED", "AUTH", user.getEmail(), metadata);
    }

    // 3. Ghi nhận Audit Log khi người dùng đăng nhập thất bại (sai email, mật khẩu hoặc bị khóa).
    private void recordLoginFailedAudit(UUID userId, String email, String reason) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "email", email != null ? email : "unknown",
                "failureReason", reason
        );
        auditLogService.record(null, userId, "LOGIN_FAILED", "AUTH", email, metadata);
    }

    // 4. Ghi nhận Audit Log khi người dùng đăng xuất khỏi hệ thống.
    private void recordLogoutAudit(UUID userId, boolean allSessions) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "allSessions", allSessions,
                "actionDetail", allSessions ? "Đăng xuất khỏi tất cả phiên" : "Đăng xuất phiên hiện tại"
        );
        auditLogService.record(userId, userId, "LOGOUT", "AUTH", userId.toString(), metadata);
    }


    private void recordSendOtpOutboxEvent(String email, String otp, OtpService.OtpType otpType, UUID userId) {
        if (outboxEventPublisher != null) {
            Map<String, Object> payload = new HashMap<>();
            payload.put("email", email);
            payload.put("otp", otp != null ? otp : "");
            payload.put("otpType", otpType != null ? otpType.name() : "");
            payload.put("expiresInMinutes", OTP_EXPIRATION_MINUTES);
            outboxEventPublisher.enqueue("User", userId, EventType.OTP_SENT, null, payload);
        }
    }

    private void recordPasswordResetRequestedAudit(User user) {
        if (auditLogService != null) {
            Map<String, Object> metadata = Map.of(
                    "email", user.getEmail(),
                    "actionDetail", "Yêu cầu khôi phục mật khẩu"
            );
            auditLogService.record(null, user.getUserId(), "PASSWORD_RESET_REQUESTED", "AUTH", user.getEmail(), metadata);
        }
    }

    // 6. Ghi nhận Audit Log khi hoàn tất đặt lại mật khẩu bằng reset token.
    private void recordPasswordResetCompletedAudit(UUID userId) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "actionDetail", "Đặt lại mật khẩu bằng reset token thành công"
        );
        auditLogService.record(userId, userId, "PASSWORD_RESET_COMPLETED", "AUTH", userId.toString(), metadata);
    }

    // 7. Ghi nhận Audit Log khi người dùng đổi mật khẩu thành công.
    private void recordPasswordChangedAudit(UUID userId) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "actionDetail", "Đổi mật khẩu người dùng thành công"
        );
        auditLogService.record(userId, userId, "PASSWORD_CHANGED", "AUTH", userId.toString(), metadata);
    }

    // 8. Ghi nhận Audit Log khi đổi mật khẩu thất bại (sai mật khẩu cũ).
    private void recordPasswordChangeFailedAudit(UUID userId) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "failureReason", "INVALID_CURRENT_PASSWORD"
        );
        auditLogService.record(userId, userId, "PASSWORD_CHANGE_FAILED", "AUTH", userId.toString(), metadata);
    }

    // 9. Ghi nhận Audit Log khi phát hiện tái sử dụng RefreshToken (Token Reuse Detection).
    private void recordRefreshTokenReuseDetectedAudit(UUID userId, UUID familyId) {
        if (auditLogService == null) return;
        Map<String, Object> metadata = Map.of(
                "familyId", familyId != null ? familyId.toString() : "unknown",
                "securityAlert", "REFRESH_TOKEN_REUSE_DETECTED"
        );
        auditLogService.record(userId, userId, "REFRESH_TOKEN_REUSE", "AUTH", familyId != null ? familyId.toString() : null, metadata);
    }

    /**
     * Thẩm định tính hợp lệ của token cho API Gateway và Microservices nội bộ (POST /internal/auth/introspect).
     * Kiểm tra chữ ký, hạn dùng, trạng thái thu hồi trong Redis Blacklist và Token Version.
     */
    public TokenIntrospectResponse introspectToken(String token) {
        if (token == null || token.isBlank()) {
            return TokenIntrospectResponse.builder()
                    .active(false)
                    .message("Token không được để trống")
                    .build();
        }

        String cleanToken = token.trim();
        if (cleanToken.regionMatches(true, 0, "Bearer ", 0, 7)) {
            cleanToken = cleanToken.substring(7).trim();
        }

        try {
            SignedJWT signedJWT = jwtTokenProvider.verifyToken(cleanToken, false);
            JWTClaimsSet claims = signedJWT.getJWTClaimsSet();

            UUID userId = UUID.fromString(claims.getSubject());
            List<String> roles = claims.getStringListClaim("roles");
            Instant expiresAt = claims.getExpirationTime() != null ? claims.getExpirationTime().toInstant() : null;
            String jti = claims.getJWTID();

            String email = null;
            var userOpt = userRepository.findById(userId);
            if (userOpt.isPresent()) {
                email = userOpt.get().getEmail();
            }

            return TokenIntrospectResponse.builder()
                    .active(true)
                    .userId(userId)
                    .email(email)
                    .roles(roles)
                    .expiresAt(expiresAt)
                    .jti(jti)
                    .message("Token hợp lệ và đang hoạt động")
                    .build();
        } catch (Exception e) {
            log.debug("Thẩm định token thất bại: {}", e.getMessage());
            return TokenIntrospectResponse.builder()
                    .active(false)
                    .message("Token không hợp lệ hoặc đã bị vô hiệu hóa: " + e.getMessage())
                    .build();
        }
    }
}
