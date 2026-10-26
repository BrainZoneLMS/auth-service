package com.lms.auth.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi thông tin đăng nhập không hợp lệ (sai email hoặc mật khẩu).
 * Mặc định trả về mã HTTP 401 Unauthorized (RFC 7807 INVALID_CREDENTIALS).
 */
public class InvalidCredentialsException extends BaseLmsException {
    public InvalidCredentialsException(String message) {
        super(ErrorCode.INVALID_CREDENTIALS, HttpStatus.UNAUTHORIZED, message);
    }
}
