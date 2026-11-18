package com.lms.auth.controller;

import java.io.IOException;
import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.lms.auth.dto.request.AvatarPresignedUrlRequest;
import com.lms.auth.dto.request.ChangePasswordRequest;
import com.lms.auth.dto.request.UpdateProfileRequest;
import com.lms.auth.dto.response.AvatarPresignedUrlResponse;
import com.lms.auth.dto.response.UserResponse;
import com.lms.auth.service.AuthService;
import com.lms.auth.service.MinioPresignedUrlService;
import com.lms.auth.service.UserService;
import com.lms.common.dto.api.ApiResponse;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * Controller quản lý thông tin tài khoản cá nhân của người dùng (CB-01 §3.1, DES-SRV-01 §5.1).
 * Hỗ trợ xem thông tin cá nhân, cập nhật profile (bao gồm chuỗi URL avatar), đổi mật khẩu và cấp Pre-signed URL cho MinIO.
 */
@RestController 
@RequestMapping({"/api/v1/users", "/api/v1/user"})
@RequiredArgsConstructor 
public class UserController {

    private final UserService userService;
    private final AuthService authService;
    private final MinioPresignedUrlService minioPresignedUrlService;

    @GetMapping("/me")
    public ApiResponse<UserResponse> getMe(@AuthenticationPrincipal Jwt jwt) {
        UUID userId = UUID.fromString(jwt.getSubject());
        return ApiResponse.ok(userService.userInfo(userId));
    }

    /**
     * Sinh Pre-signed URL để client tải trực tiếp ảnh đại diện lên MinIO S3 (DES-SRV-01 §6.4).
     */
    @PostMapping({"/me/avatar/presigned-url", "/me/avatar/upload-url"})
    public ApiResponse<AvatarPresignedUrlResponse> getAvatarPresignedUrl(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody(required = false) AvatarPresignedUrlRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        String filename = (request != null && request.getFilename() != null && !request.getFilename().isBlank())
                ? request.getFilename().trim()
                : "avatar.png";
        String contentType = (request != null && request.getContentType() != null && !request.getContentType().isBlank())
                ? request.getContentType().trim()
                : "image/png";

        AvatarPresignedUrlResponse response = minioPresignedUrlService.generateAvatarUploadUrl(userId, filename, contentType);
        return ApiResponse.ok(response);
    }

    /**
     * Tải ảnh đại diện trực tiếp thông qua Auth Service (Fallback an toàn khi trình duyệt bị chặn CORS tới MinIO S3).
     */
    @PostMapping(value = {"/me/avatar", "/me/avatar/upload"}, consumes = {MediaType.MULTIPART_FORM_DATA_VALUE})
    public ApiResponse<AvatarPresignedUrlResponse> uploadAvatarDirect(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam("file") MultipartFile file) throws IOException {

        UUID userId = UUID.fromString(jwt.getSubject());
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename() : "avatar.png";
        String contentType = file.getContentType() != null ? file.getContentType() : "image/png";

        AvatarPresignedUrlResponse response = minioPresignedUrlService.uploadAvatarDirect(
                userId, filename, contentType, file.getInputStream(), file.getSize());

        // Cập nhật luôn URL ảnh vào cơ sở dữ liệu User Profile
        userService.updateProfile(userId, null, response.getAvatarUrl(), null, null);

        return ApiResponse.ok(response);
    }

    @PatchMapping("/me")
    public ApiResponse<UserResponse> updateProfile(
        @AuthenticationPrincipal Jwt jwt,
        @Valid @RequestBody UpdateProfileRequest request) {
        
        UUID userId = UUID.fromString(jwt.getSubject());
        String name = request.getFullName() != null ? request.getFullName() : request.getUserName();
        String avatar = request.getEffectiveAvatar();
        userService.updateProfile(userId, name, avatar, request.getBio(), request.getPhoneNumber());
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
}
