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
 * Thực thể RefreshToken: Quản lý phiên làm mới mã truy cập, hỗ trợ quay vòng token (RTR) và phát hiện tấn công tái sử dụng (Reuse Detection).
 * Khớp với bảng refresh_tokens trong CSDL PostgreSQL auth_db (Khóa chính: refresh_token_id).
 */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

    /**
     * Trạng thái của refresh token trong chuỗi gia đình (Token Family):
     * ('ACTIVE', 'ROTATED', 'REVOKED', 'EXPIRED')
     */
    public enum TokenStatus {
        ACTIVE,
        ROTATED,
        REVOKED,
        EXPIRED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "refresh_token_id", updatable = false, nullable = false)
    private UUID refreshTokenId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "family_id", nullable = false)
    private UUID familyId;

    @Column(name = "token_hash", nullable = false, unique = true, length = 128)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    @Builder.Default
    private TokenStatus status = TokenStatus.ACTIVE;

    @Column(name = "issued_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant issuedAt = Instant.now();

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "rotated_at")
    private Instant rotatedAt;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Column(name = "replaced_by_id")
    private UUID replacedById;

    @PrePersist
    protected void onCreate() {
        if (this.issuedAt == null) {
            this.issuedAt = Instant.now();
        }
    }

    /**
     * Alias getter để tương thích nếu gọi .getId()
     */
    public UUID getId() {
        return this.refreshTokenId;
    }

    public boolean isActive() {
        return this.status == TokenStatus.ACTIVE && Instant.now().isBefore(this.expiresAt);
    }

    public void rotate(UUID nextTokenId) {
        this.status = TokenStatus.ROTATED;
        this.rotatedAt = Instant.now();
        this.replacedById = nextTokenId;
    }

    public void revoke() {
        this.status = TokenStatus.REVOKED;
        this.revokedAt = Instant.now();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        RefreshToken that = (RefreshToken) o;
        return refreshTokenId != null && Objects.equals(refreshTokenId, that.refreshTokenId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}
