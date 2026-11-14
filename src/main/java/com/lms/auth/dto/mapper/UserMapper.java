package com.lms.auth.dto.mapper;

import com.lms.auth.dto.response.AuditLogResponse;
import com.lms.auth.dto.response.TokenResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.AuditLog;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Mapper chuyển đổi giữa Entity và DTO.
 * Viết dưới dạng Spring Component tường minh, loại bỏ phụ thuộc vào mã sinh tự động của MapStruct,
 * giúp IDE (VS Code, IntelliJ) nhận diện ngay lập tức mà không gặp lỗi annotation processor.
 */
@Component
public class UserMapper {

    /**
     * Chuyển đổi User và UserProfile thành UserResponse.
     */
    public UserResponse toUserResponse(User user, UserProfile profile) {
        if (user == null && profile == null) {
            return null;
        }

        UserResponse.UserResponseBuilder builder = UserResponse.builder();

        if (user != null) {
            builder.userId(user.getUserId())
                    .email(user.getEmail())
                    .status(user.getStatus())
                    .createdAt(user.getCreatedAt())
                    .updatedAt(user.getUpdatedAt())
                    .lastLoginAt(user.getLastLoginAt())
                    .roles(mapRolesToStrings(user.getRoles()));
        }

        if (profile != null) {
            builder.fullName(profile.getFullName())
                    .userName(profile.getFullName())
                    .phoneNumber(profile.getPhoneNumber())
                    .bio(profile.getBio())
                    .avatarUrl(profile.getAvatarObjectKey());
        }

        return builder.build();
    }

    /**
     * Chuyển đổi User và UserProfile thành TokenResponse.UserSummary.
     */
    public TokenResponse.UserSummary toUserSummary(User user, UserProfile profile) {
        if (user == null && profile == null) {
            return null;
        }

        TokenResponse.UserSummary.UserSummaryBuilder builder = TokenResponse.UserSummary.builder();

        if (user != null) {
            builder.userId(user.getUserId())
                    .email(user.getEmail())
                    .roles(mapRolesToStrings(user.getRoles()));
        }

        if (profile != null) {
            builder.fullName(profile.getFullName());
        }

        return builder.build();
    }

    /**
     * Chuyển đổi AuditLog Entity thành AuditLogResponse DTO.
     */
    public AuditLogResponse toAuditLogResponse(AuditLog auditLog) {
        if (auditLog == null) {
            return null;
        }

        return AuditLogResponse.builder()
                .auditLogId(auditLog.getAuditLogId())
                .actorUserId(auditLog.getActorUserId())
                .targetUserId(auditLog.getTargetUserId())
                .action(auditLog.getAction())
                .resourceType(auditLog.getResourceType())
                .resourceId(auditLog.getResourceId())
                .metadata(auditLog.getMetadata())
                .ipAddress(auditLog.getIpAddress())
                .userAgent(auditLog.getUserAgent())
                .createdAt(auditLog.getCreatedAt())
                .build();
    }

    /**
     * Chuyển đổi tập Role sang tập tên vai trò (Set<String>).
     */
    public Set<String> mapRolesToStrings(Set<Role> roles) {
        if (roles == null) {
            return Collections.emptySet();
        }
        return roles.stream()
                .map(Role::getCode)
                .collect(Collectors.toSet());
    }
}
