package com.lms.auth.service;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.User.UserStatus;
import com.lms.auth.repository.RoleRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AdminService {
    private final RoleRepository roleRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;

    // 1. Chức năng phân quyền người dùng (truyền role mới cho user theo user_id)
    @Transactional
    public void assignRoleToUser(UUID userId, Set<String> roleCodes) {
        // 1. kiểm tra user này có tồn tại ko bằng user_id
        User user = userRepository.findByIdWithRoles(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        // 2. lấy role mới update database (tìm role <- new role)
        Set<Role> roles = roleRepository.findByCodeIn(roleCodes);
        user.setRoles(roles);
        userRepository.save(user);

        // 3. Ghi nhận nhật ký kiểm toán phân quyền
        recordRolesReplacedAudit(userId, roleCodes);
    }

    // 2. Chức năng xóa người dùng theo user_id
    @Transactional
    public void deleteUser(UUID userId) {
        // 1. kiểm tra user này có tồn tại ko bằng user_id
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        // 2. xóa theo user id
        userRepository.delete(user);

        // 3. Ghi nhận nhật ký kiểm toán xóa người dùng
        recordUserDeletedAudit(userId, user.getEmail());
    }

    // 3. Cập nhật trạng thái
    @Transactional
    public void updateUserStatus(UUID userId, UserStatus status) {
        int updated = userRepository.updateUserStatus(userId, status);

        if (updated == 0) {
            throw new ResourceNotFoundException("User Status not found");
        }

        // Ghi nhận nhật ký kiểm toán cập nhật trạng thái
        recordUserStatusUpdatedAudit(userId, status);
    }

    /*---------------- HÀM TIỆN ÍCH GHI NHẬT KÝ KIỂM TOÁN (AUDIT LOG HELPERS) -----------------*/
    // 1. Ghi nhận audit log khi Admin thay đổi vai trò người dùng (ROLES_REPLACED).
    private void recordRolesReplacedAudit(UUID targetUserId, Set<String> newRoles) {
        if (auditLogService == null) return;
        UUID actorId = getCurrentAdminUserId();
        Map<String, Object> metadata = Map.of(
                "newRoles", newRoles != null ? newRoles : Set.of(),
                "actionDetail", "Admin cập nhật quyền người dùng"
        );
        auditLogService.record(actorId, targetUserId, "ROLES_REPLACED", "USER", targetUserId.toString(), metadata);
    }

    // 2. Ghi nhận audit log khi Admin xóa người dùng (USER_DELETED).
    private void recordUserDeletedAudit(UUID targetUserId, String email) {
        if (auditLogService == null) return;
        UUID actorId = getCurrentAdminUserId();
        Map<String, Object> metadata = Map.of(
                "email", email != null ? email : "unknown",
                "actionDetail", "Admin xóa tài khoản người dùng"
        );
        auditLogService.record(actorId, targetUserId, "USER_DELETED", "USER", targetUserId.toString(), metadata);
    }

    // 3. Ghi nhận audit log khi Admin thay đổi trạng thái (USER_LOCKED / USER_STATUS_UPDATED).
    private void recordUserStatusUpdatedAudit(UUID targetUserId, UserStatus status) {
        if (auditLogService == null) return;
        UUID actorId = getCurrentAdminUserId();
        String action = status == UserStatus.LOCKED ? "USER_LOCKED" : "USER_STATUS_UPDATED";
        Map<String, Object> metadata = Map.of(
                "newStatus", status.name(),
                "actionDetail", "Admin thay đổi trạng thái tài khoản"
        );
        auditLogService.record(actorId, targetUserId, action, "USER", targetUserId.toString(), metadata);
    }

    // 4. Trích xuất Admin User ID từ SecurityContextHolder (JWT Claims) nếu có.
    private UUID getCurrentAdminUserId() {
        try {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof Jwt jwt) {
                String sub = jwt.getSubject();
                if (sub != null && !sub.isBlank()) {
                    return UUID.fromString(sub);
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
