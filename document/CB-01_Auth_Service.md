---
id: CB-01
type: codebase-architecture
title: Codebase Architecture — Auth & Identity Service
status: approved
version: 1.1
last_updated: 2026-11-18
relates_to: [DES-SRV-01, REQ-001, ADR-001, ADR-002, ADR-003, ADR-004, ADR-005, ADR-008, ADR-009]
---

# CB-01 — CODEBASE ARCHITECTURE: AUTH & IDENTITY SERVICE

> Tài liệu này mô tả kiến trúc mã nguồn thực thi của **Auth & Identity Service** (`auth-service`, port `8081`). Dự án được tổ chức theo mô hình **Spring Boot MVC tinh gọn (Simplicity-First)**, loại bỏ các tầng abstraction dư thừa, phối hợp trực tiếp cùng hạ tầng tập trung `lms-infrastructure` và thư viện chia sẻ `lms-common`.

---

## 1. Folder Structure

```
auth-service/
├── src/
│   ├── main/
│   │   ├── java/com/lms/auth/
│   │   │   ├── AuthServiceApplication.java        # Entry point Spring Boot
│   │   │   │
│   │   │   ├── controller/                         # Controller Layer (REST Endpoints)
│   │   │   │   ├── PingController.java             # /ping, /api/v1/ping/** (kiểm tra CSDL & phụ thuộc)
│   │   │   │   ├── AuthController.java             # /api/v1/auth/** (register, login, refresh, logout, reset, verify-otp)
│   │   │   │   ├── UserController.java             # /api/v1/users/** (profile, change password)
│   │   │   │   ├── AdminController.java            # /api/v1/admin/** (users, status, roles, delete)
│   │   │   │   ├── AuditLogController.java         # /api/v1/admin/audit-logs (tra cứu nhật ký kiểm toán)
│   │   │   │   └── UserMetricsController.java      # /internal/users/** (metrics, user info nội bộ cho Gateway/BFF)
│   │   │   │
│   │   │   ├── service/                            # Service Layer (Business Logic & Transactions)
│   │   │   │   ├── AuthService.java                # Đăng ký, đăng nhập, refresh token rotation, logout
│   │   │   │   ├── UserService.java                # Quản lý profile, avatar presigned URL, đổi mật khẩu
│   │   │   │   ├── AdminService.java               # Khóa/mở khóa tài khoản, phân quyền, kiểm tra last-admin
│   │   │   │   ├── AuditLogService.java            # Ghi nhận và truy vấn audit logs
│   │   │   │   └── OutboxEventPublisher.java       # Quét outbox_events và publish sang RabbitMQ lms.events
│   │   │   │
│   │   │   ├── repository/                         # Repository Layer (Spring Data JPA)
│   │   │   │   ├── UserRepository.java
│   │   │   │   ├── RoleRepository.java
│   │   │   │   ├── UserRoleRepository.java
│   │   │   │   ├── UserProfileRepository.java
│   │   │   │   ├── RefreshTokenRepository.java
│   │   │   │   ├── PasswordResetRepository.java
│   │   │   │   ├── AuditLogRepository.java
│   │   │   │   └── OutboxEventRepository.java
│   │   │   │
│   │   │   ├── entity/                             # Entity Layer (JPA Entities & Domain Invariants)
│   │   │   │   ├── User.java
│   │   │   │   ├── Role.java
│   │   │   │   ├── UserRole.java
│   │   │   │   ├── UserProfile.java
│   │   │   │   ├── RefreshToken.java
│   │   │   │   ├── PasswordReset.java
│   │   │   │   ├── AuditLog.java
│   │   │   │   └── OutboxEvent.java
│   │   │   │
│   │   │   ├── dto/                                # DTO Layer (Requests, Responses, Mappers)
│   │   │   │   ├── request/                        # Inbound Request DTOs (validation)
│   │   │   │   │   ├── RegisterRequest.java
│   │   │   │   │   ├── LoginRequest.java
│   │   │   │   │   ├── RefreshTokenRequest.java
│   │   │   │   │   ├── LogoutRequest.java
│   │   │   │   │   ├── PasswordResetRequest.java
│   │   │   │   │   ├── OtpConfirmRequest.java
│   │   │   │   │   ├── PasswordResetConfirmRequest.java
│   │   │   │   │   ├── ChangePasswordRequest.java
│   │   │   │   │   ├── UpdateProfileRequest.java
│   │   │   │   │   ├── UpdateUserStatusRequest.java
│   │   │   │   │   └── UpdateUserRolesRequest.java
│   │   │   │   ├── response/                       # Outbound Response DTOs
│   │   │   │   │   ├── TokenResponse.java
│   │   │   │   │   ├── LoginResponse.java
│   │   │   │   │   ├── RegisterResponse.java
│   │   │   │   │   ├── ResetTokenResponse.java
│   │   │   │   │   ├── UserResponse.java
│   │   │   │   │   ├── AuditLogResponse.java
│   │   │   │   │   ├── UserMetricsResponse.java
│   │   │   │   │   └── MessageResponse.java
│   │   │   │   └── mapper/                         # MapStruct Mappers
│   │   │   │       └── UserMapper.java
│   │   │   │
│   │   │   ├── config/                             # Configuration & Security Infrastructure
│   │   │   │   ├── SecurityConfig.java             # Spring Security filter chain, CORS
│   │   │   │   ├── JwtTokenProvider.java           # Sinh/verify JWT (RS256/HS256)
│   │   │   │   ├── RedisConfig.java                # Token Blacklist & Rate Limiter Redis template
│   │   │   │   ├── RabbitMQConfig.java             # Exchange lms.events, publisher confirms
│   │   │   │   ├── MinioConfig.java                # MinIO S3 Presigned URL client
│   │   │   │   └── OpenApiConfig.java              # Swagger / OpenAPI documentation
│   │   │   │
│   │   │   └── exception/                          # Exception Handling (RFC 7807)
│   │   │       ├── GlobalExceptionHandler.java     # @RestControllerAdvice -> ProblemDetail
│   │   │       ├── AuthException.java
│   │   │       └── ErrorCode.java
│   │   │
│   │   └── resources/
│   │       ├── application.yml                     # Cấu hình mặc định, đọc biến từ .env
│   │       ├── application-local.yml               # Cấu hình môi trường local
│   │       ├── application-docker.yml              # Cấu hình chạy docker container
│   │       ├── db/migration/                       # Flyway SQL (V1__init_schema, V2__seed_roles, V3__indexes)
│   │       └── logback-spring.xml                  # JSON structured logging
│   │
│   └── test/
│       └── java/com/lms/auth/
│           ├── unit/                               # Mockito unit tests
│           └── integration/                        # @SpringBootTest + Testcontainers
│
├── document/                                       # Tài liệu đặc tả kiến trúc & thiết kế
├── .env.example
├── Dockerfile
├── pom.xml
└── README.md
```

