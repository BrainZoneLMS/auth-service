package com.lms.auth.exception;

import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.BaseLmsException;
import org.springframework.http.HttpStatus;

/**
 * Ngoại lệ ném ra khi mã CAPTCHA bị thiếu, hết hạn hoặc nhập sai.
 * Trả về HTTP 400 Bad Request.
 */
public class InvalidCaptchaException extends BaseLmsException {
    public InvalidCaptchaException(String message) {
        super(ErrorCode.VALIDATION_FAILED, HttpStatus.BAD_REQUEST, message);
    }
}
