package com.lms.auth.repository;

import com.lms.auth.entity.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA Repository quản lý bảng users trong PostgreSQL (auth_db).
 * Khóa chính là user_id kiểu UUID.
 */
/*
    với userRepostory, bạn có thể thực hiện các thao tác CRUD (Create, Read, Update, Delete) trên bảng users mà không cần viết SQL thủ công.
    Spring Data JPA sẽ tự động triển khai các phương thức cơ bản dựa trên tên phương thức và các annotation được cung cấp trong interface này.
    Ví dụ:
    - findById(UUID userId): Tìm kiếm một người dùng theo user_id.
    - findAll(Pageable pageable): Lấy danh sách tất cả người dùng với phân trang
    - save(User user): Lưu hoặc cập nhật thông tin người dùng.
    - deleteById(UUID userId): Xóa người dùng theo user_id.
    Bạn cũng có thể định nghĩa các phương thức tùy chỉnh bằng cách sử dụng @Query hoặc các từ khóa truy vấn của Spring Data JPA.    
*/
@Repository 
public interface UserRepository extends JpaRepository<User, UUID> {

    //Kiểm tra sự tồn tại của người dùng theo email (email là duy nhất trong bảng users) - đăng ký
    boolean existsByEmail(String email);

    //Tìm người dùng theo email (email là duy nhất trong bảng users) - đã đăng nhập
    Optional<User> findByEmail(String email);

    //Tìm người dùng theo email và vai trò (role) - theo phân quyền
    @Query("SELECT u FROM User u LEFT JOIN FETCH u.roles WHERE u.email = :email")
    Optional<User> findByEmailWithRoles(@Param("email") String email);

    //Phân trang danh sách người dùng theo trạng thái
    Page<User> findAllByStatus(User.UserStatus status, Pageable pageable);
}