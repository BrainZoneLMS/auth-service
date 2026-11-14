package com.lms.auth.service;

import java.io.IOException;
import java.net.MalformedURLException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import com.lms.common.exception.ResourceNotFoundException;

import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;

/**
 * Service quản lý lưu trữ và truy xuất file ảnh avatar từ hệ thống tệp cục bộ (Local Storage).
 * Cung cấp chức năng lưu ảnh đại diện khi tải lên và tải tài nguyên ảnh phục vụ hiển thị.
 */
@Slf4j
@Service
public class AvatarStorageService {

    @Value("${lms.storage.avatar-dir:uploads/avatars}")
    private String avatarDir;

    private Path rootLocation;

    private static final List<String> ALLOWED_EXTENSIONS = List.of(".jpg", ".jpeg", ".png", ".gif", ".webp");
    private static final List<String> ALLOWED_CONTENT_TYPES = List.of(
            "image/jpeg", "image/png", "image/gif", "image/webp"
    );
    private static final long MAX_FILE_SIZE = 5 * 1024 * 1024; // 5MB

    @PostConstruct
    public void init() {
        try {
            this.rootLocation = Paths.get(avatarDir).toAbsolutePath().normalize();
            Files.createDirectories(this.rootLocation);
            log.info("Thư mục lưu trữ avatar khởi tạo tại: {}", this.rootLocation);
        } catch (IOException e) {
            log.error("Không thể khởi tạo thư mục lưu trữ avatar: {}", avatarDir, e);
            throw new IllegalStateException("Không thể khởi tạo thư mục lưu trữ avatar", e);
        }
    }

    /**
     * Lưu file ảnh avatar vào thư mục lưu trữ và trả về tên file duy nhất đã lưu.
     */
    public String saveAvatar(UUID userId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("File ảnh avatar tải lên không được để trống");
        }

        if (file.getSize() > MAX_FILE_SIZE) {
            throw new IllegalArgumentException("Kích thước file ảnh vượt quá giới hạn tối đa 5MB");
        }

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_CONTENT_TYPES.contains(contentType.toLowerCase())) {
            throw new IllegalArgumentException("Định dạng file không hợp lệ. Chỉ chấp nhận JPG, PNG, GIF, WEBP");
        }

        String originalFilename = StringUtils.cleanPath(
                file.getOriginalFilename() != null ? file.getOriginalFilename() : "avatar.png"
        );
        String extension = getFileExtension(originalFilename);
        if (!ALLOWED_EXTENSIONS.contains(extension.toLowerCase())) {
            throw new IllegalArgumentException("Phần mở rộng file không được hỗ trợ: " + extension);
        }

        String newFilename = "avatar-" + userId + "-" + UUID.randomUUID().toString().substring(0, 8) + extension;

        try {
            if (newFilename.contains("..")) {
                throw new SecurityException("Tên file chứa ký tự đường dẫn không hợp lệ");
            }
            Path destinationFile = this.rootLocation.resolve(newFilename).normalize();
            if (!destinationFile.getParent().equals(this.rootLocation)) {
                throw new SecurityException("Không thể lưu file bên ngoài thư mục lưu trữ đã chỉ định");
            }

            Files.copy(file.getInputStream(), destinationFile, StandardCopyOption.REPLACE_EXISTING);
            log.info("Lưu avatar thành công cho userId {}: {}", userId, newFilename);
            return newFilename;
        } catch (IOException e) {
            log.error("Lỗi I/O khi lưu trữ file avatar cho userId {}", userId, e);
            throw new RuntimeException("Lưu trữ file avatar thất bại", e);
        }
    }

    /**
     * Tải file ảnh avatar từ thư mục lưu trữ dưới dạng Spring Resource.
     */
    public Resource loadAvatarAsResource(String filename) {
        if (filename == null || filename.isBlank()) {
            throw new ResourceNotFoundException("Tên file avatar không được để trống");
        }

        try {
            // Lấy tên file gốc an toàn, ngăn chặn tấn công Path Traversal
            String cleanFilename = Paths.get(filename).getFileName().toString();
            Path file = this.rootLocation.resolve(cleanFilename).normalize();

            if (!file.startsWith(this.rootLocation)) {
                throw new SecurityException("Truy cập file ngoài thư mục lưu trữ avatar bị từ chối");
            }

            Resource resource = new UrlResource(file.toUri());
            if (resource.exists() && resource.isReadable()) {
                return resource;
            }

            // Fallback: Kiểm tra file trực tiếp từ đường dẫn tương đối nếu truyền kèm thư mục
            Path directPath = Paths.get(filename).normalize();
            if (Files.exists(directPath) && Files.isReadable(directPath)) {
                return new UrlResource(directPath.toUri());
            }

            throw new ResourceNotFoundException("Không tìm thấy file ảnh avatar: " + filename);
        } catch (MalformedURLException e) {
            throw new ResourceNotFoundException("Đường dẫn file ảnh avatar không hợp lệ: " + filename);
        }
    }

    /**
     * Xác định Content-Type (MediaType) tương ứng với tên file ảnh.
     */
    public MediaType determineContentType(String filename) {
        if (filename == null) {
            return MediaType.IMAGE_JPEG;
        }
        String lower = filename.toLowerCase();
        if (lower.endsWith(".png")) {
            return MediaType.IMAGE_PNG;
        } else if (lower.endsWith(".gif")) {
            return MediaType.IMAGE_GIF;
        } else if (lower.endsWith(".webp")) {
            return MediaType.parseMediaType("image/webp");
        } else if (lower.endsWith(".svg")) {
            return MediaType.parseMediaType("image/svg+xml");
        }
        return MediaType.IMAGE_JPEG;
    }

    private String getFileExtension(String filename) {
        int lastDotIndex = filename.lastIndexOf('.');
        if (lastDotIndex >= 0) {
            return filename.substring(lastDotIndex);
        }
        return ".png";
    }
}
