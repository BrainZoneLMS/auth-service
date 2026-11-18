package com.lms.auth.unit;

import com.lms.auth.controller.UserMetricsController;
import com.lms.auth.dto.request.UserBatchRequest;
import com.lms.auth.dto.request.UserValidateRequest;
import com.lms.auth.dto.response.UserMetricsResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.dto.response.UserValidateResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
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

    @Test
    @DisplayName("getUsersBatch - trả về ApiResponse bao bọc danh sách UserResponse")
    void getUsersBatch_ReturnsListOfUserResponse() {
        UUID u1 = UUID.randomUUID();
        UUID u2 = UUID.randomUUID();
        List<UUID> userIds = List.of(u1, u2);
        List<UserResponse> mockList = List.of(
                UserResponse.builder().userId(u1).email("u1@lms.com").build(),
                UserResponse.builder().userId(u2).email("u2@lms.com").build()
        );

        when(userService.getUsersBatch(userIds)).thenReturn(mockList);

        ApiResponse<List<UserResponse>> response = userMetricsController.getUsersBatch(
                UserBatchRequest.builder().userIds(userIds).build());

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(2, response.getData().size());
        assertEquals("u1@lms.com", response.getData().get(0).getEmail());
    }

    @Test
    @DisplayName("getUserByEmail - trả về ApiResponse bao bọc UserResponse")
    void getUserByEmail_ReturnsUserResponse() {
        String email = "teacher@lms.com";
        UUID userId = UUID.randomUUID();
        UserResponse mockUser = UserResponse.builder().userId(userId).email(email).build();

        when(userService.getUserByEmail(email)).thenReturn(mockUser);

        ApiResponse<UserResponse> response = userMetricsController.getUserByEmail(email);

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertEquals(email, response.getData().getEmail());
    }

    @Test
    @DisplayName("validateUser - trả về ApiResponse bao bọc UserValidateResponse")
    void validateUser_ReturnsUserValidateResponse() {
        UUID userId = UUID.randomUUID();
        UserValidateResponse mockValidate = UserValidateResponse.builder()
                .userId(userId)
                .valid(true)
                .exists(true)
                .status("ACTIVE")
                .hasRequiredRole(true)
                .message("User is valid")
                .build();

        when(userService.validateUser(userId, "ROLE_INSTRUCTOR")).thenReturn(mockValidate);

        ApiResponse<UserValidateResponse> response = userMetricsController.validateUser(
                UserValidateRequest.builder().userId(userId).requiredRole("ROLE_INSTRUCTOR").build());

        assertNotNull(response);
        assertTrue(response.isSuccess());
        assertTrue(response.getData().isValid());
        assertTrue(response.getData().isHasRequiredRole());
    }
}
