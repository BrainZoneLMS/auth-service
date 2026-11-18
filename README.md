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
│   │   │   │   ├── AuthController.java             # Đăng ký, đăng nhập, refresh token, logout, reset pass, verify OTP
│   │   │   │   ├── UserController.java             # Quản lý profile người dùng (/api/v1/users/**)
│   │   │   │   ├── AdminController.java            # Quản trị viên (/api/v1/admin/**)
│   │   │   │   ├── AuditLogController.java         # Tra cứu nhật ký kiểm toán (/api/v1/admin/audit-logs)
│   │   │   │   └── UserMetricsController.java      # Endpoint nội bộ cho Gateway/BFF (/internal/users/**)
│   │   │   │
│   │   │   ├── service/                            # Nghiệp vụ & Business Logic
│   │   │   │   ├── AuthService.java                # Xử lý xác thực, cấp token, xoay vòng token (RTR), OTP
│   │   │   │   ├── UserService.java                # Quản lý hồ sơ, đổi mật khẩu, phân trang, metrics người dùng
│   │   │   │   ├── AdminService.java               # Khóa/mở tài khoản, phân quyền, kiểm tra last-admin, xóa user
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
│   │   │   ├── dto/                                # Data Transfer Objects & Mappers
│   │   │   │   ├── request/                        # Inbound Request DTOs (có Bean Validation)
│   │   │   │   │   ├── RegisterRequest.java        # fullName, email, password, confirmPassword
│   │   │   │   │   ├── LoginRequest.java           # email, password
│   │   │   │   │   ├── RefreshTokenRequest.java    # refreshToken
│   │   │   │   │   ├── LogoutRequest.java          # refreshToken, allSessions, token
│   │   │   │   │   ├── PasswordResetRequest.java   # email
│   │   │   │   │   ├── OtpConfirmRequest.java      # email, otp
│   │   │   │   │   ├── PasswordResetConfirmRequest.java # resetToken, newPassword, confirmPassword
│   │   │   │   │   ├── ChangePasswordRequest.java  # currentPassword, newPassword, confirmPassword
│   │   │   │   │   ├── UpdateProfileRequest.java   # fullName, bio, avatarObjectKey
│   │   │   │   │   ├── UpdateUserStatusRequest.java# status, reason
│   │   │   │   │   └── UpdateUserRolesRequest.java # roles (Set<String>)
│   │   │   │   │
│   │   │   │   ├── response/                       # Outbound Response DTOs
│   │   │   │   │   ├── TokenResponse.java          # accessToken, refreshToken, expiresIn, user
│   │   │   │   │   ├── LoginResponse.java          # accessToken, refreshToken, expiresIn, user, status
│   │   │   │   │   ├── RegisterResponse.java       # userId, status, message
│   │   │   │   │   ├── ResetTokenResponse.java     # resetToken
│   │   │   │   │   ├── UserResponse.java           # userId, email, fullName, bio, avatarUrl, roles...
│   │   │   │   │   ├── AuditLogResponse.java       # auditLogId, actorUserId, action, metadata...
│   │   │   │   │   ├── UserMetricsResponse.java    # total, active, locked, byRole, asOf
│   │   │   │   │   └── MessageResponse.java        # message
│   │   │   │   │
│   │   │   │   └── mapper/                         # MapStruct & Explicit Mappers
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
│   │   │       ├── AuthExceptionHandler.java       # @RestControllerAdvice bổ sung RFC 7807
│   │   │       ├── AccountLockedException.java
│   │   │       ├── EmailAlreadyExistsException.java
│   │   │       ├── InvalidCredentialsException.java
│   │   │       └── PasswordMismatchException.java
│   │   │
│   │   └── resources/
│   │       ├── db/migration/                       # Flyway SQL Scripts (V1, V2, V3)
│   │       ├── application.yml                     # Cấu hình ứng dụng chính
│   │       ├── application-local.yml               # Cấu hình môi trường Local
│   │       ├── application-docker.yml              # Cấu hình chạy container Docker
│   │       └── logback-spring.xml                  # Cấu hình Logging có cấu trúc JSON
│   │
│   └── test/                                       # Unit tests & Contract tests
│       └── java/com/lms/auth/
│           ├── unit/                               # JUnit 5, Mockito & Controller/Service tests
│           │   ├── AuthControllerTest.java         # Test API contract cho AuthController
│           │   ├── AdminControllerTest.java        # Test API contract cho AdminController
│           │   ├── UserControllerTest.java         # Test API contract cho UserController
│           │   ├── UserMetricsControllerTest.java  # Test API contract cho UserMetricsController
│           │   ├── AuthServiceTest.java            # Test nghiệp vụ AuthService
│           │   ├── AdminServiceTest.java           # Test nghiệp vụ AdminService
│           │   ├── AuditLogServiceTest.java        # Test nghiệp vụ AuditLogService
│           │   ├── UserServiceTest.java            # Test nghiệp vụ UserService
│           │   ├── JwtTokenProviderTest.java       # Test ký và giải mã JWT
│           │   ├── OutboxEventPublisherTest.java   # Test xuất bản sự kiện Transactional Outbox
│           │   ├── PingControllerTest.java         # Test chẩn đoán kết nối hạ tầng
│           │   ├── UserDtoAndMapperTest.java       # Test validation DTO và UserMapper
│           │   └── AuthServiceSanityTest.java
│           └── config/
│               └── SecurityConfigTest.java         # Test JwtDecoder & Blacklist filter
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