**Vai trò các tầng theo mô hình Spring Boot MVC:**

| Tầng | Vai trò | Quy tắc phụ thuộc |
| :--- | :--- | :--- |
| `controller` | Tiếp nhận HTTP request, validate dữ liệu đầu vào (`@Valid`), điều phối và trả dữ liệu JSON / RFC 7807 | Chỉ gọi `service` |
| `service` | Xử lý logic nghiệp vụ, quản lý transaction (`@Transactional`), thực thi bất biến `BR-AUTH-xx`, Outbox event | Gọi `repository`, `entity`, `dto`, `config` |
| `repository` | Thao tác truy xuất CSDL PostgreSQL qua Spring Data JPA | Chỉ thao tác với `entity` |
| `entity` | Mô hình dữ liệu quan hệ JPA trong `auth_db`, lưu trữ trạng thái và cấu trúc bảng | Không phụ thuộc tầng ngoài |
| `dto` | Đối tượng vận chuyển dữ liệu API (Request/Response), MapStruct mappers | Tách biệt hợp đồng API khỏi entity nội bộ |
| `config` | Cấu hình Spring Security, JWT, Redis Blacklist, RabbitMQ Outbox, MinIO S3, OpenAPI | Cung cấp Bean hạ tầng cho ứng dụng |
| `exception` | Bắt lỗi tập trung (`@RestControllerAdvice`), chuẩn hóa lỗi theo RFC 7807 Problem Details | Độc lập, phục vụ toàn bộ service |

> **Ghi chú về phân ranh trách nhiệm hệ sinh thái:**
> - Toàn bộ cấu hình container, orchestrator, mạng nội bộ (`lms-app-net`, `lms-data-net`) được quản lý tập trung tại repo **`lms-infrastructure`**.
> - Các định nghĩa enum dùng chung, lớp chuẩn Event Envelope, ProblemDetail base, UserContext đã được kế thừa từ thư viện **`lms-common`**.
> - Cấu trúc trên giúp `auth-service` tập trung 100% vào nghiệp vụ danh tính mà không bị rối rắm bởi các tầng proxy trung gian.

---

## 2. Request / Response Flow

### 2.1. Sơ đồ tổng quan từ UI/UX hoặc Service khác đến Database

UI/UX không truy cập trực tiếp vào database. Mọi request đều đi qua API Gateway đối với public API (`/api/v1/**`), hoặc đi qua mạng nội bộ tới Internal Controller đối với BFF/service khác (`/internal/**`). Các luồng này được xử lý bởi các Controller và Service nội bộ của **Auth Service** trước khi thao tác CSDL `auth_db`, Redis hay Transactional Outbox.

