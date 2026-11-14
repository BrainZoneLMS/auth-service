package com.lms.auth.unit;

import com.lms.auth.dto.mapper.UserMapper;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.auth.service.UserService;
import com.lms.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserProfileRepository userProfileRepository;

    private UserMapper userMapper;
    private UserService userService;

    @BeforeEach
    void setUp() {
        userMapper = new UserMapper();
        userService = new UserService(userRepository, userProfileRepository, userMapper);
    }

    @Test
    @DisplayName("userInfo - trả về đầy đủ fullName, bio, avatarUrl từ UserProfile")
    void testUserInfoWithProfile() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .userId(userId)
                .email("user@example.com")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of(Role.builder().code("ROLE_STUDENT").build()))
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        UserProfile profile = UserProfile.builder()
                .userId(userId)
                .fullName("Nguyen Van B")
                .bio("Software Engineer")
                .avatarObjectKey("avatars/u2.png")
                .build();

        when(userRepository.findByIdWithRoles(userId)).thenReturn(Optional.of(user));
        when(userProfileRepository.findById(userId)).thenReturn(Optional.of(profile));

        UserResponse response = userService.userInfo(userId);

        assertNotNull(response);
        assertEquals(userId, response.getUserId());
        assertEquals("user@example.com", response.getEmail());
        assertEquals("Nguyen Van B", response.getFullName());
        assertEquals("Software Engineer", response.getBio());
        assertEquals("avatars/u2.png", response.getAvatarUrl());
    }

    @Test
    @DisplayName("userInfo - khi profile chưa có trong DB vẫn trả về user info bình thường")
    void testUserInfoWithoutProfile() {
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .userId(userId)
                .email("user@example.com")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .build();

        when(userRepository.findByIdWithRoles(userId)).thenReturn(Optional.of(user));
        when(userProfileRepository.findById(userId)).thenReturn(Optional.empty());

        UserResponse response = userService.userInfo(userId);

        assertNotNull(response);
        assertEquals(userId, response.getUserId());
        assertEquals("user@example.com", response.getEmail());
    }

    @Test
    @DisplayName("userInfo - ném ResourceNotFoundException nếu user không tồn tại")
    void testUserInfoNotFound() {
        UUID userId = UUID.randomUUID();
        when(userRepository.findByIdWithRoles(userId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.userInfo(userId));
    }

    @Test
    @DisplayName("updateProfile - thành công khi repository cập nhật được ít nhất 1 dòng")
    void testUpdateProfileSuccess() {
        UUID userId = UUID.randomUUID();
        when(userProfileRepository.updateProfile(eq(userId), eq("New Name"), eq("new/avatar.png"), eq("New Bio"), org.mockito.ArgumentMatchers.isNull()))
                .thenReturn(1);

        userService.updateProfile(userId, "New Name", "new/avatar.png", "New Bio");

        verify(userProfileRepository).updateProfile(userId, "New Name", "new/avatar.png", "New Bio", null);
    }

    @Test
    @DisplayName("updateProfile - thành công khi cập nhật kèm số điện thoại")
    void testUpdateProfileWithPhoneNumberSuccess() {
        UUID userId = UUID.randomUUID();
        when(userProfileRepository.updateProfile(eq(userId), eq("New Name"), eq("new/avatar.png"), eq("New Bio"), eq("0912345678")))
                .thenReturn(1);

        userService.updateProfile(userId, "New Name", "new/avatar.png", "New Bio", "0912345678");

        verify(userProfileRepository).updateProfile(userId, "New Name", "new/avatar.png", "New Bio", "0912345678");
    }

    @Test
    @DisplayName("updateProfile - ném IllegalArgumentException khi không có trường nào được truyền")
    void testUpdateProfileAllNull() {
        UUID userId = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(userId, null, null, null, null)
        );
    }

    @Test
    @DisplayName("updateProfile - ném IllegalArgumentException khi user profile không tìm thấy")
    void testUpdateProfileNotFound() {
        UUID userId = UUID.randomUUID();
        when(userProfileRepository.updateProfile(any(), any(), any(), any(), any())).thenReturn(0);

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(userId, "Name", null, null, null)
        );
    }

    @Test
    @DisplayName("listUsers(Pageable) - trả về PageResponse đúng cấu trúc phân trang")
    void testListUsersWithPageable() {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        User user = User.builder()
                .userId(UUID.randomUUID())
                .email("student@example.com")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .createdAt(Instant.now())
                .build();
        org.springframework.data.domain.Page<User> pageResult = new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(user), pageable, 1
        );

        when(userRepository.findAll(pageable)).thenReturn(pageResult);

        com.lms.common.dto.api.PageResponse<UserResponse> response = userService.listUsers(pageable);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
        assertEquals(0, response.getPage());
        assertEquals(10, response.getSize());
        assertEquals(1, response.getContent().size());
    }

    @Test
    @DisplayName("searchUsers - gọi userRepository.findAll với Specification khi có bộ lọc")
    void testSearchUsersWithFilters() {
        org.springframework.data.domain.Pageable pageable = org.springframework.data.domain.PageRequest.of(0, 10);
        UUID userId = UUID.randomUUID();
        User user = User.builder()
                .userId(userId)
                .email("john@example.com")
                .status(User.UserStatus.ACTIVE)
                .roles(Set.of())
                .createdAt(Instant.now())
                .build();
        UserProfile profile = UserProfile.builder()
                .userId(userId)
                .fullName("John Doe")
                .build();

        org.springframework.data.domain.Page<User> pageResult = new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(user), pageable, 1
        );

        when(userRepository.findAll(any(org.springframework.data.jpa.domain.Specification.class), any(org.springframework.data.domain.Pageable.class)))
                .thenReturn(pageResult);
        when(userProfileRepository.findAllById(any())).thenReturn(java.util.List.of(profile));

        com.lms.common.dto.api.PageResponse<UserResponse> response = userService.searchUsers("john", User.UserStatus.ACTIVE, "ROLE_STUDENT", pageable);

        assertNotNull(response);
        assertEquals(1, response.getTotalElements());
        assertEquals("John Doe", response.getContent().get(0).getFullName());
        assertEquals("john@example.com", response.getContent().get(0).getEmail());
    }

    @Test
    @DisplayName("searchUsers - giới hạn pageSize tối đa 100 theo contract")
    void testSearchUsersMaxPageSize() {
        org.springframework.data.domain.Pageable largePageable = org.springframework.data.domain.PageRequest.of(0, 500);
        org.springframework.data.domain.Page<User> emptyPage = new org.springframework.data.domain.PageImpl<>(
                java.util.List.of(), org.springframework.data.domain.PageRequest.of(0, 100), 0
        );

        when(userRepository.findAll(any(org.springframework.data.domain.Pageable.class))).thenReturn(emptyPage);

        com.lms.common.dto.api.PageResponse<UserResponse> response = userService.searchUsers(null, null, null, largePageable);

        assertNotNull(response);
        assertEquals(0, response.getTotalElements());
    }

    @Test
    @DisplayName("getUserMetrics - tổng hợp và trả về đúng số liệu người dùng")
    void testGetUserMetrics() {
        when(userRepository.count()).thenReturn(100L);
        when(userRepository.countByStatus(User.UserStatus.ACTIVE)).thenReturn(85L);
        when(userRepository.countByStatus(User.UserStatus.PENDING_VERIFICATION)).thenReturn(10L);
        when(userRepository.countByStatus(User.UserStatus.LOCKED)).thenReturn(5L);
        when(userRepository.countByCreatedAtAfter(any())).thenReturn(8L);

        java.util.List<Object[]> roleRows = java.util.List.of(
                new Object[]{"ROLE_STUDENT", 80L},
                new Object[]{"ROLE_INSTRUCTOR", 15L},
                new Object[]{"ROLE_ADMIN", 5L}
        );
        when(userRepository.countUsersByRole()).thenReturn(roleRows);

        com.lms.auth.dto.response.UserMetricsResponse response = userService.getUserMetrics();

        assertNotNull(response);
        assertEquals(100L, response.getTotal());
        assertEquals(85L, response.getActive());
        assertEquals(10L, response.getPendingVerification());
        assertEquals(5L, response.getLocked());
        assertEquals(8L, response.getNewUsers());
        assertEquals(80L, response.getByRole().get("ROLE_STUDENT"));
        assertEquals(15L, response.getByRole().get("ROLE_INSTRUCTOR"));
        assertEquals(5L, response.getByRole().get("ROLE_ADMIN"));
        assertNotNull(response.getPeriod());
        assertNotNull(response.getAsOf());
    }
}
