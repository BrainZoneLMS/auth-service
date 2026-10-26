package com.lms.auth.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi mật khẩu xác nhận không khớp với mật khẩu chính.
 * Mặc định trả về HTTP 400 Bad Request.
 */
public class PasswordMismatchException extends BaseLmsException {
    public PasswordMismatchException(String message) {
        super(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, message);
    }
}