```mermaid
flowchart TD
  UI["Web / Mobile UI/UX"] -->|HTTPS /api/v1/**| GW["API Gateway (:8080)"]
  OTHER["BFF / Microservices khác"] -->|OpenFeign /internal/**| INTERNAL["Internal Controller\n(UserMetricsController)"]

  GW -->|Forward: X-User-Id, X-User-Roles, X-Correlation-Id| PUBLIC["Public Controllers\n(AuthController, UserProfileController, AdminUserController)"]

  PUBLIC --> AUTH_SVC["Auth Core Services\n(AuthService, TokenService, PasswordResetService)"]
  INTERNAL --> METRIC_SVC["User Metrics Service\n(UserMetricsService)"]

  AUTH_SVC --> DOMAIN["Domain Entities & Invariants\n(User, Role, RefreshToken, BR-AUTH-xx)"]
  METRIC_SVC --> DOMAIN

  DOMAIN --> REPO["Spring Data JPA Repositories"]
  REPO --> DB[("PostgreSQL: auth_db")]

  AUTH_SVC --> REDIS[("Redis 7: Blacklist & Rate Limit")]
  AUTH_SVC --> OUTBOX["Transactional Outbox: outbox_events"]
  OUTBOX --> PUBLISHER["Outbox Publisher Scheduler"]
  PUBLISHER --> MQ[("RabbitMQ: lms.events")]
  MQ --> NOTIF["Notification Service (:8086)"]

  PUBLIC -.->|JSON 2xx / RFC 7807| GW
  GW -.->|Response| UI
  INTERNAL -.->|JSON 2xx / RFC 7807| OTHER
```

**Ý nghĩa các đường đi:**

1. **UI/UX → Gateway → Public Controllers:** Client gửi request tới Gateway; Gateway xác thực chữ ký JWT ở edge, forward identity headers (`X-User-Id`, `X-User-Roles`, `X-Correlation-Id`) vào các Public Controller của Auth Service (`AuthController`, `UserProfileController`, `AdminUserController`).
2. **BFF / Service khác → Internal Controller:** Caller nội bộ gọi endpoint `/internal/users/metrics` bằng OpenFeign qua mạng nội bộ `lms-app-net`, `UserMetricsController` gọi `UserMetricsService` để tổng hợp số liệu read-only từ `auth_db`.
3. **Auth Services → Database & Caching:** Các Service nội bộ của Auth Service áp dụng business rules (`BR-AUTH-xx`), gọi JPA Repository để đọc/ghi CSDL `auth_db`, ghi `audit_logs`, cập nhật Redis blacklist và lưu `outbox_events` trong cùng một transaction.
4. **Outbox → RabbitMQ:** Sau khi transaction commit, `OutboxPublisherScheduler` quét `outbox_events` và xuất bản lên RabbitMQ `lms.events` để Notification Service tiêu thụ.

Sơ đồ dưới đây là flow chuẩn cho các public endpoint. Gateway xác thực request ở edge; Auth Service vẫn kiểm tra trạng thái tài khoản, ownership và business rule tại resource boundary.

```mermaid
sequenceDiagram
  autonumber
  actor C as Client
  participant GW as API Gateway (:8080)
  participant AUTH as Auth Service (:8081)
  participant DB as PostgreSQL (auth_db)
  participant OUTBOX as Outbox Publisher
  participant MQ as RabbitMQ (lms.events)
  participant NOTIF as Notification Service

  C->>GW: HTTP request /api/v1/auth/{operation}
  GW->>GW: Verify JWT, iss/aud/exp/nbf, rate limit and correlationId
  alt Public request or valid authenticated request
    GW->>AUTH: Forward request + X-User-Id/X-User-Roles/X-Correlation-Id
    AUTH->>AUTH: Validate DTO and enforce BR-AUTH-xx
    alt Validation or authorization fails
      AUTH-->>GW: 400/401/403/422 Problem Details
      GW-->>C: 400/401/403/422 application/problem+json
    else Business operation succeeds
      AUTH->>DB: Read/write users, tokens, audit_logs
      opt Operation publishes a domain event
        AUTH->>DB: Insert outbox_events in the same transaction
      end
      DB-->>AUTH: Commit and return result
      AUTH-->>GW: 200/201/202/204 response
      GW-->>C: 200/201/202/204 JSON or empty body
      opt Outbox event exists after COMMIT
        OUTBOX->>DB: Poll PENDING/FAILED outbox_events
        OUTBOX->>MQ: Publish envelope to lms.events
        MQ-->>NOTIF: Deliver auth.* event
        NOTIF-->>MQ: ACK after idempotent processing
      end
    end
  else Gateway rejects request
    GW-->>C: 401/403/429 application/problem+json
  end
```

Ví dụ cụ thể theo endpoint `POST /api/v1/auth/login`:

1. `AuthController.login()` nhận `LoginRequest`, validate.
2. `AuthServiceImpl.login()` mở transaction, gọi `UserRepository.findByEmail()`.
3. Verify BCrypt → nếu sai, ghi `AuditLogService.record(LOGIN_FAILED)` và throw `InvalidCredentialsException` → `401`.
4. Nếu đúng: `TokenServiceImpl` tạo JWT pair + `family_id`, `RefreshTokenRepository.save()`.
5. `UserRepository` cập nhật `last_login_at`; `AuditLogService.record(LOGIN_SUCCEEDED)`.
6. Commit transaction → `TokenServiceImpl` builds `TokenResponse` → `200 OK`.

---

## 3. API Contract

Chuẩn response bao bọc: thành công `{ "data": {...} }` hoặc `{ "data": [...], "pagination": {...} }`; lỗi theo RFC 7807 `application/problem+json`.

### 3.1. Public REST APIs (`/api/v1/**` và `/ping`)

