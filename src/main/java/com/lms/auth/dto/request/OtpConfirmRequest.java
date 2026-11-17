package com.lms.auth.dto.request;

import com.lms.auth.service.OtpService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OtpConfirmRequest {
    private String email;
    private OtpService.OtpType otpType;
    private String otp;
}
