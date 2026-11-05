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

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Objects;
import java.util.UUID;

/**
 * Entity quản lý refresh token.
 *
 * Hỗ trợ:
 * - Token rotation (RTR).
 * - Phát hiện tái sử dụng refresh token.
 * - Thu hồi token theo trạng thái.
 *
 * Ánh xạ bảng refresh_tokens trong auth_db.
 */
@Entity
@Table(name = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshToken {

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

    /**
     * Đảm bảo issuedAt được thiết lập trước khi lưu.
     */
    @PrePersist
    protected void onCreate() {
        if (this.issuedAt == null) {
            this.issuedAt = Instant.now();
        }
    }

    /**
     * Alias getter để tương thích với code đang sử dụng getId().
     */
    public UUID getId() {
        return this.refreshTokenId;
    }

    /**
     * Kiểm tra token còn hiệu lực về trạng thái và thời hạn.
     */
    public boolean isActive() {
        return this.status == TokenStatus.ACTIVE
                && this.expiresAt != null
                && Instant.now().isBefore(this.expiresAt);
    }

    /**
     * Đánh dấu token hiện tại đã được thay thế.
     *
     * @param nextTokenId ID của refresh token mới.
     */
    public void rotate(UUID nextTokenId) {
        if (this.status != TokenStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Chỉ refresh token ACTIVE mới được rotate."
            );
        }

        if (nextTokenId == null) {
            throw new IllegalArgumentException(
                    "ID của refresh token thay thế không được null."
            );
        }

        if (nextTokenId.equals(this.refreshTokenId)) {
            throw new IllegalArgumentException(
                    "Refresh token mới phải có ID khác token cũ."
            );
        }

        this.status = TokenStatus.ROTATED;
        this.rotatedAt = Instant.now();
        this.replacedById = nextTokenId;
    }

    /**
     * Thu hồi refresh token.
     */
    public void revoke() {
        if (this.status == TokenStatus.REVOKED) {
            return;
        }

        this.status = TokenStatus.REVOKED;
        this.revokedAt = Instant.now();
    }

    /**
     * Tạo hash SHA-256 từ refresh token dạng thô.
     * Chỉ lưu hash trong database, không lưu token thô.
     */
    public static String hashToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new IllegalArgumentException(
                    "Refresh token không được null hoặc rỗng."
            );
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(
                    rawToken.getBytes(StandardCharsets.UTF_8)
            );

            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(
                    "Không hỗ trợ thuật toán SHA-256.", e
            );
        }
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }

        if (o == null || getClass() != o.getClass()) {
            return false;
        }

        RefreshToken that = (RefreshToken) o;

        return this.refreshTokenId != null
                && Objects.equals(this.refreshTokenId, that.refreshTokenId);
    }

    @Override
    public int hashCode() {
        return getClass().hashCode();
    }
}