| Endpoint | Method | Request | Response (2xx) | Status | Error Response |
| :--- | :--- | :--- | :--- | :---: | :--- |
| `/api/v1/auth/register` | POST | `{fullName, email, password, confirmPassword}` | `{userId, status: PENDING_VERIFICATION, message}` | `201` | `400 VALIDATION_FAILED`, `409 EMAIL_ALREADY_REGISTERED` |
| `/api/v1/auth/login` | POST | `{email, password}` | `{accessToken, tokenType, expiresIn:900, refreshToken, refreshExpiresIn:604800, user}` | `200` | `401 INVALID_CREDENTIALS`, `403 ACCOUNT_LOCKED` |
| `/api/v1/auth/refresh-token` | POST | `{refreshToken}` | Cùng shape token như login | `200` | `401 TOKEN_INVALID`, `401 REFRESH_TOKEN_REUSE_DETECTED` |
| `/api/v1/auth/logout` | POST | `{refreshToken?, allSessions?}` (Bearer token) | — | `204` | `401 TOKEN_INVALID` |
| `/api/v1/auth/password-reset/request` | POST | `{email}` | `{message: RESET_REQUEST_ACCEPTED}` | `202` | `400 VALIDATION_FAILED` |
| `/api/v1/auth/verify-otp` | POST | `{email, otp}` | `{message: "OTP hợp lệ."}` | `200` | `400 VALIDATION_FAILED`, `401 INVALID_CREDENTIALS` |
| `/api/v1/auth/password-reset/confirm` | POST | `{resetToken, newPassword, confirmPassword}` | — | `204` | `422 RESET_TOKEN_INVALID` |
| `/api/v1/users/me` | GET | Bearer token | `{id, email, status, fullName, bio, avatarUrl, roles, createdAt, updatedAt}` | `200` | `401 TOKEN_INVALID` |
| `/api/v1/users/me` | PATCH | `{fullName?, bio?, avatarObjectKey?}` | User đã cập nhật | `200` | `400 VALIDATION_FAILED` |
| `/api/v1/users/me/change-password` | POST | `{currentPassword, newPassword, confirmPassword}` | — | `204` | `401 INVALID_CREDENTIALS` |
| `/api/v1/admin/users` | GET | Query: `page,size,sort,q,status,role` | `{content:[User], page, size, totalElements, totalPages, last}` | `200` | `403 FORBIDDEN_OPERATION` |
| `/api/v1/admin/users/{userId}` | GET | — | User (đã redact) | `200` | `404 USER_NOT_FOUND` |
| `/api/v1/admin/users/{userId}/status` | PATCH | `{status, reason}` | User đã cập nhật | `200` | `404 USER_NOT_FOUND`, `403 FORBIDDEN_OPERATION` |
| `/api/v1/admin/users/{userId}/roles` | PUT | `{roles:[...]}` | User đã cập nhật | `200` | `422 ROLE_CHANGE_NOT_ALLOWED` |
| `/api/v1/admin/users/{userId}` | DELETE | — | `{success: true}` | `200` | `404 USER_NOT_FOUND`, `403 FORBIDDEN_OPERATION` |
| `/api/v1/admin/audit-logs` | GET | Query: `actorUserId,targetUserId,action,from,to,page,size` | `{content:[AuditLog], page, size, totalElements, totalPages, last}` | `200` | `403 FORBIDDEN_OPERATION` |
| `/ping`, `/api/v1/ping` | GET | — | `{service, port, database, redis, rabbitmq, status}` | `200/503` | `503 DEPENDENCY_UNAVAILABLE` |
| `/api/v1/ping/db`, `/api/v1/ping/redis`, `/api/v1/ping/rabbitmq` | GET | — | `{status, ...}` | `200/503` | `503 DEPENDENCY_UNAVAILABLE` |

### 3.2. Internal REST APIs (`/internal/**`, không public, chỉ Gateway/BFF và Microservices gọi nội bộ)

| Endpoint | Method | Request | Response | Timeout/Fallback |
| :--- | :--- | :--- | :--- | :--- |
| `/internal/users/metrics` | GET | — | `{total, active, pendingVerification, locked, byRole, newUsers, period, asOf}` | 2s; BFF trả `stale/unknown` khi lỗi |
| `/internal/users/{userId}` | GET | — | `{id, email, status, fullName, bio, avatarUrl, roles, createdAt, updatedAt}` | 1s; Trả thông tin user cho inter-service Feign calls |
| `/internal/users/batch` | POST | `{userIds: [UUID]}` | `[{id, email, status, fullName, ...}]` | 2s; Trả danh sách rỗng / degraded |
| `/internal/users/by-email` | GET | Query: `email` | `{id, email, status, fullName, ...}` | 1s; Trả 404 khi không tìm thấy |
| `/internal/users/validate` | POST | `{userId, requiredRole?}` | `{userId, valid, exists, status, hasRequiredRole, message}` | 1s; Fail-Closed |
| `/internal/auth/introspect` | POST | `{token}` | `{active, userId, email, roles, expiresAt, jti, message}` | 1s; RFC 7662 Token Introspection |
| `/actuator/health` | GET | — | `{status: UP\|DOWN}` | 1s |
| `/actuator/prometheus` | GET | — | Metrics Prometheus format | Không expose qua Gateway |

### 3.3. Quy ước mã HTTP Status

