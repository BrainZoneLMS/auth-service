package com.lms.auth.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.dto.mapper.UserMapper;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.common.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserMapper userMapper;

    // 1. Lấy danh sách người dùng -- cần phân trang
    public List<UserResponse> listUsers() {
        return userRepository.findAllWithRoles().stream()
                .map(UserResponse::from)
                .toList();
    }

    // 2. Lấy danh thông tin người dùng theo user_id
    public UserResponse userInfo(UUID userId) {
        User user = userRepository.findByIdWithRoles(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + userId));

        UserProfile profile = userProfileRepository.findById(userId).orElse(null);

        return userMapper.toUserResponse(user, profile);
    }

    // 3. Cập nhật profile
    @Transactional(readOnly = false)
    public void updateProfile(UUID userId, String fullName, String avatar, String bio) {
        if (fullName == null && avatar == null && bio == null) {
            throw new IllegalArgumentException("No profile information provided for update");
        }

        int updated = userProfileRepository.updateProfile(userId, fullName, avatar, bio);

        if (updated == 0) {
            throw new IllegalArgumentException("User profile not found");
        }
    }

    // Giữ alias tương thích nếu còn tham chiếu cũ
    @Transactional
    public void updateProlile(UUID userId, String fullName, String avatar, String bio) {
        updateProfile(userId, fullName, avatar, bio);
    }

}
