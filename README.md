# LMS Auth & Identity Service (`auth-service`)

[![Java](https://img.shields.io/badge/Java-25%20LTS-orange.svg)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3.4-brightgreen.svg)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-blue.svg)](https://www.postgresql.org/)
[![Redis](https://img.shields.io/badge/Redis-7-red.svg)](https://redis.io/)
[![RabbitMQ](https://img.shields.io/badge/RabbitMQ-3.13-orange.svg)](https://www.rabbitmq.com/)
[![License](https://img.shields.io/badge/license-MIT-green.svg)](LICENSE)

Dịch vụ **Xác thực và Quản lý Danh tính (Auth & Identity Service)** là thành phần cốt lõi trong hệ sinh thái vi dịch vụ LMS (Learning Management System). Dịch vụ vận hành tại cổng nội bộ **`8081`**, chịu trách nhiệm quản lý toàn bộ vòng đời tài khoản, xác thực, phân quyền RBAC, cấp phát/thu hồi token JWT và phát các sự kiện danh tính qua RabbitMQ.

---

## 📌 Mục lục

- [1. Tính năng cốt lõi](#1-tính-năng-cốt-lõi)
- [2. Kiến trúc & Công nghệ](#2-kiến-trúc--công-nghệ)
- [3. Cấu trúc thư mục dự án](#3-cấu-trúc-thư-mục-dự-án)
- [4. Luồng xử lý nghiệp vụ](#4-luồng-xử-lý-nghiệp-vụ)
- [5. Yêu cầu môi trường & Cài đặt](#5-yêu-cầu-môi-trường--cài-đặt)
- [6. Cấu hình biến môi trường](#6-cấu-hình-biến-môi-trường)
- [7. Khởi chạy ứng dụng](#7-khởi-chạy-ứng-dụng)
- [8. Cơ sở dữ liệu & Flyway Migration](#8-cơ-sở-dữ-liệu--flyway-migration)
- [9. Danh mục API Contracts & DTO Mapping](#9-danh-mục-api-contracts--dto-mapping)
- [10. Sự kiện RabbitMQ & Transactional Outbox](#10-sự-kiện-rabbitmq--transactional-outbox)
- [11. Kiểm thử (Testing)](#11-kiểm-thử-testing)
- [12. Tài liệu thiết kế chi tiết](#12-tài-liệu-thiết-kế-chi-tiết)

---

## 1. Tính năng cốt lõi

- **Đăng ký & Kích hoạt:** Đăng ký tài khoản mới (`PENDING_VERIFICATION`), phát sự kiện Outbox để Notification Service gửi email kích hoạt.
- **Xác thực bảo mật:** Đăng nhập qua email/password được mã hóa BCrypt, chống brute-force bằng Redis Rate Limiter.
- **JWT & Quản lý phiên (Session Security):** 
  - Cấp phát cặp Access Token (TTL: 15 phút, ký RS256/HS256) chứa claims tiêu chuẩn (`sub`, `jti`, `roles`).
  - Refresh Token Rotation (RTR) với cơ chế phát hiện tái sử dụng trái phép (**Reuse Detection**) và thu hồi toàn bộ token family khi bị tấn công.
  - Thu hồi phiên tức thì (Token Blacklist) trên Redis (`auth:blacklist:jti:{jti}`).
- **Phân quyền RBAC:** Hỗ trợ 3 role hệ thống cố định: `ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`. Bảo đảm bất biến nghiệp vụ: *Không cho phép hạ quyền tài khoản Admin cuối cùng*.
- **Hồ sơ người dùng & Avatar:** Quản lý thông tin profile (`user_profiles`), tích hợp MinIO S3 cấp Pre-signed URL cho upload/view avatar.
- **Quản trị người dùng & Audit Log:** Khóa/mở khóa tài khoản, phân quyền, ghi nhận nhật ký kiểm toán bất biến append-only (`audit_logs`).
- **Xử lý sự kiện nhất quán:** Triển khai **Transactional Outbox Pattern** với RabbitMQ, đảm bảo tính nguyên tử giữa thao tác ghi dữ liệu nghiệp vụ và xuất bản thông điệp bất đồng bộ.
- **Chuẩn hóa phản hồi:** Phản hồi lỗi chuẩn **RFC 7807 Problem Details** (`application/problem+json`).

---

## 2. Kiến trúc & Công nghệ

### 2.1. Công nghệ sử dụng

| Phân hệ / Thư viện | Phiên bản | Vai trò & Mục đích |
| :--- | :--- | :--- |
| **Java** | `25 LTS` (runtime), `21` (build target) | Nền tảng thực thi với Project Loom Virtual Threads (`spring.threads.virtual.enabled: true`) |
| **Spring Boot** | `3.3.4` | Framework chính (Web, Security, Data JPA, Validation, AMQP, Actuator) |
| **Spring Security & JJWT** | `0.12.6` | Quản lý filter chain, mã hóa/giải mã token JWT (RS256/HS256) |
| **PostgreSQL** | `16` | CSDL quan hệ chính (`auth_db`), kiến trúc Database-per-service |
| **Flyway** | `10.x` | Quản lý phiên bản migration schema CSDL tự động |
| **Redis** | `7-alpine` | Distributed Blacklist, Rate Limiting chống Brute-force |
| **RabbitMQ** | `3.13` | Message Broker trao đổi sự kiện bất đồng bộ qua topic exchange `lms.events` |
| **MinIO** | `8.5.12` | Lưu trữ object storage tương thích Amazon S3 (Avatar) |
| **MapStruct & Lombok** | `1.5.5` / `1.18.38` | Tự động sinh mã DTO Mapper và boilerplate code |
| **Springdoc OpenAPI** | `2.6.0` | Tài liệu hóa RESTful API chuẩn Swagger UI / OpenAPI 3.0 |

### 2.2. Kiến trúc & Nguyên tắc thiết kế

- **Mô hình Spring Boot MVC tinh gọn (Simplicity-First):** Dự án tổ chức theo cấu trúc phẳng và trực quan (`controller`, `service`, `repository`, `entity`, `dto`, `config`, `exception`). Tránh tuyệt đối việc phân tầng quá sâu gây ra hàng loạt package rỗng, interface dùng một lần và các tầng trung gian không cần thiết.
- **Quy chuẩn khóa chính `<tablename_id>`:** Tất cả các bảng và thực thể CSDL đều sử dụng khóa chính tường minh theo tên bảng: `user_id`, `role_id`, `refresh_token_id`, `password_reset_id`, `audit_log_id`, `outbox_event_id`.
- **Phân tách DTO tường minh:** Chia tách rõ ràng giữa `request` (có validation, không nhận ID từ client khi tạo mới) và `response` (chứa `<tablename_id>`, tuyệt đối không để lộ mật khẩu, mã hash bí mật).
- **Tách biệt hạ tầng (`lms-infrastructure`):** Toàn bộ Docker Compose, quản lý container đa dịch vụ (PostgreSQL, Redis, RabbitMQ, MinIO) và cấu hình mạng (`lms-app-net`, `lms-data-net`) được quản lý tập trung ở repo `lms-infrastructure`.
- **Tái sử dụng thư viện chung (`lms-common`):** Kế thừa các chuẩn enum chung, cấu trúc ProblemDetail (RFC 7807) base, chuẩn Event Envelope và context người dùng từ thư viện `com.lms:lms-common`.
- **Database-per-service:** CSDL `auth_db` độc lập, không có Foreign Key vật lý ra ngoài; tham chiếu sang service khác qua `UUID` logic.
- **Fail-Closed Pattern:** Redis lỗi trong thao tác bảo mật nhạy cảm sẽ từ chối truy cập (trả mã `503 DEPENDENCY_UNAVAILABLE`).

---

## 3. Cấu trúc thư mục dự án

```text
auth-service/
├── src/
│   ├── main/
│   │   ├── java/com/lms/auth/
│   │   │   ├── AuthServiceApplication.java         # Main Application Entry Point
│   │   │   │
│   │   │   ├── controller/                         # REST Controllers (/api/v1/** & /internal/**)
│   │   │   │   ├── PingController.java             # Kiểm tra kết nối CSDL, Redis, RabbitMQ (/ping, /api/v1/ping/**)
│   │   │   │   ├── AuthController.java             # Đăng ký, đăng nhập, refresh token, logout, reset pass
│   │   │   │   ├── UserController.java             # Quản lý profile người dùng (/api/v1/users/me/**)
│   │   │   │   ├── AdminController.java            # Quản trị viên (/api/v1/admin/**)
│   │   │   │   └── UserMetricsController.java      # Endpoint nội bộ cho Gateway/BFF (/internal/**)
│   │   │   │
│   │   │   ├── service/                            # Nghiệp vụ & Business Logic
│   │   │   │   ├── AuthService.java                # Xử lý xác thực, cấp token, xoay vòng token (RTR)
│   │   │   │   ├── UserService.java                # Quản lý hồ sơ, đổi mật khẩu, avatar presigned URL
│   │   │   │   ├── AdminService.java               # Khóa/mở tài khoản, phân quyền, kiểm tra last-admin
│   │   │   │   ├── AuditLogService.java            # Ghi và tra cứu audit log
│   │   │   │   └── OutboxEventPublisher.java       # Quét và xuất bản outbox event sang RabbitMQ
│   │   │   │
│   │   │   ├── repository/                         # Spring Data JPA Repositories
│   │   │   │   ├── UserRepository.java
│   │   │   │   ├── RoleRepository.java
│   │   │   │   ├── UserRoleRepository.java
│   │   │   │   ├── UserProfileRepository.java
│   │   │   │   ├── RefreshTokenRepository.java
│   │   │   │   ├── PasswordResetRepository.java
│   │   │   │   ├── AuditLogRepository.java
│   │   │   │   └── OutboxEventRepository.java
│   │   │   │
│   │   │   ├── entity/                             # JPA Entities (Khóa chính <tablename_id>)
│   │   │   │   ├── User.java                       # Bảng users (PK: user_id)
│   │   │   │   ├── Role.java                       # Bảng roles (PK: role_id)
│   │   │   │   ├── UserRole.java                   # Bảng user_roles (PK composite: user_id, role_id)
│   │   │   │   ├── UserProfile.java                # Bảng user_profiles (PK: user_id)
│   │   │   │   ├── RefreshToken.java               # Bảng refresh_tokens (PK: refresh_token_id)
│   │   │   │   ├── PasswordReset.java              # Bảng password_resets (PK: password_reset_id)
│   │   │   │   ├── AuditLog.java                   # Bảng audit_logs (PK: audit_log_id)
│   │   │   │   └── OutboxEvent.java                # Bảng outbox_events (PK: outbox_event_id)
│   │   │   │
│   │   │   ├── dto/                                # Data Transfer Objects & MapStruct Mappers
│   │   │   │   ├── request/                        # Inbound Request DTOs (có Bean Validation)
│   │   │   │   │   ├── RegisterRequest.java        # fullName, email, password, confirmPassword
│   │   │   │   │   ├── LoginRequest.java           # email, password
│   │   │   │   │   ├── RefreshTokenRequest.java    # refreshToken
│   │   │   │   │   ├── LogoutRequest.java          # refreshToken, allSessions
│   │   │   │   │   ├── PasswordResetRequest.java   # email
│   │   │   │   │   ├── PasswordResetConfirmRequest.java # resetToken, newPassword, confirmPassword
│   │   │   │   │   ├── ChangePasswordRequest.java  # currentPassword, newPassword, confirmPassword
│   │   │   │   │   ├── UpdateProfileRequest.java   # fullName, bio, avatarObjectKey
│   │   │   │   │   ├── UpdateUserStatusRequest.java# status, reason
│   │   │   │   │   └── UpdateUserRolesRequest.java # roles (Set<String>)
│   │   │   │   │
│   │   │   │   ├── response/                       # Outbound Response DTOs (có <tablename_id>)
│   │   │   │   │   ├── TokenResponse.java          # accessToken, refreshToken, expiresIn, user
│   │   │   │   │   ├── RegisterResponse.java       # userId, status, message
│   │   │   │   │   ├── UserResponse.java           # userId, email, fullName, bio, avatarUrl, roles...
│   │   │   │   │   ├── AuditLogResponse.java       # auditLogId, actorUserId, action, metadata...
│   │   │   │   │   ├── UserMetricsResponse.java    # total, active, locked, byRole, asOf
│   │   │   │   │   └── MessageResponse.java        # message
│   │   │   │   │
│   │   │   │   └── mapper/                         # MapStruct Mappers
│   │   │   │       └── UserMapper.java             # Map Entity <-> DTO an toàn
│   │   │   │
│   │   │   ├── config/                             # Cấu hình Spring & Hạ tầng
│   │   │   │   ├── SecurityConfig.java             # Spring Security filter chain & CORS
│   │   │   │   ├── JwtTokenProvider.java           # Sinh và giải mã JWT Token (RS256 / HS256)
│   │   │   │   ├── RedisConfig.java                # Cấu hình Redis Blacklist & Rate Limiter
│   │   │   │   ├── RabbitMQConfig.java             # Khai báo Topic Exchange & kết nối AMQP
│   │   │   │   ├── MinioConfig.java                # Cấu hình MinIO Client tạo pre-signed URL
│   │   │   │   └── OpenApiConfig.java              # Cấu hình Swagger / OpenAPI documentation
│   │   │   │
│   │   │   └── exception/                          # Xử lý ngoại lệ & chuẩn RFC 7807
│   │   │       ├── GlobalExceptionHandler.java     # @RestControllerAdvice chuẩn Problem Details
│   │   │       ├── AuthException.java
│   │   │       └── ErrorCode.java
│   │   │
│   │   └── resources/
│   │       ├── db/migration/                       # Flyway SQL Scripts (V1, V2, V3)
│   │       ├── application.yml                     # Cấu hình ứng dụng chính
│   │       ├── application-local.yml               # Cấu hình môi trường Local
│   │       ├── application-docker.yml              # Cấu hình chạy container Docker
│   │       └── logback-spring.xml                  # Cấu hình Logging có cấu trúc JSON
│   │
│   └── test/                                       # Unit tests & Integration tests
│       └── java/com/lms/auth/
│           ├── unit/                               # JUnit 5, Mockito & DTO tests
│           │   ├── AuthServiceSanityTest.java
│           │   └── UserDtoAndMapperTest.java
│           └── integration/                        # Testcontainers
│
├── document/                                       # Tài liệu đặc tả kỹ thuật chi tiết
│   ├── CB-01_Auth_Service.md                       # Kiến trúc mã nguồn chi tiết
│   ├── DES-SRV-01_Auth_Service.md                  # Đặc tả thiết kế dịch vụ
│   ├── DES-SRV-01_Auth_ERD.dbml                    # Sơ đồ CSDL DBML (khóa chính <tablename_id>)
│   └── DES-SRV-01_Auth_ERD.dbdiagram               # Sơ đồ ERD Dbdiagram
│
├── .env.example                                    # Mẫu biến môi trường
├── Dockerfile                                      # Multi-stage Docker Build
├── pom.xml                                         # Maven dependencies & build plugins
└── README.md                                       # Tài liệu tổng quan dự án
```

---

## 4. Luồng xử lý nghiệp vụ

```mermaid
flowchart TD
  Client["Web / Mobile App"] -->|HTTPS /api/v1/**| GW["API Gateway (:8080)"]
  OtherSvc["BFF / Microservices khác"] -->|OpenFeign /internal/**| InternalCtrl["Internal Controller\n(UserMetricsController)"]

  GW -->|Forward: X-User-Id, X-User-Roles, X-Correlation-Id| PublicCtrl["Public Controllers\n(AuthController, UserController, AdminController)"]

  PublicCtrl --> CoreSvc["Auth Core Services\n(AuthService, UserService, AdminService)"]
  InternalCtrl --> MetricSvc["User Metrics Service"]

  CoreSvc --> Domain["Domain Invariants\n(User, Role, RefreshToken, BR-AUTH-xx)"]
  MetricSvc --> Domain

  Domain --> Repos["Spring Data JPA Repositories"]
  Repos --> Postgres[("PostgreSQL: auth_db\n(PK: <tablename_id>)")]

  CoreSvc --> Redis[("Redis 7: Token Blacklist & Rate Limit")]
  CoreSvc --> Outbox[("Transactional Outbox: outbox_events")]
  Outbox --> Scheduler["Outbox Publisher Scheduler"]
  Scheduler --> RabbitMQ[("RabbitMQ Exchange: lms.events")]
  RabbitMQ --> NotifSvc["Notification Service (:8086)"]
```

---

## 5. Yêu cầu môi trường & Cài đặt

### Yêu cầu tiên quyết:
- **Java Development Kit (JDK):** Phiên bản **21** để build (ví dụ Eclipse Temurin, Amazon Corretto, hoặc Oracle OpenJDK); container chạy ứng dụng trên **Java 25 LTS**.
- **Apache Maven:** Phiên bản **3.9+**.
- **Docker & Docker Compose:** Để khởi chạy các dịch vụ phụ thuộc (PostgreSQL, Redis, RabbitMQ, MinIO).

---

## 6. Cấu hình biến môi trường

Sao chép file `.env.example` thành file `.env` và tùy chỉnh các thông số kết nối:

```bash
cp .env.example .env
```

### Chi tiết các biến môi trường chính:

| Biến môi trường | Giá trị mặc định | Giải thích |
| :--- | :--- | :--- |
| `SERVER_PORT` | `8081` | Port HTTP của Auth Service |
| `SPRING_PROFILES_ACTIVE` | `local` | Profile Spring kích hoạt (`local`, `docker`, `prod`) |
| `AUTH_DB_HOST` | `localhost` | Địa chỉ máy chủ PostgreSQL |
| `AUTH_DB_PORT` | `5432` | Cổng PostgreSQL |
| `AUTH_DB_NAME` | `auth_db` | Tên cơ sở dữ liệu xác thực |
| `AUTH_DB_USERNAME` | `postgres` | Tài khoản đăng nhập DB |
| `AUTH_DB_PASSWORD` | `postgres` | Mật khẩu đăng nhập DB |
| `REDIS_HOST` | `localhost` | Địa chỉ Redis Server |
| `REDIS_PORT` | `6379` | Cổng Redis |
| `REDIS_PASSWORD` | *(trống)* | Mật khẩu Redis |
| `RABBITMQ_HOST` | `localhost` | Địa chỉ máy chủ RabbitMQ |
| `RABBITMQ_PORT` | `5672` | Cổng kết nối AMQP RabbitMQ |
| `RABBITMQ_VHOST` | `/lms` | Virtual host RabbitMQ |
| `RABBITMQ_USERNAME` | `lms` | Tài khoản RabbitMQ |
| `RABBITMQ_PASSWORD` | `changeme` | Mật khẩu RabbitMQ |
| `RABBITMQ_EXCHANGE` | `lms.events` | Topic exchange trao đổi sự kiện LMS |
| `JWT_SECRET_KEY` | *(chuỗi 256-bit)* | Khóa bí mật HMAC đối xứng (môi trường dev/test) |
| `JWT_PRIVATE_KEY_PATH` | *(trống)* | Đường dẫn file Private Key PEM (mã hóa RS256 prod) |
| `JWT_PUBLIC_KEY_PATH` | *(trống)* | Đường dẫn file Public Key PEM (xác thực RS256) |
| `JWT_KEY_ID` | `auth-key-2026-09` | ID định danh cặp khóa ký JWT (`kid`) |
| `JWT_ACCESS_TOKEN_EXPIRY_SECONDS` | `900` | Thời gian sống Access Token (15 phút) |
| `JWT_REFRESH_TOKEN_EXPIRY_SECONDS` | `604800` | Thời gian sống Refresh Token (7 ngày) |
| `MINIO_ENDPOINT` | `http://localhost:9000` | Địa chỉ endpoint dịch vụ MinIO S3 |
| `MINIO_ACCESS_KEY` | `changeme` | Access Key của MinIO |
| `MINIO_SECRET_KEY` | `changeme` | Secret Key của MinIO |
| `MINIO_BUCKET_PUBLIC_ASSETS`| `lms-public-assets` | Tên bucket chứa avatar và tài nguyên công khai |

---

## 7. Khởi chạy ứng dụng

### 7.1. Chạy dịch vụ hạ tầng phụ thuộc với Docker

Nếu bạn muốn chạy `auth-service` trực tiếp bằng IDE/Maven ở local, hãy khởi động các dịch vụ phụ thuộc:

```bash
# Khởi động PostgreSQL, Redis, RabbitMQ
docker run -d --name postgres_auth -p 5432:5432 -e POSTGRES_DB=auth_db -e POSTGRES_USER=postgres -e POSTGRES_PASSWORD=postgres postgres:16-alpine
docker run -d --name redis_auth -p 6379:6379 redis:7-alpine
docker run -d --name rabbitmq_auth -p 5672:5672 -p 15672:15672 -e RABBITMQ_DEFAULT_USER=lms -e RABBITMQ_DEFAULT_PASS=changeme rabbitmq:3.13-management-alpine
```

### 7.2. Chạy ứng dụng bằng Maven

```bash
# 1. Cài đặt các gói phụ thuộc và biên dịch
mvn clean compile

# 2. Chạy ứng dụng với Spring Boot Plugin
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

### 7.3. Đóng gói và chạy bằng Dockerfile

Dự án cung cấp `Dockerfile` chuẩn multi-stage build tối ưu kích thước image:

```bash
# Đóng gói Docker Image
docker build -t lms/auth-service:1.0.0 .

# Khởi chạy container
docker run -d \
  --name auth-service \
  -p 8081:8081 \
  --env-file .env \
  lms/auth-service:1.0.0
```

### 7.4. Kiểm tra sức khỏe dịch vụ (Health Check), Ping & Swagger UI

- **Ping & Dependencies Check (Tổng thể):** [http://localhost:8081/ping](http://localhost:8081/ping) hoặc [http://localhost:8081/api/v1/ping](http://localhost:8081/api/v1/ping)
- **Ping Database (Chỉ CSDL PostgreSQL):** [http://localhost:8081/api/v1/ping/db](http://localhost:8081/api/v1/ping/db)
- **Ping Redis (Chỉ Redis Cache & Blacklist):** [http://localhost:8081/api/v1/ping/redis](http://localhost:8081/api/v1/ping/redis)
- **Ping RabbitMQ (Chỉ RabbitMQ Broker):** [http://localhost:8081/api/v1/ping/rabbitmq](http://localhost:8081/api/v1/ping/rabbitmq)
- **Spring Actuator Health Endpoint:** [http://localhost:8081/actuator/health](http://localhost:8081/actuator/health)
- **Prometheus Metrics:** [http://localhost:8081/actuator/prometheus](http://localhost:8081/actuator/prometheus)
- **Swagger UI Interactive Documentation:** [http://localhost:8081/swagger-ui.html](http://localhost:8081/swagger-ui.html)
- **OpenAPI JSON Spec:** [http://localhost:8081/v3/api-docs](http://localhost:8081/v3/api-docs)

---

## 8. Cơ sở dữ liệu & Flyway Migration

Dịch vụ áp dụng cơ chế tự động migration qua **Flyway** khi khởi động (`spring.flyway.enabled=true`). Tất cả các bảng đều tuân thủ nguyên tắc định danh khóa chính tường minh theo cú pháp `<tablename_id>`.

Thư mục script: `src/main/resources/db/migration/`:
- **`V1__init_schema.sql`:** Khởi tạo extensions `pgcrypto`, `citext` và 8 bảng cơ sở:
  - `users`: Tài khoản, mật khẩu băm, trạng thái (`user_id`, `email`, `password_hash`, `status`).
  - `roles`: Danh mục vai trò RBAC (`role_id`, `code`, `name`).
  - `user_roles`: Bảng quan hệ nhiều-nhiều (`user_id`, `role_id`, `granted_by`, `granted_at`).
  - `user_profiles`: Thông tin hồ sơ hiển thị (`user_id`, `full_name`, `avatar_object_key`, `bio`).
  - `refresh_tokens`: Quản lý phiên token (`refresh_token_id`, `user_id`, `family_id`, `token_hash`, `status`).
  - `password_resets`: Yêu cầu đặt lại mật khẩu với token một lần (`password_reset_id`, `user_id`, `token_hash`, `status`).
  - `audit_logs`: Bảng nhật ký kiểm toán bất biến append-only (`audit_log_id`, `actor_user_id`, `target_user_id`, `action`).
  - `outbox_events`: Hàng đợi Transactional Outbox gửi thông điệp bất đồng bộ (`outbox_event_id`, `event_type`, `payload`).
- **`V2__seed_roles.sql`:** Khởi tạo sẵn 3 vai trò cố định (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`).
- **`V3__indexes.sql`:** Tối ưu hóa chỉ mục tìm kiếm và Partial Index cho bảng Outbox (`idx_outbox_pending`).

> ⚠️ **Lưu ý:** Không chỉnh sửa các file migration đã được thực thi. Mọi thay đổi schema phải được bổ sung qua file phiên bản mới tiếp theo (`V4__*.sql`).

---

## 9. Danh mục API Contracts & DTO Mapping

### 9.1. Public REST APIs (`/api/v1/**`)

| Phương thức | Đường dẫn Endpoint | Request DTO | Response DTO (2xx) | Quyền truy cập |
| :---: | :--- | :--- | :--- | :--- |
| `GET` | `/ping`, `/api/v1/ping` | — | `Map<String, Object>` (200/503) | Public |
| `GET` | `/api/v1/ping/db` | — | `Map<String, Object>` (200/503) | Public |
| `GET` | `/api/v1/ping/redis` | — | `Map<String, Object>` (200/503) | Public |
| `GET` | `/api/v1/ping/rabbitmq` | — | `Map<String, Object>` (200/503) | Public |
| `POST` | `/api/v1/auth/register` | `RegisterRequest` | `RegisterResponse` (201) | Public |
| `POST` | `/api/v1/auth/login` | `LoginRequest` | `TokenResponse` (200) | Public |
| `POST` | `/api/v1/auth/refresh-token` | `RefreshTokenRequest` | `TokenResponse` (200) | Public |
| `POST` | `/api/v1/auth/logout` | `LogoutRequest` | — (204) | Bearer Token |
| `POST` | `/api/v1/auth/password-reset/request` | `PasswordResetRequest` | `MessageResponse` (202) | Public |
| `POST` | `/api/v1/auth/password-reset/confirm` | `PasswordResetConfirmRequest` | — (204) | Public |
| `GET` | `/api/v1/users/me` | — | `UserResponse` (200) | Authenticated |
| `PATCH`| `/api/v1/users/me` | `UpdateProfileRequest` | `UserResponse` (200) | Authenticated |
| `POST` | `/api/v1/users/me/change-password` | `ChangePasswordRequest` | — (204) | Authenticated |
| `GET` | `/api/v1/admin/users` | Query: `page, size, q, status, role` | `PageResponse<UserResponse>` | `ROLE_ADMIN` |
| `GET` | `/api/v1/admin/users/{userId}` | Path: `userId` | `UserResponse` (200) | `ROLE_ADMIN` |
| `PATCH`| `/api/v1/admin/users/{userId}/status` | `UpdateUserStatusRequest` | `UserResponse` (200) | `ROLE_ADMIN` |
| `PUT` | `/api/v1/admin/users/{userId}/roles` | `UpdateUserRolesRequest` | `UserResponse` (200) | `ROLE_ADMIN` |
| `GET` | `/api/v1/admin/audit-logs` | Query: `actorUserId, action, from, to` | `PageResponse<AuditLogResponse>` | `ROLE_ADMIN` |

### 9.2. Internal REST APIs (`/internal/**`)

Dành riêng cho giao tiếp nội bộ giữa các microservices qua OpenFeign hoặc BFF Admin Dashboard:

| Phương thức | Đường dẫn Endpoint | Response DTO | Mô tả |
| :---: | :--- | :--- | :--- |
| `GET` | `/internal/users/metrics` | `UserMetricsResponse` | Tổng hợp số liệu: `total`, `active`, `pendingVerification`, `locked`, `byRole`, `asOf` |

### 9.3. Chuẩn phản hồi lỗi (RFC 7807 Problem Details)

Khi phát sinh lỗi xác thực hoặc vi phạm quy tắc nghiệp vụ, API trả về cấu trúc lỗi tiêu chuẩn với Content-Type `application/problem+json`:

```json
{
  "type": "https://api.lms.com/errors/invalid-credentials",
  "title": "Authentication failed",
  "status": 401,
  "detail": "Thông tin xác thực không hợp lệ.",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS",
  "timestamp": "2026-09-30T10:00:00Z",
  "correlationId": "8f7e6d5c-4b3a-2109-8765-43210fedcba9",
  "invalidParams": []
}
```

---

## 10. Sự kiện RabbitMQ & Transactional Outbox

Dịch vụ phát hành các sự kiện định danh qua Exchange **`lms.events`** (Topic Exchange) bằng chuẩn phong bì sự kiện (Event Envelope) 7 trường:

```json
{
  "eventId": "b3e0c034-7fa2-4789-9a25-e51f2fcaee11",
  "eventType": "lms.auth.user.registered",
  "timestamp": "2026-09-30T10:00:00Z",
  "producer": "auth-service",
  "correlationId": "8f7e6d5c-4b3a-2109-8765-43210fedcba9",
  "aggregateId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
  "payload": {
    "userId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
    "email": "student@example.com",
    "fullName": "Nguyen Van A",
    "status": "PENDING_VERIFICATION"
  }
}
```

### Danh sách Routing Keys:

- `lms.auth.user.registered`: Khi người dùng đăng ký thành công (Notification Service tiếp nhận gửi email kích hoạt).
- `lms.auth.password.reset_requested`: Khi phát sinh yêu cầu quên mật khẩu.
- `lms.auth.user.locked`: Khi tài khoản bị Admin khóa do vi phạm hoặc bất thường.
- `lms.auth.user.unlocked`: Khi tài khoản được mở khóa.
- `lms.auth.role.updated`: Khi danh sách vai trò người dùng được cập nhật.

---

## 11. Kiểm thử (Testing)

Dự án áp dụng mô hình kiểm thử tự động nhiều tầng:

```bash
# 1. Chạy toàn bộ Unit Tests (Entities, DTO validations, MapStruct Mappers)
mvn test

# 2. Chạy Integration Tests (yêu cầu Docker daemon chạy cho Testcontainers)
mvn verify -Pintegration-test
```

- **Unit Testing:** Kiểm thử độc lập các Entity, Bean Validation trên Request DTO và logic chuyển đổi dữ liệu của `UserMapper`.
- **Integration Testing:** Sử dụng `@SpringBootTest` kết hợp **Testcontainers** khởi tạo container PostgreSQL, Redis và RabbitMQ thực tế.
- **Contract & Security Testing:** Đảm bảo tính toán toàn vẹn của Token Rotation, Reuse Detection và bảo vệ phân quyền Admin.

---

## 12. Tài liệu thiết kế chi tiết

Để tìm hiểu sâu hơn về kiến trúc và thiết kế nghiệp vụ của Auth Service, vui lòng tham khảo các tài liệu trong thư mục `document/`:

- [CB-01 — Codebase Architecture: Auth & Identity Service](document/CB-01_Auth_Service.md): Chi tiết kiến trúc triển khai mã nguồn, cấu trúc các tầng và luồng tương tác.
- [DES-SRV-01 — Service Design Specification](document/DES-SRV-01_Auth_Service.md): Đặc tả thiết kế chi tiết, business invariants (`BR-AUTH-xx`), ERD và từ điển mã lỗi.
- [Sơ đồ ERD dạng DBML](document/DES-SRV-01_Auth_ERD.dbml) & [dbdiagram](document/DES-SRV-01_Auth_ERD.dbdiagram): Mô hình dữ liệu quan hệ chi tiết của `auth_db` với khóa chính `<tablename_id>`.

---

© 2026 LMS Microservices Platform. All rights reserved.
