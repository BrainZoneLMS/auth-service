package com.lms.auth.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi email đã tồn tại trong hệ thống khi đăng ký.
 * Mặc định trả về HTTP 409 Conflict (RFC 7807 EMAIL_ALREADY_EXISTS).
 */
public class EmailAlreadyExistsException extends BaseLmsException {
    public EmailAlreadyExistsException(String message) {
        super(ErrorCode.EMAIL_ALREADY_EXISTS, HttpStatus.CONFLICT, message);
    }
}
