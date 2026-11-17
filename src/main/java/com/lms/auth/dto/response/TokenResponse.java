package com.lms.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Date;
import java.util.Set;
import java.util.UUID;

/**
 * Response DTO trả về cặp token xác thực và thông tin tóm tắt người dùng
 * (Dùng cho login và refresh-token).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TokenResponse {

    private String accessToken;

    @Builder.Default
    private String tokenType = "Bearer";

    @Builder.Default
    private long expiresIn = 900; // 15 phút (giây)

    private String refreshToken;

    @JsonIgnore
    private Date createdAt;

    @Builder.Default
    private long refreshExpiresIn = 604800; // 7 ngày (giây)

    private UserSummary user;

    public static class TokenResponseBuilder {
        public TokenResponseBuilder createdAt(Date createdAt) {
            this.createdAt = createdAt;
            return this;
        }
    }

    /**
     * DTO thông tin rút gọn của người dùng kèm theo token xác thực.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class UserSummary {
        @JsonProperty("userId")
        @JsonAlias("id")
        private UUID userId;

        private String email;
        private String fullName;
        private Set<String> roles;

        @JsonIgnore
        public UUID getId() {
            return userId;
        }

        public void setId(UUID id) {
            this.userId = id;
        }

        public static class UserSummaryBuilder {
            public UserSummaryBuilder id(UUID id) {
                this.userId = id;
                return this;
            }
        }
    }
}
