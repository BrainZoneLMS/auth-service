package com.lms.auth.repository;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.lms.auth.entity.Role;

@Repository 
public interface RoleRepository  extends JpaRepository<Role, UUID>{
    // 1. Tìm role theo code
    Optional <Role> findByCode(String code);
    // 2. Tìm role nhiều vai trò
    Set<Role> findByCodeIn(Set<String> code);
}
