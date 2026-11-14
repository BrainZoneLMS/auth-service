package com.lms.auth.service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lms.auth.dto.mapper.UserMapper;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.entity.Role;
import com.lms.auth.entity.User;
import com.lms.auth.entity.UserProfile;
import com.lms.auth.repository.UserProfileRepository;
import com.lms.auth.repository.UserRepository;
import com.lms.common.dto.api.PageResponse;
import com.lms.common.exception.ResourceNotFoundException;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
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

    // 1b. Tra cứu danh sách người dùng có phân trang và bộ lọc động (q, status, role) theo chuẩn CB-01 & DES-SRV-01
    public PageResponse<UserResponse> searchUsers(String q, User.UserStatus status, String role, Pageable pageable) {
        Pageable safePageable = sanitizePageable(pageable);

        boolean hasFilter = (q != null && !q.isBlank()) || status != null || (role != null && !role.isBlank());

        Page<User> userPage;
        if (hasFilter) {
            Specification<User> spec = createUserSpecification(q, status, role);
            userPage = userRepository.findAll(spec, safePageable);
        } else {
            userPage = userRepository.findAll(safePageable);
        }

        return buildPageResponse(userPage);
    }

    // 1c. Lấy danh sách người dùng có phân trang (không bộ lọc bổ sung)
    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        return searchUsers(null, null, null, pageable);
    }

    // Giới hạn an toàn phân trang (tối đa 100 bản ghi/trang theo DES-SRV-01 §5.1)
    private Pageable sanitizePageable(Pageable pageable) {
        if (pageable == null) {
            return PageRequest.of(0, 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        }
        if (pageable.getPageSize() > 100) {
            return PageRequest.of(pageable.getPageNumber(), 100, pageable.getSort());
        }
        return pageable;
    }

    // Tạo Specification tìm kiếm động theo email, họ tên, trạng thái và vai trò
    private Specification<User> createUserSpecification(String q, User.UserStatus status, String role) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // 1. Lọc theo trạng thái tài khoản
            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            // 2. Lọc theo từ khóa q (khớp với email hoặc fullName trong user_profiles)
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";

                Predicate emailMatch = cb.like(cb.lower(root.get("email")), pattern);

                Subquery<UUID> profileSubquery = query.subquery(UUID.class);
                Root<UserProfile> profileRoot = profileSubquery.from(UserProfile.class);
                profileSubquery.select(profileRoot.get("userId"))
                        .where(cb.like(cb.lower(profileRoot.get("fullName")), pattern));
                Predicate nameMatch = root.get("userId").in(profileSubquery);

                predicates.add(cb.or(emailMatch, nameMatch));
            }

            // 3. Lọc theo vai trò người dùng (sử dụng subquery tránh duplicate rows trong phân trang)
            if (role != null && !role.isBlank()) {
                String normalizedRole = role.trim().toUpperCase();
                if (!normalizedRole.startsWith("ROLE_")) {
                    normalizedRole = "ROLE_" + normalizedRole;
                }

                Subquery<UUID> roleSubquery = query.subquery(UUID.class);
                Root<User> roleUserRoot = roleSubquery.from(User.class);
                Join<User, Role> roleJoin = roleUserRoot.join("roles");
                roleSubquery.select(roleUserRoot.get("userId"))
                        .where(cb.equal(cb.upper(roleJoin.get("code")), normalizedRole));

                predicates.add(root.get("userId").in(roleSubquery));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // Ánh xạ User kết hợp UserProfile sang UserResponse để đầy đủ fullName/bio/avatarUrl
    private PageResponse<UserResponse> buildPageResponse(Page<User> userPage) {
        List<User> users = userPage.getContent();
        if (users.isEmpty()) {
            return PageResponse.of(
                    List.of(),
                    userPage.getNumber(),
                    userPage.getSize(),
                    userPage.getTotalElements()
            );
        }

        List<UUID> userIds = users.stream().map(User::getUserId).toList();
        Map<UUID, UserProfile> profileMap = Collections.emptyMap();
        try {
            List<UserProfile> profiles = userProfileRepository.findAllById(userIds);
            if (profiles != null && !profiles.isEmpty()) {
                profileMap = profiles.stream()
                        .filter(Objects::nonNull)
                        .filter(p -> p.getUserId() != null)
                        .collect(Collectors.toMap(UserProfile::getUserId, p -> p, (a, b) -> a));
            }
        } catch (Exception ex) {
            // Trường hợp lỗi truy vấn profile, tiếp tục với map rỗng để không gián đoạn danh sách
        }

        final Map<UUID, UserProfile> finalProfileMap = profileMap;
        List<UserResponse> content = users.stream()
                .map(u -> userMapper.toUserResponse(u, finalProfileMap.get(u.getUserId())))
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
    public void updateProfile(UUID userId, String fullName, String avatar, String bio, String phoneNumber) {
        if (fullName == null && avatar == null && bio == null && phoneNumber == null) {
            throw new IllegalArgumentException("No profile information provided for update");
        }

        int updated = userProfileRepository.updateProfile(userId, fullName, avatar, bio, phoneNumber);

        if (updated == 0) {
            throw new IllegalArgumentException("User profile not found");
        }
    }

    @Transactional(readOnly = false)
    public void updateProfile(UUID userId, String fullName, String avatar, String bio) {
        updateProfile(userId, fullName, avatar, bio, null);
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
