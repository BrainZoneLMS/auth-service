package com.lms.auth.dto.response;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;
import java.util.Map;

/**
 * Response DTO số liệu thống kê người dùng (GET /internal/users/metrics).
 * Dùng nội bộ cho Gateway/BFF Admin Dashboard.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserMetricsResponse {

    private long total;

    private long active;

    private long pendingVerification;

    private long locked;

    private Map<String, Long> byRole;

    private long newUsers;

    private PeriodDto period;

    private Instant asOf;

    /**
     * DTO khoảng thời gian thống kê.
     */
    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class PeriodDto {
        private Instant from;
        private Instant to;
    }
}
