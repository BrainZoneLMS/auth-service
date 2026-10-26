package com.lms.auth.service.strategy;

import com.lms.auth.dto.request.LoginRequest;
import com.lms.auth.entity.User;

/**
 * Hợp đồng chung (Strategy Interface) cho các phương thức xác thực danh tính.
 * Cho phép linh hoạt mở rộng các phương thức đăng nhập mới (Google, Facebook...)
 * mà không cần sửa đổi luồng cấp phát JWT Token chính.
 */
public interface AuthStrategy {

    /**
     * Trả về loại phương thức xác thực mà Strategy này đảm nhiệm.
     *
     * @return AuthType tương ứng (EMAIL_PASSWORD, GOOGLE, FACEBOOK...)
     */
    AuthType getSupportedType();

    /**
     * Thực hiện kiểm tra thông tin và xác thực người dùng.
     *
     * @param request dữ liệu yêu cầu đăng nhập từ client
     * @return đối tượng User đã được xác thực thành công
     * @throws com.lms.auth.exception.InvalidCredentialsException nếu thông tin xác thực không đúng
     * @throws com.lms.auth.exception.AccountLockedException      nếu tài khoản đang bị khóa
     */
    User authenticate(LoginRequest request);
}
