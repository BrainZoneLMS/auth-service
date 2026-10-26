package com.lms.auth.controller;

import org.springframework.amqp.rabbit.connection.Connection;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.sql.DataSource;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Controller kiểm tra kết nối CSDL (PostgreSQL auth_db) và giao tiếp các dịch vụ phụ thuộc (Redis, RabbitMQ).
 * Dùng để chẩn đoán nhanh môi trường (local, docker, staging) và kiểm tra readiness của auth-service.
 */
@RestController
@RequestMapping
public class PingController {

    @Value("${server.port:8081}")
    private String serverPort;

    @Value("${spring.application.name:auth-service}")
    private String appName;

    @Autowired(required = false)
    private DataSource dataSource;

    @Autowired(required = false)
    private StringRedisTemplate redisTemplate;

    @Autowired(required = false)
    private ConnectionFactory rabbitConnectionFactory;

    /**
     * Endpoint kiểm tra tổng thể dịch vụ và toàn bộ kết nối phụ thuộc.
     * Hỗ trợ /api/v1/ping.
     */
    @GetMapping({"/ping", "/api/v1/ping"})
    public ResponseEntity<Map<String, Object>> pingAll() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("service", appName);
        response.put("port", serverPort);
        response.put("timestamp", Instant.now().toString());

        Map<String, Object> dbCheck = checkDatabase();
        Map<String, Object> redisCheck = checkRedis();
        Map<String, Object> rabbitCheck = checkRabbitMQ();

        response.put("database", dbCheck);
        response.put("redis", redisCheck);
        response.put("rabbitmq", rabbitCheck);

        // Đánh giá trạng thái tổng thể:
        // UP: Tất cả kết nối hoạt động bình thường
        // DEGRADED: Database sống nhưng Redis hoặc RabbitMQ tạm thời gián đoạn
        // DOWN: Database không kết nối được
        boolean dbUp = "UP".equals(dbCheck.get("status"));
        boolean redisUp = "UP".equals(redisCheck.get("status"));
        boolean rabbitUp = "UP".equals(rabbitCheck.get("status"));

        String overallStatus;
        if (dbUp && redisUp && rabbitUp) {
            overallStatus = "UP";
        } else if (dbUp) {
            overallStatus = "DEGRADED";
        } else {
            overallStatus = "DOWN";
        }

        response.put("status", overallStatus);

        HttpStatus httpStatus = dbUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
        return ResponseEntity.status(httpStatus).body(response);
    }

    /**
     * Endpoint chỉ kiểm tra kết nối CSDL PostgreSQL (auth_db).
     */
    @GetMapping("/api/v1/ping/db")
    public ResponseEntity<Map<String, Object>> pingDb() {
        Map<String, Object> dbCheck = checkDatabase();
        boolean isUp = "UP".equals(dbCheck.get("status"));
        return ResponseEntity.status(isUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(dbCheck);
    }

    /**
     * Endpoint chỉ kiểm tra kết nối Redis (Distributed Cache & Token Blacklist).
     */
    @GetMapping("/api/v1/ping/redis")
    public ResponseEntity<Map<String, Object>> pingRedis() {
        Map<String, Object> redisCheck = checkRedis();
        boolean isUp = "UP".equals(redisCheck.get("status"));
        return ResponseEntity.status(isUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(redisCheck);
    }

    /**
     * Endpoint chỉ kiểm tra kết nối RabbitMQ (Transactional Outbox Publisher).
     */
    @GetMapping("/api/v1/ping/rabbitmq")
    public ResponseEntity<Map<String, Object>> pingRabbitmq() {
        Map<String, Object> rabbitCheck = checkRabbitMQ();
        boolean isUp = "UP".equals(rabbitCheck.get("status"));
        return ResponseEntity.status(isUp ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE).body(rabbitCheck);
    }

    // ==========================================
    // CÁC HÀM HỖ TRỢ KIỂM TRA TỪNG THÀNH PHẦN
    // ==========================================

    private Map<String, Object> checkDatabase() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (dataSource == null) {
            result.put("status", "UNCONFIGURED");
            result.put("message", "DataSource bean is not available");
            return result;
        }

        long start = System.currentTimeMillis();
        try (java.sql.Connection conn = dataSource.getConnection();
             Statement stmt = conn.createStatement()) {

            DatabaseMetaData metaData = conn.getMetaData();
            result.put("databaseProduct", metaData.getDatabaseProductName());
            result.put("databaseVersion", metaData.getDatabaseProductVersion());
            result.put("url", metaData.getURL());

            // Thực thi truy vấn kiểm tra kết nối và bảng roles đã migrate
            try (ResultSet rs = stmt.executeQuery("SELECT 1 AS ping, count(*) AS role_count FROM roles")) {
                if (rs.next()) {
                    result.put("rolesCount", rs.getLong("role_count"));
                }
            }

            long latency = System.currentTimeMillis() - start;
            result.put("status", "UP");
            result.put("responseTimeMs", latency);
            result.put("message", "PostgreSQL connected successfully");
        } catch (Exception e) {
            result.put("status", "DOWN");
            result.put("responseTimeMs", System.currentTimeMillis() - start);
            result.put("error", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return result;
    }

    private Map<String, Object> checkRedis() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (redisTemplate == null || redisTemplate.getConnectionFactory() == null) {
            result.put("status", "UNCONFIGURED");
            result.put("message", "StringRedisTemplate bean is not available");
            return result;
        }

        long start = System.currentTimeMillis();
        try {
            String pingResponse = redisTemplate.getConnectionFactory().getConnection().ping();
            long latency = System.currentTimeMillis() - start;
            result.put("status", "UP");
            result.put("ping", pingResponse);
            result.put("responseTimeMs", latency);
            result.put("message", "Redis connected successfully");
        } catch (Exception e) {
            result.put("status", "DOWN");
            result.put("responseTimeMs", System.currentTimeMillis() - start);
            result.put("error", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return result;
    }

    private Map<String, Object> checkRabbitMQ() {
        Map<String, Object> result = new LinkedHashMap<>();
        if (rabbitConnectionFactory == null) {
            result.put("status", "UNCONFIGURED");
            result.put("message", "RabbitMQ ConnectionFactory bean is not available");
            return result;
        }

        long start = System.currentTimeMillis();
        try (Connection connection = rabbitConnectionFactory.createConnection()) {
            long latency = System.currentTimeMillis() - start;
            result.put("status", "UP");
            result.put("host", rabbitConnectionFactory.getHost() + ":" + rabbitConnectionFactory.getPort());
            result.put("virtualHost", rabbitConnectionFactory.getVirtualHost());
            result.put("responseTimeMs", latency);
            result.put("message", "RabbitMQ connected successfully");
        } catch (Exception e) {
            result.put("status", "DOWN");
            result.put("responseTimeMs", System.currentTimeMillis() - start);
            result.put("error", e.getClass().getSimpleName() + ": " + e.getMessage());
        }
        return result;
    }
}
