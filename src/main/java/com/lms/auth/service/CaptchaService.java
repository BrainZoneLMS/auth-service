package com.lms.auth.service;

import com.lms.auth.dto.response.CaptchaResponse;
import com.lms.auth.exception.InvalidCaptchaException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.UUID;

/**
 * Dịch vụ sinh và xác thực CAPTCHA dạng ảnh SVG lưu trên Redis (TTL 3 phút, dùng 1 lần).
 * Hoạt động hoàn toàn nội bộ (offline-ready) không phụ thuộc dịch vụ bên thứ 3.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CaptchaService {

    private static final String CAPTCHA_KEY_PREFIX = "auth:captcha:";
    private static final Duration CAPTCHA_TTL = Duration.ofMinutes(3);
    private static final int CODE_LENGTH = 5;
    // Loại bỏ các ký tự dễ nhầm lẫn: 0, O, 1, I, l
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final String[] CHAR_COLORS = {
            "#0B4B52", "#E5382E", "#1D4ED8", "#7C3AED", "#B45309", "#0F766E"
    };
    private static final SecureRandom RANDOM = new SecureRandom();

    private final StringRedisTemplate redisTemplate;

    public CaptchaResponse generateCaptcha() {
        String captchaId = UUID.randomUUID().toString();
        String code = generateRandomCode();
        String redisKey = CAPTCHA_KEY_PREFIX + captchaId;

        redisTemplate.opsForValue().set(redisKey, code, CAPTCHA_TTL);
        String svg = buildSvg(code);
        String dataUri = "data:image/svg+xml;base64,"
                + Base64.getEncoder().encodeToString(svg.getBytes(StandardCharsets.UTF_8));

        return CaptchaResponse.builder()
                .captchaId(captchaId)
                .imageSvg(dataUri)
                .expiresInSeconds(CAPTCHA_TTL.toSeconds())
                .build();
    }

    /**
     * Kiểm tra mã CAPTCHA và xóa ngay lập tức khỏi Redis (one-time use) để chống replay/brute-force.
     */
    public void verifyAndConsume(String captchaId, String captchaAnswer) {
        if (captchaId == null || captchaId.isBlank() || captchaAnswer == null || captchaAnswer.isBlank()) {
            throw new InvalidCaptchaException("Vui lòng nhập mã xác nhận hiển thị trong hình.");
        }

        String redisKey = CAPTCHA_KEY_PREFIX + captchaId.trim();
        String expected = redisTemplate.opsForValue().get(redisKey);
        redisTemplate.delete(redisKey);

        if (expected == null || expected.isBlank()) {
            throw new InvalidCaptchaException("Mã xác nhận đã hết hạn hoặc không hợp lệ. Vui lòng tải mã mới.");
        }

        if (!expected.equalsIgnoreCase(captchaAnswer.trim())) {
            throw new InvalidCaptchaException("Mã xác nhận không chính xác. Vui lòng thử lại với mã mới.");
        }
    }

    private String generateRandomCode() {
        StringBuilder sb = new StringBuilder(CODE_LENGTH);
        for (int i = 0; i < CODE_LENGTH; i++) {
            sb.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return sb.toString();
    }

    private String buildSvg(String code) {
        int width = 168;
        int height = 52;
        StringBuilder svg = new StringBuilder();
        svg.append("<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"").append(width)
           .append("\" height=\"").append(height).append("\" viewBox=\"0 0 ")
           .append(width).append(" ").append(height).append("\">");
        svg.append("<rect width=\"100%\" height=\"100%\" rx=\"10\" fill=\"#F8FAFC\"/>");

        // Đường nhiễu cong nhẹ
        for (int i = 0; i < 4; i++) {
            int x1 = RANDOM.nextInt(30);
            int y1 = RANDOM.nextInt(height);
            int cx = 40 + RANDOM.nextInt(90);
            int cy = RANDOM.nextInt(height);
            int x2 = width - RANDOM.nextInt(30);
            int y2 = RANDOM.nextInt(height);
            String stroke = CHAR_COLORS[RANDOM.nextInt(CHAR_COLORS.length)];
            svg.append("<path d=\"M ").append(x1).append(" ").append(y1)
               .append(" Q ").append(cx).append(" ").append(cy)
               .append(" ").append(x2).append(" ").append(y2)
               .append("\" stroke=\"").append(stroke)
               .append("\" stroke-opacity=\"0.28\" stroke-width=\"1.4\" fill=\"none\"/>");
        }

        // Chấm nhiễu
        for (int i = 0; i < 24; i++) {
            int cx = RANDOM.nextInt(width);
            int cy = RANDOM.nextInt(height);
            int r = 1 + RANDOM.nextInt(2);
            svg.append("<circle cx=\"").append(cx).append("\" cy=\"").append(cy)
               .append("\" r=\"").append(r).append("\" fill=\"#94A3B8\" fill-opacity=\"0.35\"/>");
        }

        // Các ký tự xoay lệch góc ngẫu nhiên
        for (int i = 0; i < code.length(); i++) {
            char ch = code.charAt(i);
            int x = 22 + i * 28 + RANDOM.nextInt(5) - 2;
            int y = 34 + RANDOM.nextInt(7) - 3;
            int angle = RANDOM.nextInt(33) - 16; // -16..+16 deg
            String color = CHAR_COLORS[RANDOM.nextInt(CHAR_COLORS.length)];
            svg.append("<text x=\"").append(x).append("\" y=\"").append(y)
               .append("\" fill=\"").append(color)
               .append("\" font-family=\"Georgia, 'Courier New', serif\" font-size=\"26\" font-weight=\"bold\" ")
               .append("transform=\"rotate(").append(angle).append(" ").append(x).append(" ").append(y).append(")\">")
               .append(ch)
               .append("</text>");
        }

        svg.append("</svg>");
        return svg.toString();
    }
}
