package com.lms.auth.exception;

import com.lms.common.dto.common.LmsProblemDetail;
import com.lms.common.enums.ErrorCode;
import com.lms.common.exception.GlobalExceptionHandlerBase;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.net.URI;
import java.time.Instant;

/**
 * Xử lý ngoại lệ bổ sung cho Auth Service theo chuẩn RFC 7807 (ADR-009).
 * Ưu tiên cao hơn bộ xử lý gốc để bắt các lỗi HTTP sai method, sai body, 404.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class AuthExceptionHandler extends GlobalExceptionHandlerBase {

    private static final String ERROR_BASE_URI = "https://api.lms.com/errors/";

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<LmsProblemDetail> handleMethodNotSupported(
            HttpRequestMethodNotSupportedException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create(ERROR_BASE_URI + ErrorCode.INVALID_REQUEST.name()))
                .title("Phương thức HTTP không được hỗ trợ")
                .status(HttpStatus.METHOD_NOT_ALLOWED.value())
                .detail(String.format("Phương thức '%s' không được hỗ trợ cho endpoint này. Vui lòng sử dụng POST.", ex.getMethod()))
                .instance(request != null ? request.getRequestURI() : "")
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED).body(problem);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<LmsProblemDetail> handleNoResourceFound(
            NoResourceFoundException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create(ERROR_BASE_URI + "NOT_FOUND"))
                .title("Tài nguyên không tìm thấy")
                .status(HttpStatus.NOT_FOUND.value())
                .detail(String.format("Không tìm thấy đường dẫn tài nguyên: %s", ex.getResourcePath()))
                .instance(request != null ? request.getRequestURI() : "")
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<LmsProblemDetail> handleMessageNotReadable(
            HttpMessageNotReadableException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create(ERROR_BASE_URI + ErrorCode.INVALID_REQUEST.name()))
                .title("Nội dung Request Body không hợp lệ")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail("Dữ liệu gửi lên không đúng định dạng JSON hoặc thiếu Body.")
                .instance(request != null ? request.getRequestURI() : "")
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.badRequest().body(problem);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<LmsProblemDetail> handleAccessDenied(
            AccessDeniedException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create(ERROR_BASE_URI + "FORBIDDEN"))
                .title("Không có quyền truy cập")
                .status(HttpStatus.FORBIDDEN.value())
                .detail("Bạn không có đủ quyền hạn để thực hiện thao tác này.")
                .instance(request != null ? request.getRequestURI() : "")
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(problem);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<LmsProblemDetail> handleIllegalArgument(
            IllegalArgumentException ex, HttpServletRequest request) {
        LmsProblemDetail problem = LmsProblemDetail.builder()
                .type(URI.create(ERROR_BASE_URI + ErrorCode.INVALID_REQUEST.name()))
                .title("Yêu cầu không hợp lệ")
                .status(HttpStatus.BAD_REQUEST.value())
                .detail(ex.getMessage())
                .instance(request != null ? request.getRequestURI() : "")
                .code(ErrorCode.INVALID_REQUEST)
                .timestamp(Instant.now())
                .build();
        return ResponseEntity.badRequest().body(problem);
    }
}
