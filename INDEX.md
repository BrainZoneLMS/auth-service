---
id: INDEX-001
type: index
title: Bản đồ Chỉ mục Tài liệu & Kiến trúc Mã nguồn auth-service
status: approved
version: 1.0
last_updated: 2026-11-13
---

# BẢN ĐỒ CHỈ MỤC TÀI LIỆU DỰ ÁN (GLOBAL DOCUMENT INDEX)

> **Repository:** `BrainZoneLMS/auth-service`  
> **Dịch vụ:** Auth & Identity Service (Port `8081`)  
> **Mục đích:** Quản lý danh tính tập trung, xác thực JWT & Refresh Token rotation, phân quyền RBAC, kiểm toán Audit Log và xuất bản sự kiện định danh qua RabbitMQ.  
> **Quy chuẩn quản trị:** Tuân thủ phân tầng tài liệu theo [documentation-management.md](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/rules/documentation-management.md).

---

## Mục lục (Table of Contents) {#table-of-contents}

* 1. [Quy ước Chỉ mục & Mã định danh (Document ID Conventions)](#id-conventions)
* 2. [Tài liệu Kiến trúc & Thiết kế Dịch vụ (Architecture & Design Docs)](#architecture-docs)
* 3. [Danh mục Quy tắc AI Agents (.agents/rules)](#rules-catalog)
* 4. [Danh mục Kỹ năng AI Agents (.agents/skills)](#skills-catalog)
* 5. [Bản đồ Cấu trúc Mã nguồn (Source Code Component Map)](#source-map)
* 6. [Hợp đồng REST API & Ma trận Xử lý Ngoại lệ (API & Exception Contracts)](#api-contracts)
* 7. [Ma trận Cấu hình Môi trường & Hạ tầng (Infra & Env Matrix)](#infra-matrix)
* 8. [Tài liệu Tham chiếu Bên ngoài (External Architecture Refs)](#external-refs)

---

## 1. Quy ước Chỉ mục & Mã định danh (Document ID Conventions) {#id-conventions}

Mọi tài liệu và thành phần trong repo đều được định danh duy nhất theo tiền tố chuẩn:

| Tiền tố | Loại tài liệu | Mục đích sử dụng |
| :--- | :--- | :--- |
| `INDEX-*` | `index` | Bản đồ chỉ mục toàn cục truy cập nhanh tài liệu và mã nguồn |
| `DES-SRV-*`| `design` | Đặc tả thiết kế kỹ thuật chi tiết cấp dịch vụ (Service Design) |
| `CB-*` | `codebase` | Bản đồ tổ chức cấu trúc mã nguồn, luồng dữ liệu và package |
| `REF-*` | `reference` | Tài liệu tham chiếu vận hành, hướng dẫn chạy dự án (README) |
| `RULE-*` | `rule` | Quy tắc ứng xử và bối cảnh dự án bắt buộc cho AI Agents |
| `SKILL-*` | `skill` | Kỹ năng nghiệp vụ và kỹ thuật chuyên sâu cho AI Agents |

---

## 2. Tài liệu Kiến trúc & Thiết kế Dịch vụ {#architecture-docs}

Danh mục tài liệu kỹ thuật cốt lõi trong repository:

| Document ID | Tiêu đề Tài liệu | Loại | Trạng thái | Phiên bản | Đường dẫn | Quan hệ (Relates To) | Tóm tắt nội dung |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`INDEX-001`** | Bản đồ Chỉ mục Tài liệu auth-service | `index` | `approved` | `1.0` | [`INDEX.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/INDEX.md) | N/A | Điểm tra cứu trung tâm cấu trúc toàn bộ repository và tài liệu kỹ thuật. |
| **`DES-SRV-01`** | Đặc tả Thiết kế Chi tiết Auth & Identity Service | `design` | `draft` | `0.1` | [`document/DES-SRV-01_Auth_Service.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/document/DES-SRV-01_Auth_Service.md) | `DES-001`, `REQ-001`, `ADR-001` $\rightarrow$ `ADR-009` | Đặc tả chi tiết kiến trúc tầng dịch vụ: RBAC, Token Lifecycle (RTR), ERD 8 bảng, Outbox Pattern, Fail-Closed Redis, MinIO Avatar. |
| **`CB-01`** | Kiến trúc Mã nguồn Auth & Identity Service | `codebase` | `draft` | `0.2` | [`document/CB-01_Auth_Service.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/document/CB-01_Auth_Service.md) | `DES-SRV-01`, `ADR-008`, `ADR-009` | Mô tả chi tiết sơ đồ package Simplicity-First, quy chuẩn DTO phân tách, cơ chế xử lý lỗi RFC 7807 và tích hợp hệ sinh thái. |
| **`REF-001`** | Hướng dẫn Khởi chạy & Vận hành Auth Service | `reference` | `approved` | `1.0` | [`README.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/README.md) | `CB-01`, `DES-SRV-01` | Hướng dẫn đóng gói Docker, cấu hình biến môi trường, khởi chạy Spring Boot và kiểm thử Smoke Tests (/ping). |

---

## 3. Danh mục Quy tắc AI Agents (`.agents/rules`) {#rules-catalog}

Các quy chuẩn và bối cảnh bắt buộc AI Agents phải tuân thủ nghiêm ngặt:

| Document ID | Quy tắc | Đường dẫn | Phạm vi bắt buộc |
| :--- | :--- | :--- | :--- |
| **`RULE-001`** | Documentation Management Rule | [`.agents/rules/documentation-management.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/rules/documentation-management.md) | Quy định tạo, sửa, gán ID, cập nhật TOC, bảo vệ tính toàn vẹn và đồng bộ `INDEX.md`. |
| **`RULE-002`** | LMS Project Context Rule | [`.agents/rules/lms-project-context.md`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/rules/lms-project-context.md) | Ngăn xếp công nghệ chuẩn: Java 21/25, Spring Boot 4.x/3.3+, Virtual Threads, Database-per-service (auth_db), RabbitMQ. |

---

## 4. Danh mục Kỹ năng AI Agents (`.agents/skills`) {#skills-catalog}

Bộ 9 kỹ năng chuyên môn chuẩn hóa trong repository:

| Kỹ năng | Thư mục | Trọng tâm nghiệp vụ & kỹ thuật |
| :--- | :--- | :--- |
| **`flyway-database-engineer`** | [`.agents/skills/flyway-database-engineer`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/flyway-database-engineer/SKILL.md) | Quản lý versioned migrations Flyway (`V1`, `V2`, `V3`), partial index, schema integrity và Redis 7 distributed locks. |
| **`lms-domain-invariants`** | [`.agents/skills/lms-domain-invariants`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/lms-domain-invariants/SKILL.md) | Bảo vệ bất biến miền LMS: quy chuẩn PK `<tablename_id>`, trạng thái tài khoản, vai trò bảo mật RBAC. |
| **`rabbitmq-event-driven`** | [`.agents/skills/rabbitmq-event-driven`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/rabbitmq-event-driven/SKILL.md) | Event naming chuẩn `lms.<domain>.<entity>.<action>`, Transactional Outbox pattern, tin cậy thông điệp và DLQ. |
| **`spring-microservices-architect`**| [`.agents/skills/spring-microservices-architect`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/spring-microservices-architect/SKILL.md) | Virtual Threads (Loom), OpenFeign, Resilience4j, RFC 7807 Problem Details. |
| **`simplicity-first`** | [`.agents/skills/simplicity-first`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/simplicity-first/SKILL.md) | Code tinh gọn cấp Senior, không trừu tượng hóa quá sớm, cấu trúc package phẳng và trực quan. |
| **`surgical-changes`** | [`.agents/skills/surgical-changes`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/surgical-changes/SKILL.md) | Chỉnh sửa chính xác, diff tối thiểu, không refactor lan man ngoài phạm vi yêu cầu. |
| **`think-before-coding`** | [`.agents/skills/think-before-coding`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/think-before-coding/SKILL.md) | Phân tích trade-off, làm rõ giả định và giải quyết mơ hồ trước khi viết code. |
| **`goal-driven-execution`** | [`.agents/skills/goal-driven-execution`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/goal-driven-execution/SKILL.md) | Triển khai theo mục tiêu kiểm chứng rõ ràng với vòng lặp verification liên tục. |
| **`karpathy-guidelines`** | [`.agents/skills/karpathy-guidelines`](file:///C:/Users/HOANG%20PHI/Desktop/auth-service/.agents/skills/karpathy-guidelines/SKILL.md) | Bộ nguyên tắc cốt lõi: Think first, Simplicity, Surgical edits, Goal-driven execution. |

---

## 5. Bản đồ Cấu trúc Mã nguồn (Source Code Component Map) {#source-map}

Toàn bộ mã nguồn thực thi được tổ chức theo cấu trúc phẳng và nhất quán:

```text
src/main/java/com/lms/auth/
├── AuthServiceApplication.java         # Main Entry Point Spring Boot
│
├── config/                             # Cấu hình hệ thống
│   ├── SecurityConfig.java             # Spring Security, PasswordEncoder (BCrypt), Stateless JWT filter
│   └── JwtTokenProvider.java           # Quản lý ký số và kiểm tra JWT bằng Nimbus JOSE + JWT
│
├── controller/                         # REST Controllers
│   ├── AuthController.java             # /api/v1/auth: register, login, refresh-token, logout, reset-password
│   ├── AdminController.java            # /api/v1/admin: users, roles, status
│   ├── UserController.java             # /api/v1/users: profile, change-password
│   ├── UserMetricsController.java      # /internal/users: metrics, user info
│   ├── AuditLogController.java         # /api/v1/admin/audit-logs: tra cứu nhật ký kiểm toán
│   └── PingController.java             # /ping, /api/v1/ping: kiểm tra sức khỏe Postgres, Redis, RabbitMQ
│
├── service/                            # Tầng nghiệp vụ xử lý logic
│   ├── AuthService.java                # Xác thực người dùng, băm mật khẩu, đăng ký & đăng nhập
│   ├── UserService.java                # Quản lý hồ sơ người dùng
│   ├── AuditLogService.java            # Ghi nhận (append-only) và tra cứu nhật ký kiểm toán
│   ├── OutboxEventPublisher.java       # Quét outbox_events và xuất bản sang RabbitMQ (lms.events)
│   └── strategy/                       # Chiến lược xác thực đa hình (Strategy Pattern)
│       ├── AuthStrategy.java           # Interface chiến lược xác thực
│       ├── AuthType.java               # Enum: EMAIL_PASSWORD, GOOGLE_OAUTH2, GITHUB_OAUTH2
│       └── PasswordAuthStrategy.java   # Xác thực bằng Email & Mật khẩu
│
├── repository/                         # Spring Data JPA Repositories
│   ├── UserRepository.java             # Truy vấn người dùng theo email (existsByEmail, findByEmail)
│   ├── RoleRepository.java             # Truy vấn vai trò theo mã định danh (findByCode)
│   ├── RefreshTokenRepository.java     # Quản lý refresh token & hỗ trợ xoay vòng RTR (findByTokenHash, findAllByFamilyId)
│   ├── AuditLogRepository.java         # Truy vấn nhật ký kiểm toán hỗ trợ JpaSpecificationExecutor
│   └── OutboxEventRepository.java      # Quản lý outbox_events hỗ trợ quét pending events qua index
│
├── entity/                             # JPA Entities (Tuân thủ triệt để PK <tablename_id>)
│   ├── User.java                       # Bảng users: user_id (UUID), email, password_hash, status
│   ├── Role.java                       # Bảng roles: role_id, code, name
│   ├── UserRole.java                   # Bảng user_roles: quan hệ người dùng - vai trò (composite key)
│   ├── UserProfile.java                # Bảng user_profiles: hồ sơ chi tiết (user_id PK/FK)
│   ├── RefreshToken.java               # Bảng refresh_tokens: quản lý xoay vòng token RTR
│   ├── PasswordReset.java              # Bảng password_resets: mã xác thực khôi phục mật khẩu
│   ├── AuditLog.java                   # Bảng audit_logs: nhật ký kiểm toán hành động bảo mật
│   └── OutboxEvent.java                # Bảng outbox_events: sự kiện giao dịch phát sang RabbitMQ
│
├── dto/                                # Data Transfer Objects & MapStruct
│   ├── request/                        # Inbound DTOs có Bean Validation
│   │   ├── RegisterRequest.java        # fullName, email, password, confirmPassword
│   │   ├── LoginRequest.java           # email, password, authType
│   │   ├── ChangePasswordRequest.java  # oldPassword, newPassword, confirmPassword
│   │   ├── LogoutRequest.java          # refreshToken
│   │   ├── PasswordResetRequest.java   # email
│   │   ├── PasswordResetConfirmRequest.java # token, newPassword, confirmPassword
│   │   ├── RefreshTokenRequest.java    # refreshToken
│   │   ├── UpdateProfileRequest.java   # fullName, bio, avatarUrl
│   │   ├── UpdateUserRolesRequest.java # roleCodes
│   │   └── UpdateUserStatusRequest.java# status
│   ├── response/                       # Outbound DTOs an toàn (không lộ hash/secret)
│   │   ├── RegisterResponse.java       # userId, status, message
│   │   ├── LoginResponse.java          # userId, status, message
│   │   ├── TokenResponse.java          # accessToken, refreshToken, tokenType, expiresIn
│   │   ├── UserResponse.java           # userId, email, fullName, roles, status
│   │   ├── MessageResponse.java        # message, timestamp
│   │   ├── UserMetricsResponse.java    # totalUsers, activeUsers, roleDistribution
│   │   └── AuditLogResponse.java       # auditLogId, userId, action, ipAddress, timestamp
│   └── mapper/
│       └── UserMapper.java             # MapStruct chuyển đổi Entity <-> DTO
│
└── exception/                          # Xử lý lỗi theo chuẩn RFC 7807 Problem Details
    ├── AuthExceptionHandler.java       # ControllerAdvice ưu tiên bắt HttpRequestMethodNotSupported (405), 404, 400
    ├── InvalidCredentialsException.java# HTTP 401: Sai email hoặc mật khẩu (ErrorCode.INVALID_CREDENTIALS)
    ├── EmailAlreadyExistsException.java# HTTP 409: Email đã đăng ký (ErrorCode.EMAIL_ALREADY_EXISTS)
    ├── PasswordMismatchException.java  # HTTP 400: Mật khẩu xác nhận không khớp (ErrorCode.VALIDATION_FAILED)
    └── AccountLockedException.java     # HTTP 403: Tài khoản bị khóa (ErrorCode.ACCOUNT_LOCKED)
```

---

## 6. Hợp đồng REST API & Ma trận Xử lý Ngoại lệ {#api-contracts}

### 6.1. Danh mục Public REST APIs (`/api/v1/**` và `/ping`)

| Method | Endpoint | Quyền hạn | Mô tả | Mã thành công | Lỗi có thể trả về |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`GET`** | `/ping`, `/api/v1/ping` | `PermitAll` | Kiểm tra toàn diện kết nối PostgreSQL, Redis, RabbitMQ | `200 OK` | `503 Service Unavailable` |
| **`GET`** | `/api/v1/ping/db`, `/redis`, `/rabbitmq` | `PermitAll` | Kiểm tra riêng biệt từng thành phần phụ thuộc | `200 OK` | `503 Service Unavailable` |
| **`POST`**| `/api/v1/auth/register` | `PermitAll` | Đăng ký tài khoản mới (`PENDING_VERIFICATION`), phát outbox event | `201 Created` | `400 Validation`, `409 Conflict` |
| **`POST`**| `/api/v1/auth/login` | `PermitAll` | Đăng nhập bằng Email/Password, cấp Access & Refresh Token | `200 OK` | `400 Validation`, `401 Unauthorized`, `403 Locked` |
| **`POST`**| `/api/v1/auth/refresh-token` | `PermitAll` | Xoay vòng Refresh Token Rotation (RTR), phát hiện reuse token | `200 OK` | `401 Unauthorized` |
| **`POST`**| `/api/v1/auth/logout` | `Bearer Token` | Thu hồi session, đưa Access Token JTI vào Redis Blacklist | `204 No Content`| `401 Unauthorized` |
| **`POST`**| `/api/v1/auth/password-reset/request` | `PermitAll` | Tiếp nhận quên mật khẩu, sinh reset token (TTL 15p), phát event outbox | `202 Accepted` | `400 Validation` |
| **`POST`**| `/api/v1/auth/verify-otp` | `PermitAll` | Xác thực OTP 6 số lưu trong Redis cho luồng phục hồi tài khoản | `200 OK` | `400 Validation`, `401 Unauthorized` |
| **`POST`**| `/api/v1/auth/password-reset/confirm` | `PermitAll` | Đặt mật khẩu mới bằng reset token hợp lệ | `204 No Content`| `400 Validation`, `422 Unprocessable` |
| **`GET`** | `/api/v1/users/me` | `Authenticated` | Xem thông tin hồ sơ và roles của chính người dùng hiện tại | `200 OK` | `401 Unauthorized` |
| **`PATCH`**| `/api/v1/users/me` | `Authenticated` | Cập nhật hồ sơ cá nhân (fullName, bio, avatarObjectKey) | `200 OK` | `400 Validation`, `401 Unauthorized` |
| **`POST`**| `/api/v1/users/me/change-password` | `Authenticated` | Đổi mật khẩu cá nhân từ JWT Subject, revoke các phiên khác | `204 No Content`| `400 Validation`, `401 Unauthorized` |
| **`GET`** | `/api/v1/admin/users` | `ROLE_ADMIN` | Tra cứu danh sách người dùng có phân trang (`PageResponse`) | `200 OK` | `403 Forbidden` |
| **`GET`** | `/api/v1/admin/users/{userId}` | `ROLE_ADMIN` | Xem chi tiết thông tin người dùng theo userId (đã redact) | `200 OK` | `403 Forbidden`, `404 Not Found` |
| **`PUT`** | `/api/v1/admin/users/{userId}/roles` | `ROLE_ADMIN` | Phân quyền vai trò mới cho người dùng, ghi nhận audit log | `200 OK` | `403 Forbidden`, `404 Not Found` |
| **`PATCH`**| `/api/v1/admin/users/{userId}/status` | `ROLE_ADMIN` | Khóa hoặc mở khóa tài khoản người dùng (`ACTIVE`/`LOCKED`) | `200 OK` | `403 Forbidden`, `404 Not Found` |
| **`DELETE`**| `/api/v1/admin/users/{userId}` | `ROLE_ADMIN` | Xóa tài khoản người dùng, ghi nhận kiểm toán `USER_DELETED` | `200 OK` | `403 Forbidden`, `404 Not Found` |
| **`GET`** | `/api/v1/admin/audit-logs` | `ROLE_ADMIN` | Tra cứu nhật ký kiểm toán phân trang và lọc động đa tiêu chí | `200 OK` | `403 Forbidden` |

### 6.2. Danh mục Internal REST APIs (`/internal/**`, `/actuator/**`)

| Method | Endpoint | Quyền hạn | Mô tả | Mã thành công | Lỗi có thể trả về |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **`GET`** | `/internal/users/metrics` | `Internal/BFF` | Thống kê số lượng user (total, active, pending, locked, byRole, newUsers) | `200 OK` | `500 Internal Error` |
| **`GET`** | `/internal/users/{userId}` | `Internal/RPC` | Lấy thông tin user phục vụ các service khác (Course, Enrollment...) | `200 OK` | `404 Not Found` |
| **`GET`** | `/actuator/health` | `PermitAll` | Spring Boot Actuator Health & Readiness Check | `200 OK` | `503 Service Unavailable` |
| **`GET`** | `/actuator/prometheus` | `Internal` | Prometheus metrics scrape endpoint phục vụ giám sát kỹ thuật | `200 OK` | `500 Internal Error` |

### 6.3. Quy chuẩn Mã lỗi Phản hồi (RFC 7807)

Tất cả các lỗi trả về đều có định dạng chuẩn:

```json
{
  "type": "https://api.lms.com/errors/INVALID_CREDENTIALS",
  "title": "Thông tin đăng nhập không chính xác",
  "status": 401,
  "detail": "Email hoặc mật khẩu không chính xác",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS",
  "timestamp": "2026-10-26T13:35:30.339603255Z"
}
```

---

## 7. Ma trận Cấu hình Môi trường & Hạ tầng {#infra-matrix}

### 7.1. Cấu hình Môi trường (`.env` vs Docker)

| Tên biến môi trường | Giá trị Local Dev | Giá trị trong Docker Compose | Ghi chú kỹ thuật |
| :--- | :--- | :--- | :--- |
| `SERVER_PORT` | `8081` | `8081` | Cổng HTTP Ingress của Auth Service |
| `AUTH_DB_HOST` | `localhost` | `postgres_shared` | Tên container DB trong mạng nội bộ |
| `AUTH_DB_PORT` | `5432` | `5432` | Port Postgres |
| `AUTH_DB_NAME` | `auth_db` | `auth_db` | Dedicated Logical Database cho Auth |
| `AUTH_DB_USERNAME` | `auth_user` | `auth_user` | User chuyên dụng (hoặc `postgres`) |
| `AUTH_DB_PASSWORD` | `auth_secure_pass_2026` | `auth_secure_pass_2026` | Mật khẩu DB hạ tầng |
| `REDIS_HOST` | `localhost` | `redis` | Container Redis trong `lms-app-net` |
| `REDIS_PORT` | `6379` | `6379` | Port Redis |
| `REDIS_PASSWORD` | `redis_secure_pass_2026` | `redis_secure_pass_2026` | Mật khẩu xác thực Redis |
| `RABBITMQ_HOST` | `localhost` | `rabbitmq` | Container RabbitMQ trong `lms-app-net` |
| `RABBITMQ_PORT` | `5672` | `5672` | Cổng AMQP Broker |
| `RABBITMQ_VHOST` | `/lms` | `/lms` | Virtual host độc lập của LMS |
| `RABBITMQ_USERNAME` | `lms_rabbit_admin` | `lms_rabbit_admin` | Tài khoản quản trị RabbitMQ |
| `RABBITMQ_PASSWORD` | `lms_rabbit_secure_pass_2026` | `lms_rabbit_secure_pass_2026` | Mật khẩu RabbitMQ |

### 7.2. Lệnh Khởi chạy & Vận hành

```powershell
# 1. Chạy hoàn toàn bằng Docker Compose (Khuyên dùng):
docker compose up -d

# 2. Rebuild lại sau khi sửa code Java:
mvn clean package -DskipTests
docker compose up -d --build

# 3. Chạy trực tiếp qua Maven trên máy Host:
mvn spring-boot:run
```

---

## 8. Tài liệu Tham chiếu Bên ngoài {#external-refs}

Các tài liệu kiến trúc cấp cao thuộc dự án tổng thể:

* **Hạ tầng Docker tập trung:** [`lms-infrastructure/README.md`](file:///C:/Users/HOANG%20PHI/Desktop/lms-infrastructure/README.md) (`REF-001`)
* **Thiết kế hạ tầng Docker 3-Tier:** [`lms-infrastructure/DES-003_Infrastructure_Deployment.md`](file:///C:/Users/HOANG%20PHI/Desktop/lms-infrastructure/DES-003_Infrastructure_Deployment.md) (`DES-003`)
* **Bản ghi quyết định kiến trúc cốt lõi:**
  * [`ADR-001`](file:///C:/Users/HOANG%20PHI/Desktop/Nghiep_Vu_LMS/design/adr/ADR-001.md): RabbitMQ Event Bus, AMQP Topic Exchange & Transactional Outbox.
  * [`ADR-002`](file:///C:/Users/HOANG%20PHI/Desktop/Nghiep_Vu_LMS/design/adr/ADR-002.md): Kiến trúc Xác thực Phi tập trung với JWT RS256/HS256.
  * [`ADR-006`](file:///C:/Users/HOANG%20PHI/Desktop/Nghiep_Vu_LMS/design/adr/ADR-006.md): Redis Distributed Mutex & Rate Limiting.
  * [`ADR-008`](file:///C:/Users/HOANG%20PHI/Desktop/Nghiep_Vu_LMS/design/adr/ADR-008.md): Phân vùng mạng 3 tầng Zero-Trust và cấm mở cổng Database ra ngoài Host.
  * [`ADR-009`](file:///C:/Users/HOANG%20PHI/Desktop/Nghiep_Vu_LMS/design/adr/ADR-009.md): Chuẩn hóa phản hồi lỗi toàn hệ thống theo RFC 7807 Problem Details.
