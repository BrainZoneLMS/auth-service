package com.lms.auth.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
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
import org.springframework.security.core.GrantedAuthority;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

/**
 * Thực thể Role trong danh mục RBAC (ROLE_STUDENT, ROLE_INSTRUCTOR, ROLE_ADMIN).
 * Khớp với bảng roles trong CSDL PostgreSQL auth_db (Khóa chính: role_id).
 */
@Entity
@Table(name = "roles")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Role implements GrantedAuthority {

    // =========================================================================
    // Hằng số các vai trò mặc định trong hệ thống LMS (RBAC)
    // =========================================================================
    public static final String ROLE_STUDENT = "ROLE_STUDENT";
    public static final String ROLE_INSTRUCTOR = "ROLE_INSTRUCTOR";
    public static final String ROLE_ADMIN = "ROLE_ADMIN";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "role_id", updatable = false, nullable = false)
    private UUID roleId;

    @Column(name = "code", nullable = false, unique = true, length = 40)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    /**
     * Constructor tiện ích để khởi tạo nhanh Role bằng code và tên
     */
    public Role(String code, String name) {
        this.code = code;
        this.name = name;
        this.createdAt = Instant.now();
    }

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
        return this.roleId;
    }

    // =========================================================================
    // Phương thức @Override của Spring Security (GrantedAuthority)
    // =========================================================================

    @Override
    public String getAuthority() {
        return this.code;
    }

    // =========================================================================
    // Các phương thức @Override của Object (equals, hashCode, toString)
    // =========================================================================

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        Role role = (Role) o;
        return Objects.equals(code, role.code);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(code);
    }

    @Override
    public String toString() {
        return "Role{" +
                "roleId=" + roleId +
                ", code='" + code + '\'' +
                ", name='" + name + '\'' +
                '}';
    }
}
