package com.lms.auth.unit;

import com.lms.auth.controller.UserMetricsController;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserMetricsControllerTest {

    @Mock
    private UserService userService;

    @InjectMocks
    private UserMetricsController userMetricsController;

    @Test
    @DisplayName("getUserMetrics - trả về ApiResponse bao bọc UserMetricsResponse theo chuẩn DES-SRV-01 §5.2")
    void getUserMetrics_ReturnsMetricsResponse() {
        UserMetricsResponse mockMetrics = UserMetricsResponse.builder()
                .total(100)
                .active(90)
                .pendingVerification(5)
                .locked(5)
                .byRole(Map.of("ROLE_STUDENT", 80L, "ROLE_INSTRUCTOR", 15L, "ROLE_ADMIN", 5L))
                .newUsers(10)
                .asOf(Instant.now())
                .build();

        when(userService.getUserMetrics()).thenReturn(mockMetrics);

        ApiResponse<UserMetricsResponse> response = userMetricsController.getUserMetrics();

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(100, response.getData().getTotal());
        assertEquals(90, response.getData().getActive());
        assertEquals(5, response.getData().getLocked());
        assertEquals(80L, response.getData().getByRole().get("ROLE_STUDENT"));
    }

    @Test
    @DisplayName("getUserInfo - trả về ApiResponse bao bọc UserResponse cho internal microservices")
    void getUserInfo_ReturnsUserResponse() {
        UUID userId = UUID.randomUUID();
        UserResponse mockUser = UserResponse.builder()
                .userId(userId)
                .email("internal@lms.com")
                .build();

        when(userService.userInfo(userId)).thenReturn(mockUser);

        ApiResponse<UserResponse> response = userMetricsController.getUserInfo(userId);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(userId, response.getData().getUserId());
    }
}
