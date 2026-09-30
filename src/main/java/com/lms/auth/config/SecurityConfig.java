package com.lms.auth.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Cấu hình bảo mật Spring Security cho Auth Service.
 * Thiết lập các endpoint công khai (Public) như Ping, Actuator, Swagger, Auth endpoints.
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Tắt CSRF vì service là RESTful API phi trạng thái (Stateless)
                .csrf(AbstractHttpConfigurer::disable)
                // Cấu hình Session không lưu trạng thái (Stateless qua JWT)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        // Cho phép truy cập không cần xác thực tới Ping / Health Check endpoints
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
                );

        return http.build();
    }
}
