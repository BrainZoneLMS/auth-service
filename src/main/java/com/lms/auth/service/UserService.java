package com.lms.auth.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.dto.mapper.UserMapper;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.common.dto.api.PageResponse;
import com.lms.common.exception.ResourceNotFoundException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {

    private final UserRepository userRepository;
    private final UserProfileRepository userProfileRepository;
    private final UserMapper userMapper;

    // 1. Lấy danh sách toàn bộ người dùng (không phân trang)
    public List<UserResponse> listUsers() {
        return userRepository.findAllWithRoles().stream()
                .map(UserResponse::from)
                .toList();
    }

    // 1b. Lấy danh sách người dùng có phân trang (theo chuẩn API Contract)
    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        Page<User> userPage = userRepository.findAll(pageable);
        List<UserResponse> content = userPage.getContent().stream()
                .map(UserResponse::from)
                .toList();

        return PageResponse.of(
                content,
                userPage.getNumber(),
                userPage.getSize(),
                userPage.getTotalElements()
        );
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

    // 4. Thống kê người dùng cho Internal API (GET /internal/users/metrics)
    public UserMetricsResponse getUserMetrics() {
        Instant now = Instant.now();
        Instant from = now.minus(24, ChronoUnit.HOURS);

        long total = userRepository.count();
        long active = userRepository.countByStatus(User.UserStatus.ACTIVE);
        long pending = userRepository.countByStatus(User.UserStatus.PENDING_VERIFICATION);
        long locked = userRepository.countByStatus(User.UserStatus.LOCKED);
        long newUsers = userRepository.countByCreatedAtAfter(from);

        Map<String, Long> byRole = new HashMap<>();
        List<Object[]> roleCounts = userRepository.countUsersByRole();
        if (roleCounts != null) {
            for (Object[] row : roleCounts) {
                if (row.length >= 2 && row[0] != null && row[1] != null) {
                    byRole.put((String) row[0], ((Number) row[1]).longValue());
                }
            }
        }

        return UserMetricsResponse.builder()
                .total(total)
                .active(active)
                .pendingVerification(pending)
                .locked(locked)
                .byRole(byRole)
                .newUsers(newUsers)
                .period(UserMetricsResponse.PeriodDto.builder()
                        .from(from)
                        .to(now)
                        .build())
                .asOf(now)
                .build();
    }
}