| Status | Ý nghĩa trong service này |
| :---: | :--- |
| `200` | Đọc/cập nhật thành công |
| `201` | Tạo tài khoản mới (`register`) |
| `202` | Yêu cầu đã nhận, xử lý bất đồng bộ (`password-reset/request`) |
| `204` | Thành công, không trả body (`logout`, `change-password`, `password-reset/confirm`) |
| `400` | Request sai format hoặc validation thất bại |
| `401` | Chưa xác thực / token không hợp lệ / sai credential |
| `403` | Đã xác thực nhưng thiếu quyền hoặc tài khoản bị khóa |
| `404` | Không tìm thấy resource (chỉ dùng cho Admin lookup theo `userId`) |
| `409` | Xung đột dữ liệu (email trùng, concurrent update) |
| `422` | Dữ liệu hợp lệ về format nhưng vi phạm business rule |
| `503` | Redis/RabbitMQ/DB không sẵn sàng cho thao tác bảo mật bắt buộc |
| `500` | Lỗi không dự kiến |

### 3.4. Cấu trúc Error Response (RFC 7807)

```json
{
  "type": "https://api.lms.com/errors/invalid-credentials",
  "title": "Authentication failed",
  "status": 401,
  "detail": "Thông tin xác thực không hợp lệ.",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS",
  "timestamp": "2026-09-24T10:00:00Z",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f",
  "invalidParams": []
}
```

Danh mục đầy đủ 14 `code` (`INVALID_REQUEST`, `VALIDATION_FAILED`, `INVALID_CREDENTIALS`, `TOKEN_INVALID`, `REFRESH_TOKEN_REUSE_DETECTED`, `ACCOUNT_LOCKED`, `FORBIDDEN_OPERATION`, `USER_NOT_FOUND`, `RESET_TOKEN_INVALID`, `EMAIL_ALREADY_REGISTERED`, `ROLE_CHANGE_NOT_ALLOWED`, `RESOURCE_CONFLICT`, `DEPENDENCY_UNAVAILABLE`, `INTERNAL_ERROR`) xem `DES-SRV-01_Auth_Service.md` §7.3 — được hiện thực 1-1 thành `enum ErrorCode` + exception tương ứng trong `domain/exception`, xử lý tập trung tại `GlobalExceptionHandler`.

---

## 4. Database

### 4.1. Database

* **Engine:** PostgreSQL 16, database `auth_db`, container `postgres_auth:5432` trên network `lms-data-net`.
* **Nguyên tắc:** Database-per-service — không Foreign Key vật lý ra ngoài `auth_db`; các `*_id` liên service (`user_id` ở service khác) là logical reference.

### 4.2. Tables (tóm tắt — schema chi tiết xem `DES-SRV-01_Auth_Service.md` §3.2)

| Bảng | Vai trò | Ghi chú thực thi |
| :--- | :--- | :--- |
| `users` | Tài khoản, credential, trạng thái | `email` kiểu `CITEXT`, unique; `password_hash` BCrypt |
| `roles` | Danh mục RBAC (`ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`) | Seed cố định qua migration `V2` |
| `user_roles` | Quan hệ N-N user ↔ role | PK composite `(user_id, role_id)` |
| `user_profiles` | Hồ sơ hiển thị (tách khỏi credential) | `avatar_object_key` trỏ MinIO, không lưu URL đã ký |
| `refresh_tokens` | Phiên refresh, hỗ trợ rotation + reuse detection | `token_hash` unique; `family_id` nhóm token |
| `password_resets` | Yêu cầu reset một lần | `token_hash` unique, TTL 15 phút |
| `audit_logs` | Nhật ký append-only | Không có API `UPDATE`/`DELETE` |
| `outbox_events` | Transactional Outbox | Publisher chỉ đọc `status IN (PENDING, FAILED)` |

### 4.3. Schema (Entity JPA tương ứng `domain/entity/`)

* Mỗi bảng ↔ 1 class `@Entity` cùng tên (PascalCase, số ít): `users` → `User`, `refresh_tokens` → `RefreshToken`.
* `UserStatus`, `RefreshTokenStatus`, `OutboxStatus` ánh xạ bằng `@Enumerated(EnumType.STRING)` — không dùng ordinal.
* Không khai báo `@ManyToOne`/`@OneToMany` JPA relationship xuyên bảng logical-reference (`actor_user_id`, `target_user_id`, `granted_by`, `aggregate_id`) để tránh N+1 và giữ đúng ranh giới database-per-service; các trường này là `UUID` thuần.
* `audit_logs` và `outbox_events` **immutable** ở tầng repository: chỉ có method `save()`/`findBy...()`, không expose `update()`/`delete()`.

### 4.4. Migration / Seed (Flyway, `infrastructure/persistence/migration/`)

| File | Nội dung |
| :--- | :--- |
| `V1__init_schema.sql` | `CREATE TABLE` cho 8 bảng, extension `pgcrypto` (cho `gen_random_uuid()`), `citext` |
| `V2__seed_roles.sql` | `INSERT` 3 role cố định `ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN` |
| `V3__indexes.sql` | 8 index theo `DES-SRV-01_Auth_Service.md` §3.3 (`uq_users_email`, `idx_refresh_tokens_family`, `idx_outbox_pending` partial index...) |

