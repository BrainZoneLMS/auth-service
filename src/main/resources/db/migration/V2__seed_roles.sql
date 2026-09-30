-- ==============================================================================
-- V2__seed_roles.sql
-- Auth & Identity Service - Seed Standard RBAC Roles
-- Specifications: DES-SRV-01_Auth_Service.md §3.2.2 & CB-01_Auth_Service.md §4.4
-- ==============================================================================

INSERT INTO roles (role_id, code, name, created_at)
VALUES
    ('a0000000-0000-0000-0000-000000000001', 'ROLE_STUDENT', 'Học viên (Student)', CURRENT_TIMESTAMP),
    ('a0000000-0000-0000-0000-000000000002', 'ROLE_INSTRUCTOR', 'Giảng viên (Instructor)', CURRENT_TIMESTAMP),
    ('a0000000-0000-0000-0000-000000000003', 'ROLE_ADMIN', 'Quản trị viên (Administrator)', CURRENT_TIMESTAMP)
ON CONFLICT (code) DO NOTHING;
