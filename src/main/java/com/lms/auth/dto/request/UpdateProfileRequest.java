package com.lms.auth.dto.request;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request DTO cập nhật hồ sơ cá nhân (PATCH /api/v1/users/me).
 * Không được phép sửa đổi email, roles hoặc status tại endpoint này.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class UpdateProfileRequest {

    @Size(max = 150, message = "Họ và tên không được vượt quá 150 ký tự")
    private String fullName;

    @Size(max = 150, message = "Tên người dùng không được vượt quá 150 ký tự")
    private String userName;

    @Size(max = 500, message = "Tiểu sử không được vượt quá 500 ký tự")
    private String bio;

    @Size(max = 1000, message = "Khóa đối tượng avatar không được vượt quá 1000 ký tự")
    private String avatarObjectKey;

    @Size(max = 1000, message = "Đường dẫn ảnh đại diện không được vượt quá 1000 ký tự")
    private String avatarUrl;

    @Size(max = 20, message = "Số điện thoại không được vượt quá 20 ký tự")
    private String phoneNumber;

    public void setUserName(String userName) {
        this.userName = userName;
        if (this.fullName == null || this.fullName.isBlank()) {
            this.fullName = userName;
        }
    }

    public String getUserName() {
        return userName != null ? userName : fullName;
    }

    public String getEffectiveAvatar() {
        if (avatarObjectKey != null && !avatarObjectKey.isBlank()) {
            return avatarObjectKey.trim();
        }
        if (avatarUrl != null && !avatarUrl.isBlank()) {
            return avatarUrl.trim();
        }
        return null;
    }
}