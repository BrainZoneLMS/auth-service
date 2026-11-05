
package com.lms.auth.dto.response;

import com.lms.auth.entity.User;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterResponse {

    private UUID userId;
    private User.UserStatus status;
    private Set<String> roles;
    private String message;

    public static RegisterResponse from(User user, String message) {
        return RegisterResponse.builder()
                .userId(user.getUserId())
                .status(user.getStatus())
                .roles(user.getRoles() == null
                        ? Set.of()
                        : user.getRoles().stream()
                                .map(role -> role.getCode())
                                .collect(Collectors.toSet()))
                .message(message)
                .build();
    }

    public static RegisterResponse from(User user) {
        return from(user, "REGISTRATION_ACCEPTED");
    }
}
