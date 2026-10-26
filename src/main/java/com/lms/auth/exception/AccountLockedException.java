package com.lms.auth.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi tài khoản đang ở trạng thái LOCKED.
 * Mặc định trả về mã HTTP 403 Forbidden (RFC 7807 ACCOUNT_LOCKED).
 */
public class AccountLockedException extends BaseLmsException {
    public AccountLockedException(String message) {
        super(ErrorCode.ACCOUNT_LOCKED, HttpStatus.FORBIDDEN, message);
    }
}
