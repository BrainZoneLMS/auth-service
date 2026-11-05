package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;

import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import lombok.RequiredArgsConstructor;

@Controller 
@RequestMapping ("/api/internal")
@RequiredArgsConstructor
public class UserMetricsController {
    private final UserService userService;

    // 1. Lấy thông tin người dùng theo userId
    @GetMapping("/users/{userId}")
    public ApiResponse<UserResponse> getUserInfo(@PathVariable("userId") UUID userId) {
        UserResponse response = userService.userInfo(userId);
        return ApiResponse.ok(response);
    }
}