## 9. Danh mục API Contracts & Chi tiết Nghiệp vụ

Toàn bộ các phản hồi HTTP thành công (2xx) của `auth-service` đều tuân thủ nghiêm ngặt chuẩn vỏ bọc **`ApiResponse<T>`** hoặc **`PageResponse<T>`** của hệ thống LMS. Các trường hợp lỗi 4xx/5xx được chuẩn hóa theo định dạng **RFC 7807 Problem Details** (`application/problem+json`).

Danh mục API của dịch vụ được phân tách rõ ràng thành 2 phân hệ độc lập:
1. **Public REST APIs (`/api/v1/**` và `/ping`):** Cung cấp các giao diện xác thực, quản lý profile cá nhân và quản trị hệ thống cho Web/Mobile Client (đi qua API Gateway).
2. **Internal REST APIs (`/internal/**` và `/actuator/**`):** Cung cấp giao diện trao đổi dữ liệu nội bộ giữa các microservices và phục vụ Gateway/Admin BFF Dashboard (bị chặn truy cập trực tiếp từ Internet).

---

### 9.1. Phần 1: Danh mục Public REST APIs (`/api/v1/**` và `/ping`)

#### Bảng tổng hợp Public APIs:

| Phương thức | Đường dẫn Endpoint | Request DTO | Response Envelope (2xx) | Mã HTTP | Quyền truy cập |
| :---: | :--- | :--- | :--- | :---: | :--- |
| `POST` | `/api/v1/auth/register` | `RegisterRequest` | `ApiResponse<RegisterResponse>` | `201 Created` | Public |
| `POST` | `/api/v1/auth/login` | `LoginRequest` | `ApiResponse<LoginResponse>` | `200 OK` | Public |
| `POST` | `/api/v1/auth/refresh-token` | `RefreshTokenRequest` | `ApiResponse<TokenResponse>` | `200 OK` | Public (Refresh Token) |
| `POST` | `/api/v1/auth/logout` | `LogoutRequest` *(tùy chọn)* | `Void` (Không body) | `204 No Content` | Bearer Token |
| `POST` | `/api/v1/auth/password-reset/request` | `PasswordResetRequest` | `ApiResponse<MessageResponse>` | `202 Accepted` | Public |
| `POST` | `/api/v1/auth/verify-otp` | `OtpConfirmRequest` | `ApiResponse<MessageResponse>` | `200 OK` | Public |
| `POST` | `/api/v1/auth/password-reset/confirm` | `PasswordResetConfirmRequest` | `Void` (Không body) | `204 No Content` | Public (Reset Token) |
| `GET` | `/api/v1/users/me` | — | `ApiResponse<UserResponse>` | `200 OK` | Authenticated |
| `PATCH`| `/api/v1/users/me` | `UpdateProfileRequest` | `ApiResponse<UserResponse>` | `200 OK` | Authenticated |
| `POST` | `/api/v1/users/me/change-password` | `ChangePasswordRequest` | `Void` (Không body) | `204 No Content` | Authenticated |
| `GET` | `/api/v1/admin/users` | Query: `page, size, sort` | `ApiResponse<PageResponse<UserResponse>>` | `200 OK` | `ROLE_ADMIN` |
| `GET` | `/api/v1/admin/users/{userId}` | Path: `userId` (UUID) | `ApiResponse<UserResponse>` | `200 OK` | `ROLE_ADMIN` |
| `PUT` | `/api/v1/admin/users/{userId}/roles` | `UpdateUserRolesRequest` | `ApiResponse<UserResponse>` | `200 OK` | `ROLE_ADMIN` |
| `PATCH`| `/api/v1/admin/users/{userId}/status` | `UpdateUserStatusRequest` | `ApiResponse<UserResponse>` | `200 OK` | `ROLE_ADMIN` |
| `DELETE`| `/api/v1/admin/users/{userId}` | Path: `userId` (UUID) | `ApiResponse<Void>` | `200 OK` | `ROLE_ADMIN` |
| `GET` | `/api/v1/admin/audit-logs` | Query: `actor, action, from, to` | `ApiResponse<PageResponse<AuditLogResponse>>` | `200 OK` | `ROLE_ADMIN` |
| `GET` | `/ping`, `/api/v1/ping` | — | `Map<String, Object>` | `200` / `503` | Public |
| `GET` | `/api/v1/ping/db`, `/redis`, `/rabbitmq` | — | `Map<String, Object>` | `200` / `503` | Public |