Flyway chạy tự động khi service khởi động (`spring.flyway.enabled=true`); không chỉnh sửa file migration đã merge — mọi thay đổi schema là file `V{n+1}__*.sql` mới.

---

## 5. Design Patterns

| Pattern | Dùng ở đâu | Tại sao dùng |
| :--- | :--- | :--- |
| **Layered Architecture** (api / application / domain / infrastructure) | Toàn bộ cấu trúc thư mục §1 | Tách biệt HTTP, business logic và chi tiết kỹ thuật; dễ test từng tầng độc lập |
| **Repository Pattern** | `infrastructure/persistence/repository/*` | Che giấu chi tiết truy vấn JPA khỏi `application/service`; dễ mock trong unit test |
| **DTO Pattern** | `application/dto/request`, `application/dto/response` | Không expose Entity JPA (đặc biệt `password_hash`) ra ngoài API; tách hợp đồng API khỏi schema DB |
| **Mapper Pattern (MapStruct)** | `application/mapper/*` | Chuyển đổi Entity ↔ DTO tường minh, tránh lộ trường nhạy cảm do quên `@JsonIgnore` |
| **Transactional Outbox** | `RefreshToken`/`User` insert + `OutboxEvent` insert cùng transaction (`AuthServiceImpl`), `OutboxPublisherScheduler` đọc sau commit | Đảm bảo tính nguyên tử giữa ghi dữ liệu và phát event `USER_REGISTERED`/`PASSWORD_RESET_REQUESTED` (`BR-AUTH-10`), tránh event mồ côi khi publish trực tiếp lỗi |
| **Strategy Pattern** | `JwtTokenProvider` (RS256 hiện tại, có thể thay HS256 qua interface `TokenSigningStrategy`) | Cho phép đổi thuật toán ký JWT mà không sửa `TokenService` |
| **Chain of Responsibility (Filter Chain)** | `JwtAuthenticationFilter` trong `SecurityConfig` | Xác thực request theo từng bước (đọc header → verify → set SecurityContext) tách biệt, dễ thêm bước mới |
| **Circuit Breaker / Fallback** | Gọi `GET /internal/users/metrics` từ Gateway/BFF (Resilience4j phía caller) | Theo `ADR-003`; nếu Auth chậm/lỗi, BFF fallback `stale/unknown` thay vì làm sập toàn Dashboard |
| **Centralized Exception Handling (`@RestControllerAdvice`)** | `GlobalExceptionHandler` | Ánh xạ tập trung exception → RFC 7807 Problem Details, tránh lặp code try/catch ở từng Controller |
| **Builder Pattern** | Xây `EventEnvelope` (7 trường ADR-001), `TokenResponse` | Tạo object bất biến (immutable) có nhiều trường tùy chọn một cách rõ ràng |
| **Fail-Closed Pattern** | `RedisTokenBlacklistService` khi Redis không sẵn sàng | Trả `503 DEPENDENCY_UNAVAILABLE` thay vì coi như thành công — ưu tiên bảo mật hơn availability cho thao tác revoke |

---

## 6. Docker

### 6.1. Dockerfile (multi-stage build)

```dockerfile
# ---- Stage 1: Build ----
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn clean package -DskipTests -B

# ---- Stage 2: Runtime ----
FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/target/auth-service-*.jar app.jar
USER spring:spring
EXPOSE 8081
HEALTHCHECK --interval=30s --timeout=5s --start-period=40s --retries=3 \
  CMD wget -qO- http://localhost:8081/actuator/health | grep -q '"status":"UP"' || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
```

### 6.2. docker-compose.yml (đoạn khai báo `auth-service`, hợp nhất với `lms-infrastructure`)

```yaml
services:
  auth-service:
    build:
      context: ./auth-service
      dockerfile: Dockerfile
    container_name: auth-service
    env_file:
      - ./auth-service/.env
    expose:
      - "8081"
    depends_on:
      postgres_auth:
        condition: service_healthy
      redis:
        condition: service_healthy
      rabbitmq:
        condition: service_healthy
    networks:
      - lms-app-net
      - lms-data-net
    restart: unless-stopped

  postgres_auth:
    image: postgres:16-alpine
    container_name: postgres_auth
    environment:
      POSTGRES_DB: auth_db
      POSTGRES_USER: ${AUTH_DB_USERNAME}
      POSTGRES_PASSWORD: ${AUTH_DB_PASSWORD}
    volumes:
      - auth_db_data:/var/lib/postgresql/data
    networks:
      - lms-data-net
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U ${AUTH_DB_USERNAME} -d auth_db"]
      interval: 10s
      timeout: 5s
      retries: 5

volumes:
  auth_db_data:

networks:
  lms-app-net:
    driver: bridge
  lms-data-net:
    driver: bridge
```

### 6.3. Service container / Database container

* **`auth-service` container:** chạy JAR Spring Boot, expose port `8081` chỉ trong `lms-app-net` nội bộ (không mở ra Internet trực tiếp — chỉ Gateway `:8080` được public).
* **`postgres_auth` container:** PostgreSQL 16 riêng cho `auth_db`, tách biệt hoàn toàn với 5 database khác của các service còn lại (đúng nguyên tắc database-per-service của `lms-infrastructure`).
* **`redis`, `rabbitmq`:** dùng chung container hạ tầng đã khai báo ở `lms-infrastructure` (không tạo riêng cho auth-service), auth-service chỉ là một client kết nối tới.

