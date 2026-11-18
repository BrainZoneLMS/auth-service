---
id: DES-SRV-01
type: design
title: Đặc tả Thiết kế Chi tiết Auth & Identity Service (Service Design Specification)
status: approved
version: 1.1
last_updated: 2026-11-18
relates_to: [DES-001, REQ-001, REF-003, ADR-001, ADR-002, ADR-003, ADR-004, ADR-005, ADR-008, ADR-009, UC-GUEST-03, UC-GUEST-04, UC-COM-01, UC-COM-02, UC-COM-03, UC-COM-04, UC-COM-05, UC-ADM-05, UC-ADM-06, UC-ADM-07, UC-ADM-08]
---

# DES-SRV-01 — ĐẶC TẢ THIẾT KẾ CHI TIẾT AUTH & IDENTITY SERVICE

> **Mục đích:** Tài liệu này đặc tả chi tiết kiến trúc tầng dịch vụ của **Auth & Identity Service** (`DES-SRV-01`), chịu trách nhiệm quản lý danh tính, tài khoản, JWT/Refresh Token, RBAC, hồ sơ cá nhân, thu hồi phiên và nhật ký kiểm toán. Dịch vụ phát hành các sự kiện định danh qua RabbitMQ, cung cấp metrics người dùng cho BFF và tuân thủ biểu mẫu chuẩn [REF-003](TEMPLATE_SERVICE_DESIGN.md) cùng các quyết định kiến trúc từ [ADR-001](../adr/ADR-001.md) đến [ADR-009](../adr/ADR-009.md).

---

## Mục lục (Table of Contents) {#table-of-contents}