#### Chi tiết tác dụng & nghiệp vụ của từng Public API:

##### 9.1.1. Phân hệ Xác thực & Quản lý Phiên (`/api/v1/auth/**`)

1. **`POST /api/v1/auth/register` (Đăng ký tài khoản):**
   * **Tác dụng:** Tiếp nhận thông tin đăng ký tài khoản của người học (`ROLE_STUDENT`). Hệ thống thực hiện kiểm tra định dạng email, tính hợp lệ và sự trùng khớp của mật khẩu, sau đó băm mật khẩu bằng BCrypt (`BR-AUTH-03`). Tài khoản được tạo với trạng thái ban đầu là `PENDING_VERIFICATION`. Đồng thời, một sự kiện Outbox `USER_REGISTERED` được ghi nguyên tử vào bảng `outbox_events` để Notification Service gửi email kích hoạt tài khoản.
   * **Phản hồi:** Trả về HTTP `201 Created` bao bọc trong `ApiResponse<RegisterResponse>` chứa `userId`, `status` và `message: "REGISTRATION_ACCEPTED"`.

2. **`POST /api/v1/auth/login` (Đăng nhập):**
   * **Tác dụng:** Xác thực người dùng bằng Email và Mật khẩu. Kiểm tra trạng thái tài khoản (chặn đăng nhập nếu `LOCKED` với mã lỗi `ACCOUNT_LOCKED`). Khi xác thực thành công, hệ thống cấp phát cặp Access Token (TTL: 15 phút, chứa claims `sub`, `roles`, `jti`) và Refresh Token ngẫu nhiên (TTL: 7 ngày), lưu chuỗi hash của Refresh Token vào PostgreSQL và ghi nhận thời gian `lastLoginAt`. Tự động ghi nhật ký kiểm toán `LOGIN_SUCCEEDED` hoặc `LOGIN_FAILED`.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<LoginResponse>` chứa đầy đủ shape token: `accessToken`, `tokenType: "Bearer"`, `expiresIn: 900`, `refreshToken`, `refreshExpiresIn: 604800`, cùng thông tin tóm tắt `user: { id, userId, fullName, roles }`.

3. **`POST /api/v1/auth/refresh-token` (Xoay vòng Token - RTR):**
   * **Tác dụng:** Cấp phát cặp Access Token và Refresh Token mới khi Access Token cũ hết hạn mà không bắt người dùng đăng nhập lại. Triển khai cơ chế **Refresh Token Rotation (RTR)**: mỗi Refresh Token chỉ được dùng đúng 1 lần. Nếu phát hiện một token đã bị xoay vòng (`ROTATED`) được gửi lại, hệ thống kích hoạt cơ chế **Reuse Detection** lập tức thu hồi toàn bộ phiên trong cùng `family_id` vì lý do nghi ngờ bị đánh cắp token.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<TokenResponse>`.

