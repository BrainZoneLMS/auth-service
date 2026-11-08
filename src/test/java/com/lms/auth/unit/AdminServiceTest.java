package com.lms.auth.unit;

import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.User.UserStatus;
import com.lms.auth.repository.RoleRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.auth.service.AdminService;
import com.lms.auth.service.AuditLogService;
import com.lms.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AuditLogService auditLogService;

    @InjectMocks
    private AdminService adminService;

    @Test
    @DisplayName("assignRoleToUser - thành công và tự động ghi Audit Log ROLES_REPLACED")
    void assignRoleToUser_Success_RecordsAuditLog() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().userId(userId).email("user@lms.com").build();
        Role instructorRole = Role.builder().code("ROLE_INSTRUCTOR").name("Instructor").build();

        when(userRepository.findByIdWithRoles(userId)).thenReturn(Optional.of(user));
        when(roleRepository.findByCodeIn(Set.of("ROLE_INSTRUCTOR"))).thenReturn(Set.of(instructorRole));

        adminService.assignRoleToUser(userId, Set.of("ROLE_INSTRUCTOR"));

        verify(userRepository, times(1)).save(user);
        verify(auditLogService, times(1)).record(any(), eq(userId), eq("ROLES_REPLACED"), eq("USER"), eq(userId.toString()), any());
    }

    @Test
    @DisplayName("deleteUser - thành công và tự động ghi Audit Log USER_DELETED")
    void deleteUser_Success_RecordsAuditLog() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().userId(userId).email("user@lms.com").build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));

        adminService.deleteUser(userId);

        verify(userRepository, times(1)).delete(user);
        verify(auditLogService, times(1)).record(any(), eq(userId), eq("USER_DELETED"), eq("USER"), eq(userId.toString()), any());
    }

    @Test
    @DisplayName("updateUserStatus - khóa tài khoản thành công và ghi Audit Log USER_LOCKED")
    void updateUserStatus_Lock_Success_RecordsAuditLog() {
        UUID userId = UUID.randomUUID();
        when(userRepository.updateUserStatus(userId, UserStatus.LOCKED)).thenReturn(1);

        adminService.updateUserStatus(userId, UserStatus.LOCKED);

        verify(auditLogService, times(1)).record(any(), eq(userId), eq("USER_LOCKED"), eq("USER"), eq(userId.toString()), any());
    }

    @Test
    @DisplayName("updateUserStatus - thất bại khi user_id không tồn tại")
    void updateUserStatus_NotFound_ThrowsException() {
        UUID userId = UUID.randomUUID();
        when(userRepository.updateUserStatus(userId, UserStatus.LOCKED)).thenReturn(0);

        assertThrows(ResourceNotFoundException.class, () -> adminService.updateUserStatus(userId, UserStatus.LOCKED));
    }
}
