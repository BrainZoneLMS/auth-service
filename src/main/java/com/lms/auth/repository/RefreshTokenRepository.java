package com.lms.auth.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.lms.auth.entity.RefreshToken;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    // 1. Tìm refresh token theo hash
    Optional<RefreshToken> findByTokenHash(String tokenHash);

    // 2. Kiểm tra refresh token có tồn tại theo hash
    boolean existsByTokenHash(String tokenHash);

    // 3. Tìm tất cả refresh token theo familyId (hỗ trợ phát hiện reuse & revoke family)
    List<RefreshToken> findAllByFamilyId(UUID familyId);

    List<RefreshToken> findAllByUserId(UUID userId);
}