4. **`POST /api/v1/auth/logout` (Đăng xuất & Vô hiệu hóa phiên):**
   * **Tác dụng:** Đăng xuất tài khoản an toàn. Trích xuất mã định danh JTI từ Access Token (qua header `Authorization: Bearer <token>` hoặc body `LogoutRequest`) và lưu vào **Redis Token Blacklist** (`auth:blacklist:jti:{jti}`) với thời gian sống (TTL) bằng chính thời gian còn lại của token; đồng thời đánh dấu thu hồi Refresh Token tương ứng trong PostgreSQL. Nếu chọn `allSessions=true`, toàn bộ Refresh Token của người dùng sẽ bị thu hồi và xóa sạch trên Redis.
   * **Phản hồi:** Trả về HTTP `204 No Content` không chứa response body.

5. **`POST /api/v1/auth/password-reset/request` (Yêu cầu khôi phục mật khẩu - alias: `/forgot-password`):**
   * **Tác dụng:** Tiếp nhận yêu cầu đặt lại mật khẩu khi người dùng quên mật khẩu. Nếu email tồn tại trong hệ thống, sinh mã token đặt lại mật khẩu ngẫu nhiên sử dụng 1 lần (TTL: 15 phút), lưu mã hash vào bảng `password_resets` và phát sự kiện Outbox `PASSWORD_RESET_REQUESTED` sang RabbitMQ để Notification Service gửi email chứa đường link xác thực. Bảo đảm nguyên tắc an ninh `BR-AUTH-03`: Tuyệt đối không làm lộ token rõ trong response HTTP để ngăn chặn tấn công đánh cắp phiên.
   * **Phản hồi:** Trả về HTTP `202 Accepted` với `ApiResponse<MessageResponse>` (`message: "RESET_REQUEST_ACCEPTED"`).