### 6.4. Network / Volume / Environment

* **Network:** `lms-app-net` (Gateway ↔ auth-service ↔ Redis/RabbitMQ), `lms-data-net` (auth-service ↔ postgres_auth) — theo layout 3-tier network của `lms-infrastructure`.
* **Volume:** `auth_db_data` (named volume) để dữ liệu Postgres không mất khi container restart.
* **Environment:** nạp qua `env_file: ./auth-service/.env` (không hardcode secret trong `docker-compose.yml` hay commit `.env` thật — chỉ commit `.env.example`).

---

## 7. Configuration

### 7.1. `.env` (mẫu `.env.example`, không commit giá trị thật)

```dotenv
# Server
SERVER_PORT=8081
SPRING_PROFILES_ACTIVE=docker

# Database
AUTH_DB_URL=jdbc:postgresql://postgres_auth:5432/auth_db
AUTH_DB_USERNAME=auth_user
AUTH_DB_PASSWORD=changeme

# Redis
REDIS_HOST=redis
REDIS_PORT=6379
REDIS_PASSWORD=

# RabbitMQ
RABBITMQ_HOST=rabbitmq
RABBITMQ_PORT=5672
RABBITMQ_VHOST=/lms
RABBITMQ_USERNAME=lms
RABBITMQ_PASSWORD=changeme
RABBITMQ_EXCHANGE=lms.events

# JWT (RS256)
JWT_PRIVATE_KEY_PATH=/secrets/jwt/private.pem
JWT_PUBLIC_KEY_PATH=/secrets/jwt/public.pem
JWT_KEY_ID=auth-key-2026-09
JWT_ACCESS_TOKEN_EXPIRY_SECONDS=900
JWT_REFRESH_TOKEN_EXPIRY_SECONDS=604800
JWT_ISSUER=lms-auth-service
JWT_AUDIENCE=lms-platform

# MinIO
MINIO_ENDPOINT=http://minio:9000
MINIO_ACCESS_KEY=changeme
MINIO_SECRET_KEY=changeme
MINIO_BUCKET_PUBLIC_ASSETS=lms-public-assets
MINIO_PRESIGNED_URL_TTL_SECONDS=7200
```

### 7.2. Environment variables (nhóm theo mục đích)

| Nhóm | Biến chính | Dùng ở |
| :--- | :--- | :--- |
| Server | `SERVER_PORT`, `SPRING_PROFILES_ACTIVE` | `application.yml` |
| Database | `AUTH_DB_URL`, `AUTH_DB_USERNAME`, `AUTH_DB_PASSWORD` | `spring.datasource.*` |
| Redis | `REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD` | `RedisConfig`, `RedisTokenBlacklistService` |
| RabbitMQ | `RABBITMQ_HOST/PORT/VHOST/USERNAME/PASSWORD/EXCHANGE` | `RabbitMQConfig`, `OutboxEventPublisher` |
| JWT | `JWT_PRIVATE_KEY_PATH`, `JWT_PUBLIC_KEY_PATH`, `JWT_ACCESS_TOKEN_EXPIRY_SECONDS`, `JWT_REFRESH_TOKEN_EXPIRY_SECONDS` | `JwtTokenProvider`, `JwtConfig` |
| MinIO | `MINIO_ENDPOINT`, `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY`, `MINIO_BUCKET_PUBLIC_ASSETS` | `MinioPresignedUrlService` |

### 7.3. Config management

* **Nguồn cấu hình:** `application.yml` (mặc định) + `application-{profile}.yml` (`dev`/`docker`/`prod`) + biến môi trường `.env` (ưu tiên cao nhất, ghi đè YAML) — theo cơ chế Spring Boot Externalized Configuration.
* **Secret:** `JWT_PRIVATE_KEY_PATH`, mật khẩu DB/Redis/RabbitMQ/MinIO **không** commit vào Git; dùng Docker secret hoặc secret manager ở môi trường thật (đúng §7.4 `DES-SRV-01_Auth_Service.md`).
* **Key rotation:** signing key có `kid` (`JWT_KEY_ID`); khi xoay key, Gateway/Auth hỗ trợ đồng thời key cũ + mới trong giai đoạn chuyển tiếp trước khi thu hồi key cũ hoàn toàn.
* **Validation cấu hình khi khởi động:** dùng `@ConfigurationProperties` + `@Validated` để service fail-fast (không start) nếu thiếu biến bắt buộc, thay vì lỗi runtime khó dò.

---

## 8. Testing

### 8.1. Unit Test (`src/test/java/.../unit/`)

* **Công cụ:** JUnit 5 + Mockito, không load Spring context (`@ExtendWith(MockitoExtension.class)`).
* **Phạm vi:** `AuthServiceImplTest` (mock `UserRepository`, `RefreshTokenRepository`, `TokenService` → test `BR-AUTH-01..09`), `TokenServiceImplTest` (verify claims JWT, TTL), `AdminUserServiceImplTest` (invariant "không hạ role Admin cuối cùng").
* **Coverage mục tiêu:** ≥ 80% cho `application/service`, 100% cho các nhánh business rule (`BR-AUTH-xx`) và edge case ở `DES-SRV-01_Auth_Service.md` §4.2.

