package com.lms.auth.unit;

import com.lms.auth.dto.response.CaptchaResponse;
import com.lms.auth.exception.InvalidCaptchaException;
import com.lms.auth.service.CaptchaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CaptchaServiceTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @InjectMocks
    private CaptchaService captchaService;

    @Test
    @DisplayName("generateCaptcha - tạo SVG data URI và lưu mã 5 ký tự vào Redis với TTL 3 phút")
    void generateCaptcha_StoresCodeInRedisAndReturnsSvg() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);

        CaptchaResponse response = captchaService.generateCaptcha();

        assertNotNull(response.getCaptchaId());
        assertTrue(response.getImageSvg().startsWith("data:image/svg+xml;base64,"));
        assertEquals(180L, response.getExpiresInSeconds());

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq("auth:captcha:" + response.getCaptchaId()), codeCaptor.capture(), eq(Duration.ofMinutes(3)));
        assertEquals(5, codeCaptor.getValue().length());
    }

    @Test
    @DisplayName("verifyAndConsume - chấp nhận đáp án đúng không phân biệt hoa thường và xóa key sau khi dùng")
    void verifyAndConsume_ValidAnswer_PassesAndDeletesKey() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:captcha:cid-1")).thenReturn("K7M9P");

        assertDoesNotThrow(() -> captchaService.verifyAndConsume("cid-1", "k7m9p"));
        verify(redisTemplate).delete("auth:captcha:cid-1");
    }

    @Test
    @DisplayName("verifyAndConsume - sai đáp án ném InvalidCaptchaException và vẫn xóa key chống brute-force")
    void verifyAndConsume_WrongAnswer_ThrowsAndDeletesKey() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:captcha:cid-2")).thenReturn("K7M9P");

        assertThrows(InvalidCaptchaException.class, () -> captchaService.verifyAndConsume("cid-2", "WRONG"));
        verify(redisTemplate).delete("auth:captcha:cid-2");
    }

    @Test
    @DisplayName("verifyAndConsume - hết hạn hoặc rỗng ném InvalidCaptchaException")
    void verifyAndConsume_ExpiredOrBlank_Throws() {
        assertThrows(InvalidCaptchaException.class, () -> captchaService.verifyAndConsume("", "ABCDE"));

        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get("auth:captcha:expired")).thenReturn(null);
        assertThrows(InvalidCaptchaException.class, () -> captchaService.verifyAndConsume("expired", "ABCDE"));
    }
}