6. **`POST /api/v1/auth/verify-otp` (Xác thực mã OTP):**
   * **Tác dụng:** Kiểm tra và xác nhận tính hợp lệ của mã số OTP 6 chữ số được lưu phân tán trong Redis đối với luồng đặt lại mật khẩu hai bước hoặc bảo vệ thao tác quan trọng. Áp dụng khóa bi quan `PESSIMISTIC_WRITE` chống tấn công race-condition.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<MessageResponse>` (`message: "OTP hợp lệ."`).

7. **`POST /api/v1/auth/password-reset/confirm` (Hoàn tất đặt lại mật khẩu - alias: `/reset-password`):**
   * **Tác dụng:** Tiếp nhận token đặt lại mật khẩu và mật khẩu mới từ người dùng. Kiểm tra tính hợp lệ và thời hạn của token. Khi hợp lệ, mã hóa mật khẩu mới bằng BCrypt, cập nhật vào bảng `users`, đánh dấu token đã sử dụng (`USED`) và thu hồi mọi phiên đăng nhập cũ nhằm bảo vệ tài khoản.
   * **Phản hồi:** Trả về HTTP `204 No Content`.

##### 9.1.2. Phân hệ Hồ sơ Người dùng (`/api/v1/users/**`)

1. **`GET /api/v1/users/me` (Xem hồ sơ cá nhân):**
   * **Tác dụng:** Lấy thông tin hồ sơ chi tiết và danh sách quyền hạn hiện tại của chính người dùng đang đăng nhập. Thông tin định danh được trích xuất an toàn từ JWT Claims (`sub`).
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<UserResponse>` chứa `id`, `userId`, `email`, `status`, `fullName`, `bio`, `avatarUrl`, `roles`, `createdAt`, `updatedAt`, `lastLoginAt`.

2. **`PATCH /api/v1/users/me` (Cập nhật hồ sơ cá nhân):**
   * **Tác dụng:** Cho phép người dùng cập nhật các thông tin hiển thị công khai: Họ và tên (`fullName`), tiểu sử (`bio`), và mã khóa đối tượng ảnh đại diện (`avatarObjectKey` trỏ tới MinIO S3). Không cho phép thay đổi email, mật khẩu hay vai trò tại endpoint này. Tự động ghi nhận audit log `PROFILE_UPDATED`.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<UserResponse>` chứa thông tin hồ sơ đã cập nhật.

3. **`POST /api/v1/users/me/change-password` (Đổi mật khẩu):**
   * **Tác dụng:** Cho phép người dùng tự thay đổi mật khẩu khi đang đăng nhập. Yêu cầu nhập mật khẩu hiện tại và mật khẩu mới kèm xác nhận. Hệ thống kiểm tra mật khẩu cũ khớp với BCrypt hash trong CSDL, mã hóa mật khẩu mới, cập nhật CSDL và thu hồi mọi phiên làm việc khác của tài khoản theo chính sách bảo mật `BR-AUTH-01`.
   * **Phản hồi:** Trả về HTTP `204 No Content`.

##### 9.1.3. Phân hệ Quản trị Viên (`/api/v1/admin/**` - Yêu cầu `ROLE_ADMIN`)

1. **`GET /api/v1/admin/users` (Danh sách người dùng phân trang & Bộ lọc động):**
   * **Tác dụng:** Cho phép quản trị viên tra cứu danh bạ người dùng toàn hệ thống có hỗ trợ phân trang (`page`, `size` tối đa 100), sắp xếp (`sort`) và **bộ lọc động đa tiêu chí** gồm:
     * `q` (String): Tìm kiếm từ khóa theo địa chỉ email hoặc họ tên (`fullName` trong hồ sơ).
     * `status` (Enum): Lọc theo trạng thái tài khoản (`PENDING_VERIFICATION`, `ACTIVE`, `LOCKED`).
     * `role` (String): Lọc theo vai trò người dùng (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN` hoặc `STUDENT`, `INSTRUCTOR`, `ADMIN`).
     * Mặc định hiển thị trang 0, kích thước 20 bản ghi/trang, sắp xếp theo thời gian tạo mới nhất (`createdAt,desc`). Tự động tải kèm thông tin `fullName`, `bio`, `avatarUrl` từ hồ sơ người dùng.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<PageResponse<UserResponse>>` gồm danh sách `content`, số trang, tổng số bản ghi và cờ đánh dấu trang cuối.

2. **`GET /api/v1/admin/users/{userId}` (Chi tiết người dùng):**
   * **Tác dụng:** Xem toàn bộ thông tin hồ sơ, vai trò và trạng thái của một người dùng bất kỳ theo mã định danh `userId`. Dữ liệu trả về đã được làm sạch (redact) tuyệt đối không chứa mật khẩu băm, token hay secret nội bộ.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<UserResponse>`.

3. **`PUT /api/v1/admin/users/{userId}/roles` (Phân quyền người dùng):**
   * **Tác dụng:** Thay đổi và gán lại danh sách vai trò cho người dùng (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`). Bảo đảm bất biến nghiệp vụ cốt lõi: *Không cho phép hạ hoặc tước bỏ vai trò Admin của tài khoản Quản trị viên cuối cùng trong hệ thống* (`BR-AUTH-04`). Tự động ghi nhật ký kiểm toán `ROLES_REPLACED`.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<UserResponse>` chứa danh sách vai trò mới của người dùng sau khi cập nhật.

4. **`PATCH /api/v1/admin/users/{userId}/status` (Khóa / Mở khóa tài khoản):**
   * **Tác dụng:** Chuyển đổi trạng thái hoạt động của tài khoản người dùng (`ACTIVE` sang `LOCKED` hoặc ngược lại). Khi tài khoản bị khóa (`LOCKED`), hệ thống lập tức thu hồi toàn bộ phiên làm việc (Refresh Token) và đưa các Access Token JTI đang lưu thông vào Redis Blacklist nhằm vô hiệu hóa truy cập tức thì. Ghi nhận nhật ký kiểm toán `USER_LOCKED` hoặc `USER_STATUS_UPDATED`.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<UserResponse>` phản ánh trạng thái tài khoản mới.

5. **`DELETE /api/v1/admin/users/{userId}` (Xóa tài khoản):**
   * **Tác dụng:** Xóa tài khoản người dùng khỏi hệ thống theo `userId` khi có yêu cầu nghiệp vụ hợp lệ. Ghi nhận kiểm toán `USER_DELETED`.
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<Void>`.

6. **`GET /api/v1/admin/audit-logs` (Tra cứu nhật ký kiểm toán):**
   * **Tác dụng:** Cung cấp giao diện truy vấn lịch sử hành động bảo mật hệ thống (Audit Logs) dưới dạng chỉ đọc (Read-only, không có API sửa/xóa). Hỗ trợ phân trang và bộ lọc linh hoạt theo `actorUserId`, `targetUserId`, hành vi (`action`), loại tài nguyên (`resourceType`) và khoảng thời gian (`from`, `to`).
   * **Phản hồi:** Trả về HTTP `200 OK` với `ApiResponse<PageResponse<AuditLogResponse>>`.

##### 9.1.4. Phân hệ Chẩn đoán & Sức khỏe Dịch vụ (`/ping`, `/api/v1/ping/**`)

1. **`GET /ping`, `/api/v1/ping` (Kiểm tra sức khỏe tổng hợp):**
   * **Tác dụng:** Chẩn đoán nhanh trạng thái hoạt động của `auth-service` và toàn bộ kết nối tới hạ tầng phụ thuộc: CSDL PostgreSQL (`auth_db`), Redis Cache/Blacklist và RabbitMQ Broker.
   * **Phản hồi:** Trả về HTTP `200 OK` nếu hệ thống ở trạng thái `UP` hoặc `DEGRADED`; trả về HTTP `503 Service Unavailable` nếu CSDL cốt lõi bị gián đoạn (`DOWN`).
2. **`GET /api/v1/ping/db`, `/redis`, `/rabbitmq` (Kiểm tra riêng biệt từng thành phần):**
   * **Tác dụng:** Thăm dò độc lập độ trễ và khả năng kết nối tới từng dịch vụ hạ tầng riêng rẽ phục vụ quản trị và xử lý sự cố.

---

### 9.2. Phần 2: Danh mục Internal REST APIs (`/internal/**` và `/actuator/**`)

Các endpoint thuộc phân hệ này được thiết kế dành riêng cho giao tiếp nội bộ giữa các microservices trong hệ sinh thái LMS hoặc Gateway/Admin BFF Dashboard. Các endpoint này bị chặn truy cập từ Internet công cộng qua API Gateway.

#### Bảng tổng hợp Internal APIs:

| Phương thức | Đường dẫn Endpoint | Request DTO | Response DTO | Caller chính | Timeout / Fallback |
| :---: | :--- | :--- | :--- | :--- | :--- |
| `GET` | `/internal/users/metrics` | — | `ApiResponse<UserMetricsResponse>` | Gateway / Admin BFF Dashboard | 2 giây; BFF trả về `stale/unknown` khi sự cố |
| `GET` | `/internal/users/{userId}` | — | `ApiResponse<UserResponse>` | Microservices nội bộ (Course, Enrollment...) | 1 giây; Circuit Breaker fallback |
| `POST` | `/internal/users/batch` | `UserBatchRequest` | `ApiResponse<List<UserResponse>>` | Course, Community, Enrollment | 2 giây; Fallback danh sách rỗng, giải quyết N+1 RPC |
| `GET` | `/internal/users/by-email` | Query: `email` | `ApiResponse<UserResponse>` | Notification Service, BFF | 1 giây; Circuit Breaker fallback |
| `POST` | `/internal/users/validate` | `UserValidateRequest` | `ApiResponse<UserValidateResponse>` | Course, Enrollment Services | 1 giây; Fail-Closed: từ chối giao dịch khi không hợp lệ |
| `POST` | `/internal/auth/introspect` | `TokenIntrospectRequest` | `ApiResponse<TokenIntrospectResponse>` | API Gateway, Microservices | 1 giây; Thẩm định token và kiểm tra Redis Blacklist |
| `GET` | `/actuator/health` | — | `Map<String, Object>` | Docker / K8s / Consul / Gateway | 1 giây; Đánh dấu trạng thái `UP` hoặc `DOWN` |
| `GET` | `/actuator/prometheus` | — | Prometheus Plaintext | Prometheus Scraper Agent | Không public ra ngoài |

#### Chi tiết tác dụng & nghiệp vụ vận hành của từng Internal API:

##### 9.2.1. Phân hệ RPC & Thống kê Người dùng Nội bộ (`/internal/users/**` & `/internal/auth/**`)

1. **`GET /internal/users/metrics` (Thống kê số liệu người dùng - alias: `/api/internal/users/metrics`):**
   * **Tác dụng:** Cung cấp bức tranh tổng thể về số liệu người dùng phục vụ hiển thị trên Admin Console Dashboard (`UC-ADM-07`, `DES-SRV-01 §5.2`). Dữ liệu tính toán theo thời gian thực bao gồm:
     - `total`: Tổng số lượng tài khoản trong toàn hệ thống.
     - `active`: Số lượng tài khoản đang hoạt động bình thường.
     - `pendingVerification`: Số lượng tài khoản mới đăng ký đang chờ kích hoạt email.
     - `locked`: Số lượng tài khoản đang bị tạm khóa an ninh.
     - `byRole`: Cơ cấu số lượng người dùng theo từng vai trò (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`).
     - `newUsers`: Số lượng người dùng đăng ký mới trong vòng 24 giờ qua.
     - `period`: Khoảng thời gian thống kê (`from` - `to`).
     - `asOf`: Dấu thời gian chính xác khi trích xuất số liệu.
   * **Đặc tả vận hành:** Endpoint xử lý nhanh với timeout 2 giây. Admin BFF có thể cache Redis ngắn hạn (30-60s) để giảm tải cho DB.

2. **`GET /internal/users/{userId}` (Truy vấn thông tin người dùng liên dịch vụ):**
   * **Tác dụng:** Cung cấp thông tin danh tính (họ tên, email, ảnh đại diện, vai trò) của người dùng cho các vi dịch vụ khác trong kiến trúc vi dịch vụ (như `course-service` cần hiển thị thông tin Giảng viên, `enrollment-service` cần xác thực Học viên, hoặc `community-service` hiển thị tác giả bài viết) thông qua Spring Cloud OpenFeign client.
   * **Đặc tả vận hành:** Endpoint trả về dữ liệu nhanh, áp dụng mẫu thiết kế Fail-Closed và Resilience4j Circuit Breaker để bảo vệ dịch vụ.

3. **`POST /internal/users/batch` (Truy vấn thông tin hàng loạt người dùng - Chống N+1 RPC):**
   * **Tác dụng:** Tiếp nhận danh sách tối đa 100 `userIds` và trả về danh sách hồ sơ người dùng đầy đủ trong duy nhất một HTTP Request. Giải quyết triệt để vấn đề nghẽn mạng và bùng nổ kết nối khi hiển thị danh sách khóa học (kèm giảng viên), danh sách học viên, hoặc chuỗi 50 bình luận trong diễn đàn Community.
   * **Đặc tả vận hành:** Thực thi tối ưu bằng 2 câu truy vấn batch trong DB (`IN :userIds`), có timeout 2 giây.

4. **`GET /internal/users/by-email` (Tra cứu người dùng theo email):**
   * **Tác dụng:** Cung cấp thông tin danh tính người dùng dựa trên địa chỉ email. Phục vụ `notification-service` hoặc các luồng liên dịch vụ cần ánh xạ từ địa chỉ email người dùng sang `userId` và trạng thái tài khoản.
   * **Đặc tả vận hành:** Tra cứu trên chỉ mục duy nhất `email`, trả về `UserResponse` hoặc lỗi 404 RFC 7807 nếu không tồn tại.

5. **`POST /internal/users/validate` (Thẩm định tính hợp lệ và quyền hạn người dùng):**
   * **Tác dụng:** Cho phép các microservice nghiệp vụ (`course-service`, `enrollment-service`) thẩm định tức thì xem một người dùng có tồn tại, tài khoản có đang ở trạng thái `ACTIVE` và có mang vai trò yêu cầu (ví dụ `ROLE_INSTRUCTOR`, `ROLE_STUDENT`) hay không trước khi thực hiện các giao dịch quan trọng.
   * **Đặc tả vận hành:** Tuân thủ nguyên tắc **Fail-Closed**: nếu tài khoản bị khóa (`LOCKED`), chưa kích hoạt hoặc thiếu quyền, API phản hồi `valid: false` kèm lý do cụ thể, giúp caller từ chối giao dịch an toàn.

6. **`POST /internal/auth/introspect` (Thẩm định Access Token & kiểm tra Redis Blacklist - RFC 7662):**
   * **Tác dụng:** Cung cấp giao diện xác thực Token tập trung cho API Gateway hoặc các microservices nội bộ. Xác minh chữ ký số HS512, hạn sử dụng, phiên bản token (`tokenVersion`) và đặc biệt kiểm tra xem token JTI có đang nằm trong **Redis Blacklist** (do người dùng đăng xuất hoặc tài khoản bị khóa) hay không.
   * **Đặc tả vận hành:** Trả về `active: true` kèm thông tin `userId`, `email`, `roles`, `expiresAt` nếu token hợp lệ; trả về `active: false` nếu token đã hết hạn hoặc bị thu hồi.

##### 9.2.2. Phân hệ Giám sát & Quản lý Vận hành (`/actuator/**`)

1. **`GET /actuator/health` (Health & Readiness Probe):**
   * **Tác dụng:** Cung cấp thông tin về tính sẵn sàng và sức khỏe kỹ thuật của ứng dụng Spring Boot. Được sử dụng bởi Kubernetes Liveness/Readiness Probes, Docker Healthcheck, hoặc Consul Service Discovery để tự động điều phối traffic hoặc khởi động lại container khi gặp sự cố.
   * **Phản hồi:** Trả về `{"status": "UP"}` khi ứng dụng sẵn sàng phục vụ.

2. **`GET /actuator/prometheus` (Prometheus Metrics Scrape):**
   * **Tác dụng:** Xuất bản các chỉ số giám sát kỹ thuật chuyên sâu theo định dạng chuẩn OpenMetrics / Prometheus. Bao gồm số liệu đo đạc tài nguyên JVM (Heap, Non-Heap, GC pauses), số lượng Virtual Threads đang hoạt động, connection pool HikariCP của PostgreSQL, độ trễ các HTTP request và số lượng tin nhắn AMQP xuất bản. Phục vụ hệ thống Prometheus cào dữ liệu định kỳ và hiển thị Dashboard trên Grafana.

---

### 9.3. Quy chuẩn Vỏ bọc Phản hồi (Response Envelopes)

Nhằm đảm bảo tính nhất quán trên toàn bộ nền tảng LMS, mọi phản hồi thành công (2xx) đều được gói trong cấu trúc chuẩn:

#### 1. Vỏ bọc đơn lẻ (`ApiResponse<T>`):
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "userId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
    "email": "student@example.com",
    "fullName": "Nguyen Van A",
    "status": "ACTIVE",
    "roles": ["ROLE_STUDENT"]
  },
  "timestamp": "2026-11-13T02:00:00Z"
}
```

#### 2. Vỏ bọc danh sách phân trang (`PageResponse<T>`):
```json
{
  "success": true,
  "message": "Thành công",
  "data": {
    "content": [
      {
        "userId": "3fa85f64-5717-4562-b3fc-2c963f66afa6",
        "email": "student@example.com",
        "fullName": "Nguyen Van A",
        "roles": ["ROLE_STUDENT"]
      }
    ],
    "page": 0,
    "size": 20,
    "totalElements": 1,
    "totalPages": 1,
    "last": true
  },
  "timestamp": "2026-11-13T02:00:00Z"
}
```

---

### 9.4. Chuẩn phản hồi lỗi (RFC 7807 Problem Details)

Mọi phản hồi lỗi `4xx` và `5xx` đều được đóng gói theo tiêu chuẩn **RFC 7807 Problem Details** với `Content-Type: application/problem+json`, che giấu hoàn toàn Stack Trace để bảo đảm an toàn hệ thống:

```json
{
  "type": "https://api.lms.com/errors/INVALID_CREDENTIALS",
  "title": "Authentication failed",
  "status": 401,
  "detail": "Email hoặc mật khẩu không chính xác.",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS",
  "timestamp": "2026-11-13T02:00:00Z",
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
