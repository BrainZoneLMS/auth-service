package com.lms.auth.controller;

import java.util.UUID;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.AvatarStorageService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;
import com.lms.common.exception.ResourceNotFoundException;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller quản lý thông tin tài khoản cá nhân của người dùng (CB-01 §3.1, DES-SRV-01 §5.1).
 * Hỗ trợ xem thông tin cá nhân, cập nhật profile, đổi mật khẩu và xem/upload ảnh đại diện từ file/thư mục.
 */
@RestController 
@RequestMapping({"/api/v1/users", "/api/v1/user"})
@RequiredArgsConstructor 
public class UserController {

    private final UserService userService;
    private final AuthService authService;
    private final AvatarStorageService avatarStorageService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    @PatchMapping("/me")
    public ApiResponse<UserResponse> updateProfile(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UpdateProfileRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        String name = request.getFullName() != null ? request.getFullName() : request.getUserName();
        userService.updateProfile(userId, name, request.getAvatarObjectKey(), request.getBio(), request.getPhoneNumber());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    @PostMapping("/me/change-password")
    public ResponseEntity<Void> changePassword(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody ChangePasswordRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        authService.changePassword(userId, request.getCurrentPassword(), request.getNewPassword());
        return ResponseEntity.noContent().build();
    }

    /**
     * Tải và trả về dữ liệu file ảnh đại diện (Avatar) từ thư mục lưu trữ cục bộ.
     */
    @GetMapping("/avatar/{filename:.+}")
    public ResponseEntity<Resource> getAvatarImage(@PathVariable("filename") String filename) {
        Resource resource = avatarStorageService.loadAvatarAsResource(filename);
        MediaType mediaType = avatarStorageService.determineContentType(filename);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CACHE_CONTROL, "max-age=86400, public")
                .body(resource);
    }

    /**
     * Lấy ảnh avatar trực tiếp theo userId của người dùng từ thư mục lưu trữ.
     */
    @GetMapping("/{userId}/avatar")
    public ResponseEntity<Resource> getUserAvatar(@PathVariable("userId") UUID userId) {
        UserResponse user = userService.userInfo(userId);
        String avatarKey = user.getAvatarUrl();
        if (avatarKey == null || avatarKey.isBlank()) {
            throw new ResourceNotFoundException("Người dùng chưa thiết lập ảnh avatar");
        }

        Resource resource = avatarStorageService.loadAvatarAsResource(avatarKey);
        MediaType mediaType = avatarStorageService.determineContentType(avatarKey);

        return ResponseEntity.ok()
                .contentType(mediaType)
                .header(HttpHeaders.CACHE_CONTROL, "max-age=86400, public")
                .body(resource);
    }

    /**
     * Tải lên file ảnh đại diện mới từ máy tính/thiết bị, lưu vào thư mục và cập nhật profile người dùng.
     */
    @PostMapping(value = "/me/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<UserResponse> uploadAvatar(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        String savedFilename = avatarStorageService.saveAvatar(userId, file);
        userService.updateProfile(userId, null, savedFilename, null, null);

        return ApiResponse.ok(userService.userInfo(userId));
    }
}
