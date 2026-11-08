package com.lms.auth.repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.lms.auth.entity.PasswordReset;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, UUID> {
    Optional<PasswordReset> findByTokenHash(String tokenHash);

    //tìm kiếm theo resetToken và trạng thái ACTIVE
    Optional<PasswordReset> findByTokenHashAndStatus(String tokenHash, PasswordReset.ResetStatus status);

    Optional<PasswordReset> findFirstByUserIdAndStatusAndExpiresAtAfterOrderByCreatedAtDesc(
        UUID userId,
        PasswordReset.ResetStatus status,
        Instant expiresAt
    );
}
