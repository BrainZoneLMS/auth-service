package com.lms.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO thông báo kết quả chung cho các API không trả về payload thực thể.
 * Ví dụ: POST /api/v1/auth/password-reset/request -> { "message": "RESET_REQUEST_ACCEPTED" }
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MessageResponse {
    private String message;
    private Object data; // Có thể là String, Map, List, hoặc bất kỳ đối tượng nào khác
}
