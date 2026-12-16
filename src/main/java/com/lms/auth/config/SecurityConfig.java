package com.lms.auth.config;

import javax.crypto.spec.SecretKeySpec;
import java.util.Set;
import java.util.UUID;

import com.lms.common.context.filter.GatewayIdentityFilter;
import com.lms.common.context.jwt.JwtTokenDecoder;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;

import com.lms.auth.service.TokenBlacklistService;

/**
 * Cấu hình bảo mật Spring Security cho Auth Service.
 * Thiết lập các endpoint công khai (Public) như Ping, Actuator, Swagger, Auth endpoints.
*    // Cho phép truy cập không cần xác thực tới Ping / Health Check endpoints
    .requestMatchers("/ping", "/api/v1/ping/**").permitAll()
    // Cho phép Actuator & Prometheus
    .requestMatchers("/actuator/**").permitAll()
    // Cho phép tài liệu API Swagger / OpenAPI
    .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
    // Cho phép các endpoint xác thực công khai
    .requestMatchers("/api/v1/auth/**").permitAll()
    // Endpoint nội bộ cho BFF / Microservices
    .requestMatchers("/internal/**").permitAll()
    // Các request còn lại yêu cầu xác thực
    .anyRequest().authenticated()
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final Set<String> ANONYMOUS_AUTH_PATHS = Set.of(
        "/api/v1/auth/login",
        "/api/v1/auth/register",
        "/api/v1/auth/refresh-token",
        "/api/v1/auth/forgot-password",
        "/api/v1/auth/resend-otp",
        "/api/v1/auth/verify-otp",
        "/api/v1/auth/password-reset/confirm",
        "/api/v1/auth/reset-password"
    );

    private final String[] PUBLIC_ENDPOINTS = {
        "/ping", "/api/v1/ping/**",
        "/actuator/**",
        "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
        "/api/v1/auth/**", "/api/v1/admin/**", "/api/v1/me",
        "/api/internal/**", "/internal/**"
    };

    private boolean isAnonymousAuthRequest(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String uri = request.getRequestURI();
        if (uri == null) {
            return false;
        }
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }
        if (HttpMethod.GET.matches(request.getMethod()) && "/api/v1/auth/captcha".equals(uri)) {
            return true;
        }
        if (!HttpMethod.POST.matches(request.getMethod())) {
            return false;
        }
        return ANONYMOUS_AUTH_PATHS.contains(uri);
    }

    @Value("${lms.jwt.secret-key}")
    private String secretKey;

    // Mã hóa và kiểm tra mật khẩu bằng BCrypt
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
    
    // Config Filter of Spring Security bằng OAuth2
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity httpSecurity,
            JwtDecoder jwtDecoder,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            BearerTokenResolver bearerTokenResolver) throws Exception {
        // Cho phép CORS
        httpSecurity.cors(Customizer.withDefaults());

        // Cấp phép truy cập với API public 
        httpSecurity.authorizeHttpRequests(request -> 
            request.requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(
                    "/ping", "/api/v1/ping/**",
                    "/actuator/**",
                    "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html",
                    "/internal/**", "/api/internal/**"
                ).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/captcha").permitAll()
                .requestMatchers(HttpMethod.POST, PUBLIC_ENDPOINTS).permitAll()
                .anyRequest().authenticated()
        );

        // Đăng ký một Authentication Provider JWT
        httpSecurity.oauth2ResourceServer(oauth2 ->
            oauth2.bearerTokenResolver(bearerTokenResolver)
                .jwt(jwt -> jwt
                    .decoder(jwtDecoder)
                    .jwtAuthenticationConverter(jwtAuthenticationConverter)
                )
        );
        
        // Bảo vệ chống CSRF trạng thái tắt (disable)
        httpSecurity.csrf(AbstractHttpConfigurer::disable);

        return httpSecurity.build();
    }

    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return request -> isAnonymousAuthRequest(request) ? null : delegate.resolve(request);
    }

    @Bean
    GatewayIdentityFilter gatewayIdentityFilter(JwtTokenDecoder jwtTokenDecoder) {
        return new GatewayIdentityFilter(jwtTokenDecoder) {
            @Override
            protected boolean shouldNotFilter(HttpServletRequest request) {
                return isAnonymousAuthRequest(request);
            }
        };
    }

    @Bean
    public org.springframework.web.cors.CorsConfigurationSource corsConfigurationSource() {
        org.springframework.web.cors.CorsConfiguration configuration = new org.springframework.web.cors.CorsConfiguration();
        configuration.setAllowedOriginPatterns(java.util.List.of("http://localhost:*", "http://127.0.0.1:*"));
        configuration.setAllowedMethods(java.util.List.of("GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS", "HEAD"));
        configuration.setAllowedHeaders(java.util.List.of("*"));
        configuration.setAllowCredentials(true);
        org.springframework.web.cors.UrlBasedCorsConfigurationSource source = new org.springframework.web.cors.UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    // Định nghĩa jwtDecoder
    @Bean // đóng vai trò là cách đăng ký một dịch vụ vào hệ thống
    JwtDecoder jwtDecoder(TokenBlacklistService tokenBlacklistService){
        SecretKeySpec secretKeySpec = new SecretKeySpec(secretKey.getBytes(), "HS512");
        NimbusJwtDecoder decoder = NimbusJwtDecoder
            .withSecretKey(secretKeySpec)
            .macAlgorithm(MacAlgorithm.HS512)
            .build();
        OAuth2TokenValidator<Jwt> blacklistValidator = jwt -> {
            String jti = jwt.getId();
            String subject = jwt.getSubject();
            if (jti == null || subject == null || tokenBlacklistService.exists(jti)) {
                return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Token đã bị vô hiệu hóa", null)
                );
            }
            UUID userId;
            try {
                userId = UUID.fromString(subject);
            } catch (IllegalArgumentException e) {
                return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Token không hợp lệ", null)
                );
            }

            Object tokenVersionClaim = jwt.getClaims().get("tokenVersion");
            if (tokenVersionClaim != null && !(tokenVersionClaim instanceof Number)) {
                return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Token không hợp lệ", null)
                );
            }
            long tokenVersion = tokenVersionClaim instanceof Number number
                ? number.longValue()
                : 0L;
            if (!tokenBlacklistService.isTokenVersionCurrent(
                    userId,
                    tokenVersion
            )) {
                return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token", "Token đã bị vô hiệu hóa", null)
                );
            }
            return OAuth2TokenValidatorResult.success();
        };
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefault(),
            blacklistValidator
        ));
        return decoder;
    }

    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter rolesConverter =
                new JwtGrantedAuthoritiesConverter();
        rolesConverter.setAuthoritiesClaimName("roles");
        rolesConverter.setAuthorityPrefix("");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(rolesConverter);
        return converter;
    }
}