### 8.2. Integration Test (`.../integration/`)

* **Công cụ:** `@SpringBootTest` + Testcontainers (`postgres:16-alpine`, `redis:7-alpine`, `rabbitmq:3.13-management-alpine`) — môi trường gần giống thật, không mock DB/Redis/MQ.
* **Kịch bản trọng yếu:**
  * `AuthControllerIntegrationTest`: full flow register → verify DB có `PENDING_VERIFICATION` + `outbox_events` PENDING.
  * `RefreshTokenRotationIntegrationTest`: 2 request refresh đồng thời cùng 1 token → chỉ 1 request thành công, request còn lại kích hoạt `REFRESH_TOKEN_REUSE_DETECTED` và revoke cả family.
  * `OutboxPublisherIntegrationTest`: giả lập RabbitMQ down → `outbox_events.status` giữ `FAILED`/`PENDING`, không mất event; RabbitMQ phục hồi → event được publish lại.

### 8.3. API / E2E Test

* **Công cụ:** RestAssured (`AuthFlowE2ETest`, chạy trong CI trên container thật) + Postman/Newman collection cho smoke test thủ công/CI.
* **Kịch bản:** `register → (giả lập activation) → login → refresh-token → change-password → logout(allSessions=true) → login lại thất bại vì session cũ đã revoke`.
* **Kiểm tra hợp đồng:** đối chiếu response thực tế với OpenAPI spec (Swagger UI) đã export ở `/v3/api-docs`, đảm bảo không lệch contract so với §3.

---

## 9. Deployment

### 9.1. Build

```bash
# Build JAR
cd auth-service
mvn clean package -DskipTests

# Build Docker image
docker build -t lms/auth-service:{tag} .
```

`{tag}` = short Git commit SHA hoặc semantic version, gắn trong CI pipeline.

### 9.2. Deploy

```bash
# Local / dev (toàn bộ hệ sinh thái, theo NFR-OPS-01)
docker compose up -d --build auth-service

# Chỉ recreate auth-service sau khi có image mới
docker compose up -d --no-deps --build auth-service
```

CI/CD (GitHub Actions gợi ý): `test` (unit + integration Testcontainers) → `build` (Docker image, push registry) → `deploy` (SSH/compose pull + up trên server, hoặc trigger qua `wizard` script cho bước thủ công nếu môi trường capstone không có CD tự động hoàn toàn).

### 9.3. Environment

| Môi trường | Profile | Đặc điểm |
| :--- | :--- | :--- |
| `dev` | `application-dev.yml` | Chạy local, DB/Redis/MQ có thể là container riêng lẻ, log level `DEBUG` |
| `docker` (staging nội bộ nhóm) | `application-docker.yml` | Toàn bộ qua `docker compose`, dùng service name làm host (`postgres_auth`, `redis`, `rabbitmq`) |
| `prod` (nếu deploy demo nghiệm thu) | `application-prod.yml` | Log `INFO`, secret qua biến môi trường/secret manager, `spring.jpa.hibernate.ddl-auto=validate` (không tự sinh schema, chỉ Flyway) |

### 9.4. Health Check / Rollback

* **Health Check:** `GET /actuator/health` (dùng bởi Docker `HEALTHCHECK`, Gateway BFF `/api/v1/admin/health-overview`, và `depends_on: condition: service_healthy` của các service phụ thuộc). Trạng thái `DOWN` khi DB/Redis/RabbitMQ không kết nối được.
* **Readiness vs Liveness:** tách `management.endpoint.health.probes.enabled=true` để Gateway/orchestrator phân biệt "đang khởi động" và "đã chết hẳn", tránh rollback nhầm khi service chỉ đang warm-up.
* **Rollback:** giữ image tag theo Git SHA; khi bản mới lỗi, chạy `docker compose up -d --no-deps auth-service` với `image: lms/auth-service:{tag_cũ}` đã build trước đó — không rollback migration Flyway tự động (migration chỉ forward-only; nếu schema mới gây lỗi, viết `V{n+1}__*.sql` sửa tiếp thay vì xóa/sửa migration cũ đã chạy).
* **Kiểm tra sau deploy:** so khớp `/actuator/health` = `UP`, thử nhanh `register → login → refresh → logout` (subset của E2E §8.3) trước khi coi bản deploy là ổn định.

---

## Ghi chú nghiệm thu tài liệu

* Cấu trúc thư mục, API contract và schema DB trong tài liệu này bám sát 1-1 với `DES-SRV-01_Auth_Service.md` (§1–§7) — không tự phát sinh endpoint, bảng hoặc business rule ngoài phạm vi đã đặc tả.
* Khi `DES-SRV-01_Auth_Service.md` cập nhật (ví dụ thêm endpoint, đổi TTL token), file này (`CB-01`) cần được đồng bộ lại tương ứng để tránh lệch giữa thiết kế và hiện thực.
