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
        when(userProfileRepository.updateProfile(eq(userId), eq("New Name"), eq("new/avatar.png"), eq("New Bio")))
                .thenReturn(1);

        userService.updateProfile(userId, "New Name", "new/avatar.png", "New Bio");

        verify(userProfileRepository).updateProfile(userId, "New Name", "new/avatar.png", "New Bio");
    }

    @Test
    @DisplayName("updateProfile - ném IllegalArgumentException khi không có trường nào được truyền")
    void testUpdateProfileAllNull() {
        UUID userId = UUID.randomUUID();
        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(userId, null, null, null)
        );
    }

    @Test
    @DisplayName("updateProfile - ném IllegalArgumentException khi user profile không tìm thấy")
    void testUpdateProfileNotFound() {
        UUID userId = UUID.randomUUID();
        when(userProfileRepository.updateProfile(any(), any(), any(), any())).thenReturn(0);

        assertThrows(IllegalArgumentException.class, () ->
                userService.updateProfile(userId, "Name", null, null)
        );
    }
}
