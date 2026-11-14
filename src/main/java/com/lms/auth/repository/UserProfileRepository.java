package com.lms.auth.repository;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import com.lms.auth.entity.UserProfile;

import org.springframework.data.repository.query.Param;

@Repository 
public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    // 1. cập nhật thông tin profile sử dụng COALESCE để loại trừ các trường null ko cần save(). Trường hợp này có thể cập nhật lại trường có cùng thông tin ở database 1 lần nữa
    @Modifying(clearAutomatically = true)
    @Query("""
        UPDATE UserProfile uf
        SET uf.fullName = COALESCE(:fullName, uf.fullName),
            uf.avatarObjectKey = COALESCE(:avatarObjectKey, uf.avatarObjectKey),
            uf.bio = COALESCE(:bio, uf.bio),
            uf.phoneNumber = COALESCE(:phoneNumber, uf.phoneNumber),
            uf.updatedAt = CURRENT_TIMESTAMP
        WHERE uf.userId = :userId
    """)
    int updateProfile(
        @Param("userId") UUID userId,
        @Param("fullName") String fullName,
        @Param("avatarObjectKey") String avatarObjectKey,
        @Param("bio") String bio,
        @Param("phoneNumber") String phoneNumber
    );

    default int updateProfile(UUID userId, String fullName, String avatarObjectKey, String bio) {
        return updateProfile(userId, fullName, avatarObjectKey, bio, null);
    }
}