* 1. [Tổng quan & Ranh giới Dịch vụ](#section-1-overview)
  * 1.1. [Mục đích](#overview-purpose)
  * 1.2. [Ranh giới trách nhiệm](#overview-boundary)
  * 1.3. [Công nghệ & ánh xạ cổng](#overview-techstack)
* 2. [Bản đồ Use Cases & Luồng Nghiệp vụ (Use Cases Mapping)](#section-2-usecases)
  * 2.1. [Nhóm Use Cases Chủ trì Trực tiếp (Primary Owner)](#usecases-primary)
  * 2.2. [Nhóm Use Cases Phối hợp & Cung cấp Dữ liệu (Collaborator)](#usecases-collaborator)
  * 2.5. [Luồng Tuần tự Nghiệp vụ Trọng yếu (Sequence Diagrams)](#sequence-diagrams)
  * 2.6. [Data Flow & Table Interaction](#data-flow)
* 3. [Thiết kế Cơ sở Dữ liệu Cấp Dịch vụ (Database Design)](#section-3-database)
  * 3.1. [Sơ đồ Thực thể Quan hệ (Mermaid ERD)](#database-erd)
  * 3.2. [Đặc tả Chi tiết Các Bảng Dữ liệu (Schema Tables)](#database-tables)
  * 3.3. [Chiến lược Chỉ mục Tối ưu (Indexing Strategy)](#database-indexes)
* 4. [Quy tắc Nghiệp vụ & Bất biến Miền (Business Invariants)](#section-4-invariants)
  * 4.1. [Danh mục Quy tắc Nghiệp vụ Trọng yếu](#business-rules)
  * 4.2. [Xử lý Tình huống Biên (Edge Cases)](#edge-cases)
* 5. [Hợp đồng RESTful API Chính (API Contracts)](#section-5-api)
  * 5.1. [Danh mục Public REST APIs (`/api/v1/**`)](#api-public-list)
  * 5.2. [Danh mục Internal OpenFeign APIs (`/internal/**`)](#api-internal-list)
  * 5.3. [Hợp đồng DTO tổng hợp của Gateway/BFF](#api-bff-contracts)
  * 5.4. [Đặc tả Chi tiết Từng Endpoint Cốt lõi](#api-endpoint-details)
* 6. [Giao tiếp Liên Dịch vụ & Xử lý Bất đồng bộ (Inter-service Communication)](#section-6-communication)
  * 6.1. [Sự kiện Xuất bản qua RabbitMQ (Published Events)](#events-published)
  * 6.2. [Sự kiện Lắng nghe từ RabbitMQ (Subscribed Events)](#events-subscribed)
  * 6.3. [Lời gọi Đồng bộ OpenFeign Ra Ngoài (Outbound REST Calls)](#openfeign-outbound)
  * 6.4. [Tích hợp Lưu trữ Đối tượng MinIO S3](#minio-storage)
  * 6.5. [Đối soát Phân quyền & Phân định Mã lỗi 403 vs 503](#error-code-audit)
* 7. [Bảo mật, Bộ nhớ đệm & Khả năng Phục hồi (NFR & Resilience)](#section-7-nfr)
  * 7.1. [Bảo mật & Phân quyền Truy cập (Security & RBAC)](#security-rbac)
  * 7.2. [Cơ chế Redis Token Blacklist & Cache](#redis-blacklist-details)
  * 7.3. [Khả năng Chịu lỗi & Từ điển Mã lỗi RFC 7807 (Problem Details)](#resilience-errors)
  * 7.4. [Cấu hình Bảo vệ Secret & Key Rotation](#key-rotation)
  * 7.5. [Kiểm tra nghiệm thu tài liệu](#acceptance-check)

---

## 1. Tổng quan & Ranh giới Dịch vụ (Service Overview & Boundary) {#section-1-overview}

### 1.1. Mục đích Dịch vụ (Purpose) {#overview-purpose}

Auth & Identity Service quản lý toàn bộ danh tính và vòng đời tài khoản trong LMS: đăng ký, kích hoạt, đăng nhập, cấp cặp JWT, refresh token rotation, logout, khôi phục/đổi mật khẩu, hồ sơ cá nhân, RBAC và thao tác quản trị người dùng. `auth_db` là nguồn dữ liệu chuẩn cho trạng thái tài khoản và vai trò; các service khác chỉ lưu `user_id` dạng logic hoặc nhận identity context từ Gateway.

API Gateway xác thực chữ ký Access Token và chuyển tiếp `X-User-Id`, `X-User-Roles`, `X-Correlation-Id` theo [DES-001](../DES-001.md) và [ADR-005](../adr/ADR-005.md). Auth Service vẫn kiểm tra trạng thái tài khoản, ownership và quyền RBAC tại resource boundary; không coi header do client tự gửi là đáng tin cậy nếu request không đi qua mạng nội bộ được kiểm soát.

### 1.2. Ranh giới Trách nhiệm (Responsibilities & Boundary) {#overview-boundary}

#### Thuộc trách nhiệm của dịch vụ (In-Scope Domain)

* Tạo tài khoản mới với role mặc định `ROLE_STUDENT`, lưu mật khẩu BCrypt và trạng thái `PENDING_VERIFICATION`.
* Xác thực email/mật khẩu, phát hành Access Token 15 phút và Refresh Token 7 ngày.
* Lưu hash của Refresh Token, thực hiện token rotation, phát hiện reuse và vô hiệu hóa token family.
* Đưa `jti` của Access/Refresh Token vào Redis Blacklist khi logout, khóa tài khoản, đổi mật khẩu hoặc thu hồi quyền.
* Quản lý `users`, `roles`, `user_roles`, `user_profiles`, password reset và các phiên refresh.
* Quản lý thay đổi role/trạng thái tài khoản của Admin và ghi mọi thay đổi nhạy cảm vào `audit_logs`.
* Phát hành `USER_REGISTERED` và `PASSWORD_RESET_REQUESTED` bằng Transactional Outbox theo [ADR-001](../adr/ADR-001.md) và [ADR-002](../adr/ADR-002.md).
* Cung cấp `GET /internal/users/metrics` làm nguồn số liệu người dùng cho BFF Admin Dashboard.

#### Không thuộc trách nhiệm (Out-of-Scope / Hand-off)

* Không phải API Gateway và không chịu trách nhiệm định tuyến, rate limiting hoặc xác thực chữ ký JWT ở edge.
* Không tổng hợp dữ liệu khóa học, ghi danh hoặc tiến độ. BFF tại Gateway/Admin Backend gọi song song Auth, Course và Enrollment theo [ADR-004](../adr/ADR-004.md).
* Không phải service health-monitoring thứ bảy. `GET /api/v1/admin/health-overview` là hợp đồng BFF gọi `/actuator/health` của sáu service và RabbitMQ.
* Không gửi email trực tiếp. Notification Service tiêu thụ các event Auth và thực hiện gửi email.
* Không lưu nội dung hồ sơ nhị phân qua backend. Avatar dùng pre-signed URL với MinIO nếu tính năng upload được bật.

### 1.3. Công nghệ & Ánh xạ Cổng Dịch vụ (Tech Stack & Port Mapping) {#overview-techstack}

* **Runtime:** Java 25 LTS, Spring Boot 4.x, Spring Security, Spring Data JPA, Spring Validation.
* **Database:** PostgreSQL 16, database `auth_db`, container `postgres_auth:5432`.
* **Cache/security state:** Redis 7.x, Lettuce, standalone/cluster tùy môi trường.
* **Message broker:** RabbitMQ 3.13+, virtual host `/lms`, topic exchange `lms.events`.
* **Container port:** `8081`, chỉ expose trong `lms-app-net`; không mở trực tiếp ra Internet.
* **Mạng:** `lms-app-net` cho Gateway/internal calls và `lms-data-net` cho PostgreSQL.
* **JWT:** RS256 được ưu tiên để Gateway chỉ cần public key; HS256 chỉ dùng khi secret được quản lý tập trung theo môi trường. Claims tối thiểu: `sub`, `jti`, `roles`, `iat`, `exp`, `iss`, `aud`.
* **Observability:** `GET /actuator/health`, `GET /actuator/prometheus` theo [ADR-004](../adr/ADR-004.md); structured JSON logs có `correlationId`.

---

## 2. Bản đồ Use Cases & Luồng Nghiệp vụ (Use Cases Mapping) {#section-2-usecases}

Theo bảng phân công trách nhiệm tại [DES-001 §8.3 (Service Inventory Traceability Matrix)](../DES-001.md#L1671) và tài liệu yêu cầu [02_SRS.md](../../requirements/02_SRS.md), **Auth & Identity Service** sở hữu trực tiếp các Use Cases định danh, phân quyền và quản trị; đồng thời cung cấp dữ liệu phối hợp cho `UC-ADM-07` và `UC-ADM-08` mà không làm thay đổi ranh giới service.

### 2.1. Nhóm Use Cases Chủ trì Trực tiếp (Primary Owner) {#usecases-primary}

| Mã Use Case | Tên Use Case | Vai trò | Mức độ | Trọng tâm xử lý kỹ thuật |
| :--- | :--- | :--- | :---: | :--- |
| `UC-GUEST-03` | Đăng ký tài khoản mới | Guest | Trung bình | Validate email/mật khẩu, role mặc định `ROLE_STUDENT`, BCrypt, trạng thái chờ kích hoạt, outbox `USER_REGISTERED`. |
| `UC-GUEST-04` | Yêu cầu khôi phục mật khẩu | Guest | Cao | Không làm lộ email tồn tại, reset token/OTP hash, TTL, một lần sử dụng, outbox `PASSWORD_RESET_REQUESTED`. |
| `UC-COM-01` | Đăng nhập hệ thống | Student/Instructor/Admin | Cao | BCrypt verify, kiểm tra `UserStatus`, lấy role, cấp Access/Refresh Token và tạo token family. |
| `UC-COM-02` | Gia hạn phiên làm việc | Đã đăng nhập | Cao | Kiểm tra refresh hash/TTL/blacklist, rotation nguyên tử, reuse detection và family revocation. |
| `UC-COM-03` | Đăng xuất khỏi hệ thống | Đã đăng nhập | Trung bình | Revoke session, blacklist `jti` với TTL còn lại, idempotent khi token đã hết hạn. |
| `UC-COM-04` | Quản lý hồ sơ cá nhân | Đã đăng nhập | Thấp | Ownership check trên `users.user_id`, cập nhật profile và avatar reference. |
| `UC-COM-05` | Đổi mật khẩu tài khoản | Đã đăng nhập | Cao | Verify mật khẩu cũ, BCrypt mật khẩu mới, revoke toàn bộ phiên cũ và blacklist quyền hiện hành. |
| `UC-ADM-05` | Quản trị người dùng & phân quyền | Admin | Cao | Tìm kiếm, khóa/mở khóa, gán role hợp lệ, revoke token khi thay đổi nhạy cảm, audit bắt buộc. |
| `UC-ADM-06` | Tra cứu nhật ký kiểm toán | Admin | Trung bình | Lọc/phân trang `audit_logs`, che dữ liệu nhạy cảm, chỉ đọc và không cho sửa/xóa. |

### 2.2. Nhóm Use Cases Phối hợp & Cung cấp Dữ liệu (Collaborator) {#usecases-collaborator}

| Mã Use Case | Tên Use Case | Primary Service | Vai trò Actor | Độ phức tạp | Trọng tâm phối hợp kỹ thuật của Auth Service |
| :--- | :--- | :--- | :--- | :---: | :--- |
| `UC-ADM-07` | Dashboard báo cáo toàn sàn | Gateway / Admin BFF | Admin | Trung bình | Cung cấp `GET /internal/users/metrics`; BFF tổng hợp song song cùng Course/Enrollment theo ADR-004. |
| `UC-ADM-08` | Giám sát sức khỏe microservices | Gateway / Admin Portal | Admin | Trung bình | Cung cấp health signal của Auth qua `/actuator/health`; BFF tổng hợp trạng thái sáu service và RabbitMQ. |

### 2.3. Luồng đăng ký và kích hoạt

1. Client gửi `POST /api/v1/auth/register`; Gateway cho phép Public và áp dụng rate limit.
2. Auth chuẩn hóa email, validate mật khẩu, kiểm tra unique trong transaction và tạo `users`, `user_profiles`, `roles/user_roles`.
3. Auth ghi envelope `USER_REGISTERED` vào `outbox_events` cùng transaction; không gọi Notification đồng bộ.
4. Outbox Publisher gửi event sau commit; Notification gửi email kích hoạt/chào mừng.
5. Tài khoản ở `PENDING_VERIFICATION` cho tới khi activation flow được thực hiện; login bị từ chối trong trạng thái này.

### 2.4. Luồng đăng nhập, refresh và logout

* **Login:** tìm user theo email, dùng BCrypt, kiểm tra `ACTIVE`, lấy role, tạo token family và lưu hash Refresh Token.
* **Refresh:** hash token nhận được, khóa bản ghi hiện tại hoặc dùng optimistic version, đánh dấu token cũ `ROTATED`, tạo token mới cùng family. Nếu token cũ đã `ROTATED` được dùng lại, revoke toàn bộ family và blacklist các `jti` còn hiệu lực.
* **Logout:** revoke session hiện tại hoặc toàn bộ session theo `allSessions`; blacklist Access Token và Refresh Token nếu có `jti`. Thao tác lặp lại trả `204`.

### 2.5. Luồng Tuần tự Nghiệp vụ Trọng yếu (Sequence Diagrams) {#sequence-diagrams}

Các sequence diagram dưới đây thống nhất với cách trình bày của `DES-SRV-06`: thể hiện actor, Gateway, Auth Service, các thành phần lưu trữ và luồng bất đồng bộ qua RabbitMQ. Auth không gửi email trực tiếp; các event `USER_REGISTERED` và `PASSWORD_RESET_REQUESTED` được Notification Service tiêu thụ.

#### 2.5.1. Luồng Đăng ký Tài khoản & Phát sự kiện `USER_REGISTERED` {#seq-register}

```mermaid
sequenceDiagram
  autonumber
  actor U as Guest Client
  participant GW as API Gateway (:8080)
  participant AUTH as Auth Service (:8081)
  participant DB as PostgreSQL (auth_db)
  participant MQ as RabbitMQ Topic Exchange (lms.events)
  participant NOTIF as Notification Service (:8086)

  U->>GW: POST /api/v1/auth/register
  GW->>GW: Apply rate limit and validate public request
  GW->>AUTH: Forward registration request with correlationId
  AUTH->>AUTH: Normalize email and validate password policy
  AUTH->>DB: SELECT users WHERE email = :email
  alt Email đã tồn tại
    DB-->>AUTH: Existing user
    AUTH-->>GW: 409 EMAIL_ALREADY_REGISTERED
    GW-->>U: 409 Problem Details
  else Email hợp lệ
    DB-->>AUTH: No user found
    critical Commit user and event atomically
      AUTH->>DB: INSERT users with PENDING_VERIFICATION
      AUTH->>DB: INSERT user_profiles and default ROLE_STUDENT
      AUTH->>DB: INSERT outbox_events USER_REGISTERED
    end
    AUTH-->>GW: 201 REGISTRATION_ACCEPTED
    GW-->>U: 201 userId and pending status
    Note over DB,MQ: Outbox Publisher runs after transaction commit
    DB->>MQ: Publish USER_REGISTERED event
    MQ->>NOTIF: Deliver event for welcome or activation email
  end
```

#### 2.5.2. Luồng Đăng nhập & Cấp Access/Refresh Token {#seq-login}

```mermaid
sequenceDiagram
  autonumber
  actor U as User Client
  participant GW as API Gateway (:8080)
  participant AUTH as Auth Service (:8081)
  participant DB as PostgreSQL (auth_db)
  participant REDIS as Redis Token State

  U->>GW: POST /api/v1/auth/login
  GW->>AUTH: Forward email and password
  AUTH->>DB: SELECT user and roles WHERE email = :email
  alt Credentials invalid or account not ACTIVE
    DB-->>AUTH: User missing or inactive
    AUTH->>DB: INSERT audit_logs LOGIN_FAILED
    AUTH-->>GW: 401 INVALID_CREDENTIALS
    GW-->>U: 401 Problem Details
  else Credentials valid
    DB-->>AUTH: User, password_hash and roles
    AUTH->>AUTH: Verify BCrypt password
    AUTH->>AUTH: Create JWT pair and token family
    AUTH->>DB: INSERT refresh_tokens with hashed token
    AUTH->>DB: UPDATE users.last_login_at
    AUTH->>DB: INSERT audit_logs LOGIN_SUCCEEDED
    AUTH-->>GW: 200 Access Token and Refresh Token
    GW-->>U: 200 Token response
  end

  U->>GW: POST /api/v1/auth/refresh-token
  GW->>AUTH: Forward opaque Refresh Token
  AUTH->>DB: SELECT refresh_tokens WHERE token_hash = :hash
  alt Token active and not expired
    AUTH->>DB: Mark old token ROTATED and insert replacement
    AUTH-->>GW: 200 Rotated token pair
    GW-->>U: 200 New Access and Refresh Token
  else Token already rotated or revoked
    AUTH->>DB: Revoke token family
    AUTH->>REDIS: Blacklist active JTIs in family
    AUTH-->>GW: 401 REFRESH_TOKEN_REUSE_DETECTED
    GW-->>U: 401 Re-authentication required
  end
```

#### 2.5.3. Luồng Yêu cầu Khôi phục Mật khẩu & Đặt lại Mật khẩu {#seq-password-reset}

```mermaid
sequenceDiagram
  autonumber
  actor U as Guest Client
  participant GW as API Gateway (:8080)
  participant AUTH as Auth Service (:8081)
  participant DB as PostgreSQL (auth_db)
  participant MQ as RabbitMQ Topic Exchange (lms.events)
  participant NOTIF as Notification Service (:8086)

  U->>GW: POST /api/v1/auth/password-reset/request
  GW->>AUTH: Forward email request
  AUTH->>DB: SELECT user WHERE email = :email
  alt Email tồn tại
    AUTH->>AUTH: Generate reset token and store only its hash
    critical Commit reset request and event atomically
      AUTH->>DB: Revoke previous active password_resets
      AUTH->>DB: INSERT password_resets with 15-minute TTL
      AUTH->>DB: INSERT outbox_events PASSWORD_RESET_REQUESTED
    end
    DB->>MQ: Publish PASSWORD_RESET_REQUESTED after commit
    MQ->>NOTIF: Deliver event for reset email
  else Email không tồn tại
    AUTH->>DB: No data mutation and no event
  end
  AUTH-->>GW: 202 RESET_REQUEST_ACCEPTED
  GW-->>U: 202 Same response for both cases

  U->>GW: POST /api/v1/auth/password-reset/confirm
  GW->>AUTH: Forward reset token and new password
  AUTH->>DB: SELECT active password_reset by token hash
  alt Token valid and not expired
    critical Commit password change
      AUTH->>DB: UPDATE users.password_hash
      AUTH->>DB: Mark password_reset USED
      AUTH->>DB: Revoke all refresh_tokens for user
      AUTH->>DB: INSERT audit_logs PASSWORD_RESET_COMPLETED
    end
    AUTH-->>GW: 204 Password reset completed
    GW-->>U: 204 No Content
  else Token invalid, expired or already used
    AUTH-->>GW: 400 INVALID_RESET_TOKEN
    GW-->>U: 400 Problem Details
  end
```

#### 2.5.4. Luồng Admin Khóa User và Thu hồi Phiên {#seq-admin-lock}

```mermaid
sequenceDiagram
  autonumber
  actor A as Admin Client
  participant GW as API Gateway (:8080)
  participant AUTH as Auth Service (:8081)
  participant DB as PostgreSQL (auth_db)
  participant REDIS as Redis Token State

  A->>GW: PATCH /api/v1/admin/users/{userId}/status
  GW->>GW: Verify JWT and require ROLE_ADMIN
  GW->>AUTH: Forward request with verified admin identity
  AUTH->>DB: SELECT target user and current status
  alt Target user exists and policy allows change
    critical Commit account lock
      AUTH->>DB: UPDATE users SET status = LOCKED
      AUTH->>DB: UPDATE refresh_tokens SET status = REVOKED
      AUTH->>DB: INSERT audit_logs USER_LOCKED
    end
    AUTH->>REDIS: Blacklist active token JTIs for target user
    AUTH-->>GW: 200 Updated user status
    GW-->>A: 200 User locked
  else Target missing or operation forbidden
    AUTH-->>GW: 404 or 403 Problem Details
    GW-->>A: Error response
  end
```

---

### 2.6. Data Flow & Table Interaction {#data-flow}

Phần này mô tả thứ tự xử lý ở cấp bảng dữ liệu. Các bảng không tự gọi nhau; `Auth Service` thực hiện các lệnh đọc/ghi trong một transaction PostgreSQL. Khóa `user_id`, `role_id`, `family_id` và `aggregate_id` được dùng để liên kết dữ liệu ở tầng ứng dụng theo ranh giới `auth_db`.

#### 2.6.0. Auth Data Flow tổng quát

```mermaid
flowchart TD
  acClient["Client"] -->|"HTTP"| acGateway["API Gateway"]
  acGateway -->|"request"| acAuth["Auth Service"]
  acAuth -->|"read account"| acUsers[("USERS")]
  acUsers -->|"user_id"| acRoles[("USER_ROLES")]
  acRoles -->|"role_id"| acRoleCatalog[("ROLES")]
  acAuth -->|"profile"| acProfile[("USER_PROFILES")]
  acAuth -->|"session"| acRefresh[("REFRESH_TOKENS")]
  acAuth -->|"audit"| acAudit[("AUDIT_LOGS")]
  acAuth -->|"event"| acOutbox[("OUTBOX_EVENTS")]
  acOutbox -->|"after commit"| acPublisher["Outbox Publisher"]
  acPublisher -->|"publish"| acRabbit["RabbitMQ"]
  acAuth -->|"response"| acOutput["Token or API response"]
```

Luồng chính: Gateway gọi Auth, Auth đọc `USERS` và quyền, ghi các bảng nghiệp vụ liên quan, rồi trả output. Chỉ `OUTBOX_EVENTS` được Publisher đọc sau `COMMIT` để phát event sang RabbitMQ.

<details>
<summary>Chi tiết phân rã bảng Auth</summary>

#### 2.6.1. Luồng Register: tạo User và Outbox Event

```mermaid
flowchart TD
    arClient["Client"] -->|"POST register"| arGateway["API Gateway"]
    arGateway -->|"forward request"| arAuth["Auth Service"]
    arAuth -->|"SELECT by normalized email"| arUsersRead[("users read")]
    arUsersRead -->|"email available"| arRolesRead[("roles read ROLE_STUDENT")]
    arRolesRead -->|"role_id"| arUsersWrite[("users INSERT PENDING_VERIFICATION")]
    arUsersWrite -->|"users.id"| arProfile[("user_profiles INSERT")]
    arProfile -->|"user_id"| arUserRoles[("user_roles INSERT")]
    arUserRoles -->|"user_id and role_id"| arOutbox[("outbox_events INSERT PENDING")]
    arOutbox -->|"COMMIT transaction"| arPublisher["Outbox Publisher"]
    arPublisher -->|"SELECT PENDING then publish"| arRabbit["RabbitMQ USER_REGISTERED"]
    arAuth -->|"201 accepted"| arOutput["Registration output"]
```

| Thứ tự | Bảng/thành phần | Operation | Khóa/liên kết | Kết quả trung gian |
| :---: | :--- | :--- | :--- | :--- |
| 1 | `users` | `SELECT` | `email` | Xác định email đã tồn tại hay chưa. |
| 2 | `roles` | `SELECT` | `code = ROLE_STUDENT` | Lấy `role_id` mặc định. |
| 3 | `users` | `INSERT` | Sinh `users.id` | Tạo tài khoản ở trạng thái `PENDING_VERIFICATION`. |
| 4 | `user_profiles` | `INSERT` | `user_profiles.user_id = users.id` | Tạo profile rỗng hoặc giá trị từ request. |
| 5 | `user_roles` | `INSERT` | `user_id + role_id` | Gán role Student. |
| 6 | `outbox_events` | `INSERT` | `aggregate_id = users.id` | Lưu event ở trạng thái `PENDING`. |
| 7 | Outbox Publisher | `SELECT` rồi `PUBLISH` | `status IN (PENDING, FAILED)` | RabbitMQ nhận event sau khi transaction commit. |

Nếu bất kỳ bước 3–6 lỗi, toàn bộ transaction rollback; không có user không đầy đủ và không có event mồ côi.

#### 2.6.2. Luồng Login: đọc User/Roles và tạo Session

```mermaid
flowchart TD
    alClient["Client"] -->|"POST login"| alGateway["API Gateway"]
    alGateway -->|"forward credentials"| alAuth["Auth Service"]
    alAuth -->|"SELECT email password status"| alUsers[("users")]
    alUsers -->|"user_id"| alUserRoles[("user_roles")]
    alUserRoles -->|"role_id"| alRoles[("roles")]
    alRoles -->|"roles"| alVerify["BCrypt verification"]
    alVerify -->|"valid credentials"| alRefresh[("refresh_tokens INSERT")]
    alRefresh -->|"user_id and family_id"| alUpdate[("users UPDATE last_login_at")]
    alUpdate -->|"success"| alAudit[("audit_logs INSERT LOGIN_SUCCEEDED")]
    alVerify -->|"invalid credentials"| alFailedAudit[("audit_logs INSERT LOGIN_FAILED")]
    alAudit -->|"create claims"| alOutput["Access Token and Refresh Token"]
```

| Nhánh | Bảng/Storage | Operation | Liên kết | Output |
| :--- | :--- | :--- | :--- | :--- |
| Xác thực | `users` | `SELECT` | `email` | User và trạng thái tài khoản. |
| Phân quyền | `user_roles` → `roles` | `SELECT` | `user_roles.user_id`, `role_id` | Danh sách claims `roles`. |
| Thành công | `refresh_tokens` | `INSERT` | `user_id`, `family_id` | Refresh session được lưu dưới dạng hash. |
| Thành công | `users` | `UPDATE` | `users.id` | Cập nhật `last_login_at`. |
| Thành công/thất bại | `audit_logs` | `INSERT` | `actor_user_id = users.id` nếu xác định được | Audit login. |
| Kết quả | JWT service | `CREATE` | `sub = users.id`, roles từ bước trước | Access Token và Refresh Token trả về client. |

#### 2.6.3. Luồng Refresh Token và Reuse Detection

```mermaid
flowchart TD
    atInput["Refresh Token"] -->|"hash token"| atLookup[("refresh_tokens SELECT by token_hash")]
    atLookup -->|"check status expiry family"| atDecision{"Token valid"}
    atDecision -->|"yes"| atRotate[("refresh_tokens UPDATE ROTATED")]
    atRotate -->|"same family_id"| atInsert[("refresh_tokens INSERT replacement")]
    atInsert -->|"new token pair"| atSuccess["Refresh output 200"]
    atDecision -->|"no reuse detected"| atRevoke[("refresh_tokens UPDATE family REVOKED")]
    atRevoke -->|"active JTI values"| atRedis[("Redis blacklist")]
    atRedis -->|"security failure"| atFailure["401 reuse detected"]
```

`refresh_tokens.user_id` liên kết logic tới `users.id`; `replaced_by_id` liên kết logic tới token kế tiếp. Việc rotation cũ và tạo token mới phải nằm trong cùng transaction, có khóa hoặc optimistic locking để xử lý hai request đồng thời.

#### 2.6.4. Luồng Password Reset

| Giai đoạn | Thứ tự xử lý | Liên kết | Output |
| :--- | :--- | :--- | :--- |
| Request | `users SELECT` theo email | `password_resets.user_id = users.id` | Không làm lộ email tồn tại. |
| Tạo reset | Revoke reset active cũ → `password_resets INSERT` | Lưu `token_hash`, không lưu token rõ | Tạo reset request có TTL. |
| Phát event | `outbox_events INSERT` | `aggregate_id = users.id` | Notification nhận event sau commit. |
| Confirm | `password_resets SELECT` theo hash và trạng thái active | Xác nhận `user_id` | Reset token hợp lệ hoặc lỗi. |
| Hoàn tất | `users UPDATE password_hash` → `password_resets UPDATE USED` → revoke `refresh_tokens` | Cùng `user_id` | `204 No Content`. |

#### 2.6.5. Luồng Admin Lock User

```mermaid
flowchart TD
    akAdmin["Admin request"] -->|"verify ROLE_ADMIN"| akGateway["API Gateway"]
    akGateway -->|"forward verified identity"| akAuth["Auth Service"]
    akAuth -->|"SELECT target user"| akRead[("users")]
    akRead -->|"target exists"| akLock[("users UPDATE status LOCKED")]
    akLock -->|"target user_id"| akSessions[("refresh_tokens UPDATE REVOKED")]
    akSessions -->|"actor and target ids"| akAudit[("audit_logs INSERT USER_LOCKED")]
    akAudit -->|"active JTI values"| akRedis[("Redis blacklist")]
    akRedis -->|"status result"| akOutput["User locked output"]
```

`audit_logs.actor_user_id` là Admin thực hiện, còn `audit_logs.target_user_id` là user bị khóa. Hai cột này là logical references để audit vẫn tồn tại khi user bị xóa hoặc archive.

</details>

---

## 3. Thiết kế Cơ sở Dữ liệu Cấp Dịch vụ (Database Design) {#section-3-database}

Database-per-service: `auth_db` không tạo Foreign Key vật lý tới database khác. `user_id` trong các service khác là logical reference tới `users.id`.

### 3.1. Sơ đồ Thực thể Quan hệ (Mermaid ERD) {#database-erd}

```mermaid
erDiagram
    USERS ||--o| USER_PROFILES : owns
    USERS ||--o{ USER_ROLES : has
    ROLES ||--o{ USER_ROLES : grants
    USERS ||--o{ REFRESH_TOKENS : creates
    USERS ||--o{ PASSWORD_RESETS : requests
    USERS ||--o{ AUDIT_LOGS : performs

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar status
        timestamptz email_verified_at
        timestamptz last_login_at
        timestamptz created_at
        timestamptz updated_at
    }
    ROLES {
        uuid id PK
        varchar code UK
        varchar name
        timestamptz created_at
    }
    USER_ROLES {
        uuid user_id PK,FK
        uuid role_id PK,FK
        uuid granted_by
        timestamptz granted_at
    }
    USER_PROFILES {
        uuid user_id PK,FK
        varchar full_name
        varchar avatar_object_key
        varchar phone_number
        text bio
        timestamptz created_at
        timestamptz updated_at
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        uuid family_id
        varchar token_hash UK
        varchar status
        timestamptz expires_at
        timestamptz rotated_at
        timestamptz revoked_at
    }
    PASSWORD_RESETS {
        uuid id PK
        uuid user_id FK
        varchar token_hash UK
        varchar status
        timestamptz expires_at
        timestamptz used_at
        timestamptz created_at
    }
    AUDIT_LOGS {
        uuid id PK
        uuid actor_user_id
        uuid target_user_id
        varchar action
        varchar resource_type
        varchar resource_id
        jsonb metadata
        varchar ip_address
        timestamptz created_at
    }
    OUTBOX_EVENTS {
        uuid id PK
        varchar aggregate_type
        uuid aggregate_id
        varchar event_type
        jsonb payload
        varchar status
        integer retry_count
        timestamptz created_at
        timestamptz processed_at
    }
```

> ERD chỉ biểu diễn quan hệ nội bộ `auth_db`. `actor_user_id`, `target_user_id`, `granted_by` và `aggregate_id` không tạo FK vòng hoặc FK liên database.

### 3.2. Đặc tả Chi tiết Các Bảng Dữ liệu (Schema Tables) {#database-tables}

#### 3.2.1. Bảng `users`

* **Mô tả:** Tài khoản định danh và trạng thái truy cập.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | Định danh user. |
| `email` | `CITEXT` | No | UK | — | Email chuẩn hóa lowercase, duy nhất. |
| `password_hash` | `VARCHAR(255)` | No | — | — | BCrypt; không lưu mật khẩu rõ. |
| `status` | `VARCHAR(30)` | No | — | `PENDING_VERIFICATION` | `ACTIVE`, `LOCKED`, `PENDING_VERIFICATION`. |
| `email_verified_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Thời điểm kích hoạt email. |
| `last_login_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Cập nhật sau login thành công. |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Audit thời gian. |

#### 3.2.2. Bảng `roles`

* **Mô tả:** Danh mục RBAC chuẩn, seed cố định khi khởi tạo database.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | Định danh role. |
| `code` | `VARCHAR(40)` | No | UK | — | Chỉ nhận `ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`. |
| `name` | `VARCHAR(100)` | No | — | — | Tên hiển thị nội bộ. |
| `created_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm tạo. |

#### 3.2.3. Bảng `user_roles`

* **Mô tả:** Quan hệ nhiều-nhiều giữa user và role.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `user_id` | `UUID` | No | PK/FK nội bộ | — | User sở hữu role. |
| `role_id` | `UUID` | No | PK/FK nội bộ | — | Role được cấp. |
| `granted_by` | `UUID` | Yes | — | `NULL` | Admin thực hiện; không FK vật lý để tránh self-cycle. |
| `granted_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Thời điểm cấp quyền. |

#### 3.2.4. Bảng `user_profiles`

* **Mô tả:** Dữ liệu hồ sơ hiển thị, tách khỏi credential và trạng thái tài khoản.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `user_id` | `UUID` | No | PK/FK nội bộ | — | Mỗi user có tối đa một profile. |
| `full_name` | `VARCHAR(150)` | No | — | — | Họ tên hiển thị, trim khoảng trắng. |
| `avatar_object_key` | `VARCHAR(500)` | Yes | — | `NULL` | Key MinIO hoặc tên file cục bộ, không lưu URL hết hạn. |
| `phone_number` | `VARCHAR(20)` | Yes | — | `NULL` | Số điện thoại liên hệ người dùng. |
| `bio` | `VARCHAR(500)` | Yes | — | `NULL` | Tiểu sử ngắn. |
| `created_at`, `updated_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Audit thời gian. |

#### 3.2.5. Bảng `refresh_tokens`

* **Mô tả:** Phiên refresh dạng opaque token đã được hash; Access Token không lưu trong DB.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | Định danh token record. |
| `user_id` | `UUID` | No | — | — | Logical reference tới `users.id`. |
| `family_id` | `UUID` | No | — | — | Nhóm token cho reuse detection. |
| `token_hash` | `VARCHAR(128)` | No | UK | — | HMAC/SHA-256 của Refresh Token. |
| `status` | `VARCHAR(20)` | No | — | `ACTIVE` | `ACTIVE`, `ROTATED`, `REVOKED`, `EXPIRED`. |
| `issued_at`, `expires_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` / — | TTL chuẩn 7 ngày. |
| `rotated_at`, `revoked_at` | `TIMESTAMPTZ` | Yes | — | `NULL` | Mốc chuyển trạng thái. |
| `replaced_by_id` | `UUID` | Yes | — | `NULL` | Logical link tới token mới. |

#### 3.2.6. Bảng `password_resets`

* **Mô tả:** Yêu cầu OTP/reset token một lần cho `UC-GUEST-04`.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | Định danh yêu cầu. |
| `user_id` | `UUID` | No | — | — | Logical reference tới user. |
| `token_hash` | `VARCHAR(128)` | No | UK | — | Hash OTP/reset token, không lưu token rõ. |
| `status` | `VARCHAR(20)` | No | — | `ACTIVE` | `ACTIVE`, `USED`, `EXPIRED`, `REVOKED`. |
| `expires_at` | `TIMESTAMPTZ` | No | — | — | TTL đề xuất 15 phút. |
| `used_at`, `created_at` | `TIMESTAMPTZ` | Yes/No | — | `NULL` / `CURRENT_TIMESTAMP` | Một lần sử dụng và audit. |

#### 3.2.7. Bảng `audit_logs`

* **Mô tả:** Nhật ký append-only cho thao tác xác thực nhạy cảm và Admin.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | Định danh log. |
| `actor_user_id` | `UUID` | Yes | — | `NULL` | User thực hiện; null với Guest/system. |
| `target_user_id` | `UUID` | Yes | — | `NULL` | User bị tác động. |
| `action` | `VARCHAR(80)` | No | — | — | Ví dụ `USER_LOCKED`, `ROLE_GRANTED`, `LOGIN_FAILED`. |
| `resource_type`, `resource_id` | `VARCHAR(50)` | Yes | — | `NULL` | Đối tượng thao tác. |
| `metadata` | `JSONB` | No | — | `'{}'` | Chỉ metadata đã redact, không password/token rõ. |
| `ip_address`, `user_agent` | `INET`, `VARCHAR(500)` | Yes | — | `NULL` | Dữ liệu truy vết. |
| `created_at` | `TIMESTAMPTZ` | No | — | `CURRENT_TIMESTAMP` | Append-only, không update/delete qua API. |

#### 3.2.8. Bảng `outbox_events`

* **Mô tả:** Transactional Outbox cho `USER_REGISTERED` và `PASSWORD_RESET_REQUESTED`.

| Cột | Kiểu PostgreSQL | Nullable | Khóa | Mặc định | Ý nghĩa & ràng buộc |
| :--- | :--- | :---: | :---: | :--- | :--- |
| `id` | `UUID` | No | PK | `gen_random_uuid()` | `eventId` bất biến. |
| `aggregate_type`, `event_type` | `VARCHAR(80)`, `VARCHAR(100)` | No | — | — | Ví dụ `User`, `USER_REGISTERED`. |
| `aggregate_id` | `UUID` | No | — | — | ID user liên quan. |
| `payload` | `JSONB` | No | — | — | Toàn bộ envelope 7 trường ADR-001. |
| `status` | `VARCHAR(20)` | No | — | `PENDING` | `PENDING`, `PROCESSING`, `SENT`, `FAILED`. |
| `retry_count` | `INTEGER` | No | — | `0` | Retry có backoff. |
| `last_error` | `TEXT` | Yes | — | `NULL` | Lỗi publish gần nhất. |
| `created_at`, `processed_at` | `TIMESTAMPTZ` | No/Yes | — | `CURRENT_TIMESTAMP` / `NULL` | Audit publish. |

### 3.3. Chiến lược Chỉ mục (Indexing Strategy) {#database-indexes}

* `uq_users_email`: unique index trên `users(email)`; email phải được normalize trước khi query.
* `idx_users_status_created`: `(status, created_at DESC)` cho metrics và Admin list.
* `idx_user_roles_role_user`: `(role_id, user_id)` cho đếm theo role và RBAC lookup.
* `idx_refresh_tokens_user_status`: `(user_id, status)`; `idx_refresh_tokens_family` trên `family_id`.
* `idx_refresh_tokens_expires`: `(expires_at)` cho cleanup job; `idx_password_resets_active` trên `(user_id, status, expires_at)`.
* `idx_audit_logs_created`: `(created_at DESC)`; composite `(actor_user_id, created_at DESC)`, `(action, created_at DESC)`, `(target_user_id, created_at DESC)`.
* `idx_outbox_pending`: partial index trên `(created_at)` với `WHERE status IN ('PENDING', 'FAILED')`.
* Partition `audit_logs` theo tháng chỉ khi quy mô thực tế vượt ngưỡng vận hành; không bắt buộc ở bản triển khai đầu tiên.

---

## 4. Quy tắc Nghiệp vụ & Bất biến Miền (Business Invariants) {#section-4-invariants}

### 4.1. Danh mục Quy tắc Nghiệp vụ Trọng yếu {#business-rules}

* **`BR-AUTH-01` Token lifetime & revocation:** Access Token sống 15 phút, Refresh Token sống 7 ngày. Logout, khóa tài khoản, đổi mật khẩu hoặc thu hồi quyền phải vô hiệu hóa phiên liên quan và blacklist token còn hiệu lực.
* **`BR-AUTH-02` Default role:** Đăng ký công khai luôn tạo đúng `ROLE_STUDENT`; không nhận role từ request Guest.
* **`BR-AUTH-03` Password protection:** Mật khẩu phải được BCrypt hash; không ghi password, reset token rõ, JWT hoặc Refresh Token rõ vào log, DB, event payload hay audit metadata.
* **`BR-AUTH-04` Email privacy:** Register/reset không làm lộ email đã tồn tại; reset request trả cùng một thông báo và status cho email có/không có tài khoản.
* **`BR-AUTH-05` Refresh rotation:** Mỗi Refresh Token chỉ dùng một lần. Token đã `ROTATED` mà được dùng lại là dấu hiệu reuse; revoke toàn bộ `family_id`, blacklist các JTI còn sống và yêu cầu đăng nhập lại.
* **`BR-AUTH-06` Account state:** `PENDING_VERIFICATION` và `LOCKED` không được login/refresh. Mở khóa không tự động khôi phục các token đã revoke.
* **`BR-AUTH-07` RBAC:** Chỉ `ROLE_ADMIN` được quản trị user/role/audit. Không cho phép Admin tự hạ role cuối cùng của chính mình nếu hệ thống chỉ còn một Admin hoạt động.
* **`BR-AUTH-08` Ownership:** `/api/v1/users/me` lấy user ID từ verified identity context, không lấy từ body/path của client.
* **`BR-AUTH-09` Audit completeness:** Mọi login thành công/thất bại, logout, đổi mật khẩu, reset password, lock/unlock, grant/revoke role và thay đổi profile phải ghi `audit_logs` append-only.
* **`BR-AUTH-10` Outbox atomicity:** User/reset record và outbox event phải commit cùng transaction; publisher chỉ phát event ở trạng thái `PENDING`/`FAILED` sau commit.
* **`BR-AUTH-11` Metrics consistency:** Metrics là read-only, có `asOf` UTC và có thể trễ tối đa TTL cache của BFF; không làm thay đổi dữ liệu Auth.

### 4.2. Xử lý Tình huống Biên (Edge Cases) {#edge-cases}

* Double-click register: unique email và idempotency/rate limit trả lỗi nghiệp vụ ổn định, không tạo hai user.
* Hai refresh đồng thời: chỉ một request chuyển token sang `ROTATED`; request còn lại bị xem là reuse hoặc conflict và family bị bảo vệ.
* Logout sau khi token hết hạn: vẫn xóa/revoke session server-side nếu tìm thấy và trả `204` để client đạt trạng thái logged-out.
* Redis tạm thời không sẵn sàng: không bỏ qua revoke đối với thao tác bảo mật; trả `503` và ghi log. Gateway không được coi token đã revoke là hợp lệ chỉ vì Auth timeout.
* Email reset không tồn tại: trả response giống email tồn tại nhưng không tạo event.
* Admin khóa user: revoke mọi refresh session, blacklist các Access Token JTI đã đăng ký/đang còn TTL và cập nhật trạng thái trước khi trả thành công.

---

## 5. Hợp đồng RESTful API Chính (API Contracts) {#section-5-api}

### 5.1. Danh mục Public REST APIs (`/api/v1/**` và `/ping`) {#api-public-list}

| Method | URI | RBAC | Tóm tắt |
| :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/auth/register` | Public | Tạo tài khoản Student và phát `USER_REGISTERED`. |
| `POST` | `/api/v1/auth/login` | Public | Xác thực và cấp Access/Refresh Token. |
| `POST` | `/api/v1/auth/refresh-token` | Public với Refresh Token | Rotation, cấp cặp token mới. |
| `POST` | `/api/v1/auth/logout` | Authenticated | Revoke session và blacklist token. |
| `POST` | `/api/v1/auth/password-reset/request` | Public | Tạo yêu cầu reset và phát event nếu email tồn tại. |
| `POST` | `/api/v1/auth/verify-otp` | Public | Xác thực mã OTP 6 chữ số lưu trong Redis cho luồng khôi phục tài khoản. |
| `POST` | `/api/v1/auth/password-reset/confirm` | Public với reset token | Đặt mật khẩu mới, revoke phiên cũ. |
| `GET` | `/api/v1/users/me` | Authenticated | Đọc profile và roles của chính user. |
| `PATCH` | `/api/v1/users/me` | Authenticated | Cập nhật full name, bio, avatar reference. |
| `POST` | `/api/v1/users/me/change-password` | Authenticated | Đổi mật khẩu, revoke phiên cũ. |
| `GET` | `/api/v1/admin/users` | `ROLE_ADMIN` | Tìm kiếm/phân trang người dùng (`PageResponse`). |
| `GET` | `/api/v1/admin/users/{userId}` | `ROLE_ADMIN` | Xem chi tiết user đã redact. |
| `PATCH` | `/api/v1/admin/users/{userId}/status` | `ROLE_ADMIN` | Lock/unlock tài khoản, trả về User đã cập nhật. |
| `PUT` | `/api/v1/admin/users/{userId}/roles` | `ROLE_ADMIN` | Thay thế tập role hợp lệ, trả về User đã cập nhật. |
| `DELETE` | `/api/v1/admin/users/{userId}` | `ROLE_ADMIN` | Xóa tài khoản người dùng và ghi nhận kiểm toán `USER_DELETED`. |
| `GET` | `/api/v1/admin/audit-logs` | `ROLE_ADMIN` | Tra cứu audit log read-only (`PageResponse`). |
| `GET` | `/ping`, `/api/v1/ping` | Public | Kiểm tra trạng thái toàn diện dịch vụ (PostgreSQL, Redis, RabbitMQ). |
| `GET` | `/api/v1/ping/db`, `/redis`, `/rabbitmq` | Public | Kiểm tra riêng lẻ từng thành phần phụ thuộc. |

Headers authenticated: `Authorization: Bearer <ACCESS_TOKEN>`, `X-Correlation-Id` do Gateway tạo/forward. Service chỉ tin `X-User-Id`/`X-User-Roles` khi request đến từ Gateway hoặc mạng nội bộ được allowlist.

### 5.2. Danh mục Internal REST APIs (`/internal/**`) {#api-internal-list}

| Method | URI | Caller | Mục đích | Timeout/Fallback |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/internal/users/metrics` | Gateway/Admin BFF | Đếm user tổng, active, pending, locked, theo role và tăng trưởng. | 2s; BFF hiển thị `stale/unknown` khi lỗi, không tự dựng số 0. |
| `GET` | `/internal/users/{userId}` | Microservices nội bộ | Lấy thông tin user (profile, roles) qua OpenFeign call. | 1s; Circuit breaker fallback khi Auth timeout. |
| `POST` | `/internal/users/batch` | Course, Community, Enrollment | Truy vấn hàng loạt profile/roles theo danh sách `userIds` (tránh N+1 Feign calls). | 2s; Circuit breaker fallback danh sách rỗng / degraded. |
| `GET` | `/internal/users/by-email` | Notification, BFF | Tra cứu thông tin người dùng bằng email để gửi thông báo hoặc ánh xạ tài khoản. | 1s; Circuit breaker fallback khi Auth timeout. |
| `POST` | `/internal/users/validate` | Course, Enrollment | Thẩm định nhanh trạng thái ACTIVE và vai trò (vd: ROLE_INSTRUCTOR, ROLE_STUDENT). | 1s; Fail-Closed: từ chối giao dịch nếu không xác thực được. |
| `POST` | `/internal/auth/introspect` | API Gateway, Microservices | Thẩm định token JWT, kiểm tra hạn dùng, Token Version và Redis Blacklist (RFC 7662). | 1s; Trả `active: false` khi lỗi hoặc token bị thu hồi. |
| `GET` | `/actuator/health` | Gateway/Admin BFF | Health/readiness của Auth Service theo ADR-004. | 1s; component Auth đánh dấu `DOWN` hoặc `UNKNOWN`. |
| `GET` | `/actuator/prometheus` | Monitoring nội bộ | Metrics kỹ thuật. | Không expose qua Public Gateway. |

Internal endpoints không có `/api/v1` và bị chặn từ Internet. `GET /internal/users/metrics` chỉ trả dữ liệu aggregate, không trả email/password/profile.

### 5.3. Hợp đồng DTO tổng hợp của Gateway/BFF cho Admin Console {#api-bff-contracts}

Auth Service không sở hữu hai endpoint BFF dưới đây. Gateway/Admin Backend sở hữu route, gọi song song các nguồn theo [ADR-004](../adr/ADR-004.md), cache Redis TTL ngắn và trả DTO tổng hợp ổn định cho Admin UI.

#### `GET /api/v1/admin/dashboard/summary` (`UC-ADM-07`)

* **RBAC:** `ROLE_ADMIN`; query tùy chọn `from`, `to` theo ngày UTC, mặc định ngày hiện tại.
* **Nguồn:** Auth `/internal/users/metrics`, Course metrics, Enrollment metrics.
* **Cache:** key `admin:dashboard:summary:{from}:{to}`, TTL 30-60 giây; có thể dùng stale value khi một nguồn tạm lỗi.
* **Response 200:**

```json
{
  "data": {
    "period": { "from": "2026-09-16T00:00:00Z", "to": "2026-09-16T23:59:59Z" },
    "users": {
      "total": 1250,
      "active": 1180,
      "pendingVerification": 40,
      "locked": 30,
      "byRole": { "ROLE_STUDENT": 1100, "ROLE_INSTRUCTOR": 140, "ROLE_ADMIN": 10 },
      "newUsers": 18,
      "sourceAsOf": "2026-09-16T10:00:00Z"
    },
    "courses": { "published": 85, "sourceAsOf": "2026-09-16T10:00:01Z" },
    "enrollments": { "total": 4200, "completionRate": 62.5, "sourceAsOf": "2026-09-16T10:00:02Z" },
    "partial": false,
    "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f"
  }
}
```

`partial=true` khi một nguồn fallback; trường nguồn thiếu để `null` hoặc có trạng thái `UNAVAILABLE`, không quy đổi thành số 0.

#### `GET /api/v1/admin/health-overview` (`UC-ADM-08`)

* **RBAC:** `ROLE_ADMIN`; query không bắt buộc.
* **Nguồn:** BFF gọi `/actuator/health` của Auth, Course, Community, Enrollment, Assessment, Notification và RabbitMQ Management/health.
* **Response 200:**

```json
{
  "data": {
    "checkedAt": "2026-09-16T10:00:00Z",
    "overallStatus": "DEGRADED",
    "components": [
      { "name": "auth-service", "status": "UP", "latencyMs": 12, "checkedAt": "2026-09-16T10:00:00Z" },
      { "name": "rabbitmq", "status": "DOWN", "latencyMs": null, "checkedAt": "2026-09-16T10:00:00Z", "detailCode": "HEALTH_CHECK_TIMEOUT" }
    ],
    "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f"
  }
}
```

### 5.4. Đặc tả Chi tiết Endpoint Cốt lõi {#api-endpoint-details}

#### `POST /api/v1/auth/register`

* **Request DTO:** `{ "fullName": "Nguyen Van A", "email": "user@example.com", "password": "StrongPassword#1", "confirmPassword": "StrongPassword#1" }`.
* **Response:** `201 Created`, `{ "data": { "userId": "UUID", "status": "PENDING_VERIFICATION", "message": "REGISTRATION_ACCEPTED" } }`.
* Không trả token ngay khi tài khoản còn chờ kích hoạt. Event payload chứa `userId`, `email`, `fullName`, `defaultRole`, `activationRequired`, không chứa password.

#### `POST /api/v1/auth/login`

* **Request DTO:** `{ "email": "user@example.com", "password": "StrongPassword#1" }`.
* **Response 200:**

```json
{
  "data": {
    "accessToken": "<JWT>",
    "tokenType": "Bearer",
    "expiresIn": 900,
    "refreshToken": "<opaque-token>",
    "refreshExpiresIn": 604800,
    "user": { "id": "UUID", "fullName": "Nguyen Van A", "roles": ["ROLE_STUDENT"] }
  }
}
```

* Login sai email/password trả cùng `401 INVALID_CREDENTIALS`, không nói rõ trường nào sai; ghi audit nhưng không ghi credential.

#### `POST /api/v1/auth/refresh-token`

* **Request:** `{ "refreshToken": "<opaque-token>" }`.
* **Response 200:** cùng DTO token như login, với Refresh Token mới.
* Token cũ bị `ROTATED` trong cùng transaction; token reuse trả `401 REFRESH_TOKEN_REUSE_DETECTED` và revoke family.

#### `POST /api/v1/auth/logout`

* **Headers:** Access Token; body tùy chọn `{ "refreshToken": "<opaque-token>", "allSessions": false }`.
* **Response:** `204 No Content`. Với `allSessions=true`, revoke toàn bộ refresh tokens của user.
* Redis blacklist: `auth:blacklist:jti:{jti}` với value `revoked` và TTL bằng `max(1, exp-now)`. Refresh token hash được đánh dấu revoked trong PostgreSQL.

#### `GET/PATCH /api/v1/users/me`

* GET trả `{ id, email, status, fullName, bio, avatarUrl, roles, createdAt, updatedAt }`; `avatarUrl` nếu có là pre-signed GET URL ngắn hạn.
* PATCH chỉ nhận `fullName`, `bio`, `avatarObjectKey`; email/roles/status không được thay đổi ở endpoint này.
* Response `200 OK`, ghi audit `PROFILE_UPDATED` khi có thay đổi.

#### `POST /api/v1/users/me/change-password`

* **Request:** `{ "currentPassword": "...", "newPassword": "...", "confirmPassword": "..." }`.
* **Response:** `204 No Content`; revoke mọi session khác và blacklist token hiện hành theo chính sách `BR-AUTH-01`.

#### `GET/PATCH/PUT /api/v1/admin/users/**`

* List hỗ trợ `page` mặc định `0`, `size` mặc định `20`, tối đa `100`, `sort=createdAt,desc`, `q`, `status`, `role`.
* PATCH status: `{ "status": "LOCKED", "reason": "Security review" }`; lock có hiệu lực ngay và revoke sessions.
* PUT roles: `{ "roles": ["ROLE_INSTRUCTOR"] }`; chỉ nhận enum chuẩn, ghi `ROLES_REPLACED`, revoke token để claims cũ không kéo dài quyền.
* User response không trả `passwordHash`, token, reset hash hoặc secret.

#### `GET /api/v1/admin/audit-logs`

* Query: `actorUserId`, `targetUserId`, `action`, `from`, `to`, `page`, `size`, `sort=createdAt,desc`.
* Response `200 OK` dạng phân trang chuẩn `{ data: [...], pagination: { page, size, totalElements, totalPages, last } }`.
* Chỉ trả metadata đã redact; không cho `PUT`, `PATCH`, `DELETE` audit log.

#### `GET /internal/users/metrics`

* **Response 200:**

```json
{
  "data": {
    "total": 1250,
    "active": 1180,
    "pendingVerification": 40,
    "locked": 30,
    "byRole": { "ROLE_STUDENT": 1100, "ROLE_INSTRUCTOR": 140, "ROLE_ADMIN": 10 },
    "newUsers": 18,
    "period": { "from": "2026-09-16T00:00:00Z", "to": "2026-09-16T23:59:59Z" },
    "asOf": "2026-09-16T10:00:00Z"
  }
}
```

* Endpoint dùng query read-only và timeout 2 giây. Dữ liệu aggregate có thể cache tối đa 60 giây nhưng phải giữ `asOf`.

#### Response lỗi chung

Mọi lỗi `4xx/5xx` có `Content-Type: application/problem+json` và cấu trúc theo [ADR-009](../adr/ADR-009.md):

```json
{
  "type": "https://api.lms.com/errors/invalid-credentials",
  "title": "Authentication failed",
  "status": 401,
  "detail": "Thông tin xác thực không hợp lệ.",
  "instance": "/api/v1/auth/login",
  "code": "INVALID_CREDENTIALS",
  "timestamp": "2026-09-16T10:00:00Z",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f",
  "invalidParams": []
}
```

---

## 6. Giao tiếp Liên Dịch vụ & Xử lý Bất đồng bộ (Inter-service Communication) {#section-6-communication}

### 6.1. Sự kiện Xuất bản qua RabbitMQ (Published Events) {#events-published}

Exchange `lms.events` là topic, durable; message `delivery_mode=2`, publisher confirm bật. Queue Notification bind `auth.#`. Mọi event dùng envelope 7 trường ADR-001 và được ghi vào `outbox_events` trước khi publish.

| Event | Routing key | Thời điểm phát | Consumer |
| :--- | :--- | :--- | :--- |
| `USER_REGISTERED` | `auth.user.registered` | Sau khi tạo user/profile/role commit thành công. | Notification Service. |
| `PASSWORD_RESET_REQUESTED` | `auth.password.reset.requested` | Sau khi tạo reset request commit; chỉ khi email tồn tại. | Notification Service. |

#### Envelope và payload `USER_REGISTERED`

```json
{
  "eventId": "a1b2c3d4-e5f6-7a8b-9c0d-1e2f3a4b5c6d",
  "eventType": "USER_REGISTERED",
  "occurredAt": "2026-09-16T10:00:00Z",
  "producer": "auth-service",
  "version": "1.0",
  "correlationId": "c9d8e7f6-a5b4-3c2d-1e0f-9a8b7c6d5e4f",
  "payload": {
    "userId": "123e4567-e89b-12d3-a456-426614174000",
    "email": "user@example.com",
    "fullName": "Nguyen Van A",
    "defaultRole": "ROLE_STUDENT",
    "status": "PENDING_VERIFICATION",
    "activationRequired": true
  }
}
```

`PASSWORD_RESET_REQUESTED` payload gồm `userId`, `email`, `fullName`, `resetTokenOrCode` dạng giá trị dùng một lần cho Notification, `expiresAt` và `requestedAt`; không ghi giá trị này vào log/DB, chỉ truyền qua kênh broker bảo vệ và dùng correlation tracing.

Retry consumer/publisher theo ADR-001: exponential backoff `1s -> 2s -> 4s`, tối đa 3 lần, sau đó `lms.events.dlx`/`lms.events.dlq`. Consumer Notification phải idempotent theo `eventId`.

### 6.2. Sự kiện Lắng nghe từ RabbitMQ (Subscribed Events) {#events-subscribed}

Auth Service không tiêu thụ domain event liên service trong phạm vi hiện tại. Vì vậy không tạo `consumed_events`; các event Auth được phát đi qua Outbox. Nếu bổ sung consumer sau này, queue phải dùng DLX/DLQ `lms.events.dlx`/`lms.events.dlq`, retry `1s -> 2s -> 4s` và idempotency theo `eventId`.

### 6.3. Lời gọi Đồng bộ OpenFeign Ra Ngoài (Outbound REST Calls) {#openfeign-outbound}

Auth Service không cần gọi đồng bộ service nghiệp vụ khác cho 9 Use Cases chính. Notification nhận event bất đồng bộ. Các lệnh BFF gọi Auth qua internal endpoint phải dùng timeout, circuit breaker và fallback theo [ADR-003](../adr/ADR-003.md).

### 6.4. Tích hợp Lưu trữ Đối tượng MinIO S3 (Object Storage Integration) {#minio-storage}

Auth chỉ lưu `avatar_object_key` trong `user_profiles`. Nếu bật upload avatar, Auth kiểm tra quyền và cấp pre-signed PUT/GET URL ngắn hạn tới bucket `lms-public-assets`; không stream file nhị phân qua service và không lưu URL đã ký vào PostgreSQL.

### 6.5. Đối soát Phân quyền & Phân định Mã lỗi 403 vs 503 {#error-code-audit}

* `403 Forbidden`: request đã xác thực nhưng thiếu `ROLE_ADMIN`, không sở hữu profile hoặc vi phạm quyền thao tác.
* `503 Service Unavailable`: Redis/RabbitMQ/database hoặc dependency bắt buộc không sẵn sàng; không dùng `403` để che lỗi hạ tầng.
* Gateway chỉ forward request đã xác thực; Auth vẫn kiểm tra role, trạng thái tài khoản và ownership trước khi mutate dữ liệu.

---

## 7. Bảo mật, Bộ nhớ đệm & Khả năng Phục hồi (NFR & Resilience) {#section-7-nfr}

### 7.1. Bảo mật & Phân quyền Truy cập (Security & RBAC) {#security-rbac}

* **Gateway verification:** Gateway kiểm tra chữ ký, `iss`, `aud`, `exp`, `nbf` và blacklist lookup trước khi forward. Auth là issuer và xoay signing key theo `kid`; public keys được phân phối nội bộ.
* **Service authorization:** Controller/Method Security dùng `ROLE_STUDENT`, `ROLE_INSTRUCTOR`, `ROLE_ADMIN`; Auth luôn kiểm tra ownership và user status.
* **Password:** BCrypt cost phù hợp môi trường, validate độ dài/chính sách, rate limit login/reset, không phản hồi lỗi phân biệt email tồn tại.
### 7.2. Cơ chế Redis Token Blacklist & Cache {#redis-blacklist-details}

* **Redis blacklist keys:**
  * `auth:blacklist:jti:{jti}` -> `revoked`, TTL tới `exp` của Access Token.
  * `auth:blacklist:refresh:{tokenHash}` -> `revoked`, TTL tới `expires_at`.
  * `auth:session:family:{familyId}` -> trạng thái family/revoked, TTL tới token cuối cùng.
  * `auth:login-fail:{normalizedEmail}` -> counter, TTL ngắn để chống brute force.
* **Thu hồi quyền:** Khi role bị thay đổi, có thể blacklist `jti` cụ thể nếu có session registry; tối thiểu revoke mọi refresh token của user và tăng `tokenVersion`/`authEpoch` để Gateway từ chối Access Token cũ trong lần kiểm tra tiếp theo.
* **Redis availability:** Với logout/lock/revoke, fail-closed và trả `503` nếu không đảm bảo blacklist. Không log token rõ khi retry/fallback.
* **Caching:** Metrics cache-aside TTL 30-60 giây; profile cache nếu dùng phải xóa khi PATCH. Không cache credential, role mutation hoặc audit response ngoài lớp BFF ngắn hạn.

### 7.3. Khả năng Chịu lỗi & Từ điển Mã lỗi RFC 7807 (Problem Details) {#resilience-errors}

`@RestControllerAdvice` ánh xạ exception tập trung, ẩn stack trace và ghi chi tiết server log kèm `correlationId`. URI `type` phải theo dạng `https://api.lms.com/errors/<kebab-case-slug>`.

| Mã lỗi | HTTP | URI type | Điều kiện kích hoạt |
| :--- | :---: | :--- | :--- |
| `INVALID_REQUEST` | 400 | `https://api.lms.com/errors/invalid-request` | JSON/format/query không hợp lệ. |
| `VALIDATION_FAILED` | 400 | `https://api.lms.com/errors/validation-failed` | Bean Validation thất bại; có `invalidParams`. |
| `INVALID_CREDENTIALS` | 401 | `https://api.lms.com/errors/invalid-credentials` | Login sai hoặc tài khoản chưa thể xác thực. |
| `TOKEN_INVALID` | 401 | `https://api.lms.com/errors/token-invalid` | Token sai chữ ký, hết hạn, blacklist hoặc sai audience. |
| `REFRESH_TOKEN_REUSE_DETECTED` | 401 | `https://api.lms.com/errors/refresh-token-reuse` | Dùng lại Refresh Token đã rotation; revoke family. |
| `ACCOUNT_LOCKED` | 403 | `https://api.lms.com/errors/account-locked` | User ở trạng thái `LOCKED`. |
| `FORBIDDEN_OPERATION` | 403 | `https://api.lms.com/errors/forbidden` | Thiếu role hoặc không sở hữu resource. |
| `USER_NOT_FOUND` | 404 | `https://api.lms.com/errors/user-not-found` | Admin target không tồn tại. |
| `RESET_TOKEN_INVALID` | 422 | `https://api.lms.com/errors/reset-token-invalid` | Reset token sai, hết hạn, đã dùng hoặc revoked. |
| `EMAIL_ALREADY_REGISTERED` | 409 | `https://api.lms.com/errors/email-already-registered` | Chỉ dùng ở register nếu chính sách sản phẩm cho phép reveal; mặc định nên dùng response privacy-safe. |
| `ROLE_CHANGE_NOT_ALLOWED` | 422 | `https://api.lms.com/errors/role-change-not-allowed` | Role không hợp lệ hoặc vi phạm invariant Admin cuối cùng. |
| `RESOURCE_CONFLICT` | 409 | `https://api.lms.com/errors/resource-conflict` | Concurrent update/rotation conflict. |
| `DEPENDENCY_UNAVAILABLE` | 503 | `https://api.lms.com/errors/dependency-unavailable` | Redis/RabbitMQ/DB không sẵn sàng cho thao tác bắt buộc. |
| `INTERNAL_ERROR` | 500 | `https://api.lms.com/errors/internal-error` | Lỗi không dự kiến; không trả stack trace. |

### 7.4. Cấu hình Bảo vệ Secret & Key Rotation {#key-rotation}

* Signing key và Redis/RabbitMQ credentials lấy từ secret manager hoặc Docker secrets, không commit vào tài liệu triển khai hay log.
* JWT signing key có `kid`; Gateway/Auth hỗ trợ đồng thời key hiện tại và key cũ trong giai đoạn chuyển tiếp, sau đó thu hồi key cũ.
* Refresh token chỉ lưu hash; Access Token không lưu PostgreSQL. Thay đổi key không khôi phục token đã blacklist hoặc token family đã revoked.

### 7.5. Kiểm tra nghiệm thu tài liệu {#acceptance-check}

* 9 Use Cases trực tiếp được lập bảng: `UC-GUEST-03..04`, `UC-COM-01..05`, `UC-ADM-05..06`; metrics được truy vết thêm cho `UC-ADM-07..08`.
* Schema có đủ `users`, `roles`, `user_roles`, `user_profiles`, `refresh_tokens`, `password_resets`, `audit_logs`, `outbox_events`.
* Public API bao phủ `/api/v1/auth/**`, `/api/v1/users/me`, `/api/v1/admin/users/**`, `/api/v1/admin/audit-logs`; internal metrics là `GET /internal/users/metrics`.
* Hợp đồng BFF bao phủ `/api/v1/admin/dashboard/summary` và `/api/v1/admin/health-overview` theo ADR-004.
* Event `USER_REGISTERED` và `PASSWORD_RESET_REQUESTED` dùng Transactional Outbox và envelope ADR-001.
* Redis blacklist, token rotation, revoke quyền và fail-closed đã được mô tả.
* Mermaid ERD dùng cú pháp `erDiagram` hợp lệ; lỗi HTTP dùng `application/problem+json` và URI RFC 7807 theo ADR-009.
