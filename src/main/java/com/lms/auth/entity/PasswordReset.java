package com.lms.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Thực thể PasswordReset: Quản lý token yêu cầu đặt lại mật khẩu một lần (TTL: 15 phút).
 * Khớp với bảng password_resets trong CSDL PostgreSQL auth_db (Khóa chính: password_reset_id).
 */
@Entity
@Table(name = "password_resets")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PasswordReset {

    /**
     * Trạng thái của yêu cầu đặt lại mật khẩu:
     * ('ACTIVE', 'USED', 'EXPIRED', 'REVOKED')
     */
    public enum ResetStatus {
        ACTIVE,
        USED,
        EXPIRED,
        REVOKED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "password_reset_id", updatable = false, nullable = false)
    private UUID passwordResetId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private ResetStatus status = ResetStatus.ACTIVE;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "used_at")
    private Instant usedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @PrePersist
    protected void onCreate() {
        if (this.createdAt == null) {
            this.createdAt = Instant.now();
        }
    }

    /**
     * Alias getter để tương thích nếu gọi .getId()
     */
    public UUID getId() {
        return this.passwordResetId;
    }

    public boolean isUsable() {
        return this.status == ResetStatus.ACTIVE && Instant.now().isBefore(this.expiresAt);
    }

    public void markUsed() {
        this.status = ResetStatus.USED;
        this.usedAt = Instant.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        PasswordReset that = (PasswordReset) o;
        return passwordResetId != null && Objects.equals(passwordResetId, that.passwordResetId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
