package com.lms.auth.dto.request;

import java.util.List;
import java.util.UUID;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO lấy thông tin hàng loạt người dùng cho các microservices nội bộ (POST /internal/users/batch).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserBatchRequest {

    @NotEmpty(message = "Danh sách userIds không được để trống")
    @Size(max = 100, message = "Không được truy vấn quá 100 người dùng mỗi lần")
    private List<UUID> userIds;
}
