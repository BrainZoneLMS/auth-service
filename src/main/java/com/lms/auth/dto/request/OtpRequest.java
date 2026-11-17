package com.lms.auth.dto.request;

import com.lms.auth.service.OtpService;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder 
@AllArgsConstructor 
@NoArgsConstructor 
public class OtpRequest {
    private String email;
    private OtpService.OtpType otpType;
}
