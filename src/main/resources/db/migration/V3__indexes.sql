-- ==============================================================================
-- V3__indexes.sql
-- Auth & Identity Service - High-Performance Indexing Strategy
-- Specifications: DES-SRV-01_Auth_Service.md §3.3 & flyway-database-engineer skill
-- ==============================================================================

-- 1. Indexes for users
CREATE INDEX idx_users_status_created ON users (status, created_at DESC);

-- 2. Indexes for user_roles (Reverse lookup: find all users by role, e.g. active admin count)
CREATE INDEX idx_user_roles_role_user ON user_roles (role_id, user_id);

-- 3. Indexes for refresh_tokens (Fast family revocation, user session invalidation & cleanup)
CREATE INDEX idx_refresh_tokens_user_status ON refresh_tokens (user_id, status);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires ON refresh_tokens (expires_at);

-- 4. Indexes for password_resets (Active reset token lookup & expiration check)
CREATE INDEX idx_password_resets_user_active ON password_resets (user_id, status, expires_at);

-- 5. Indexes for audit_logs (Chronological browsing & Partial indexes for targeted queries)
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at DESC);
CREATE INDEX idx_audit_logs_actor_created ON audit_logs (actor_user_id, created_at DESC) 
    WHERE actor_user_id IS NOT NULL;
CREATE INDEX idx_audit_logs_target_created ON audit_logs (target_user_id, created_at DESC) 
    WHERE target_user_id IS NOT NULL;
CREATE INDEX idx_audit_logs_action_created ON audit_logs (action, created_at DESC);

-- 6. Partial Index for outbox_events (Transactional Outbox Publisher polling query)
-- Only indexes unprocessed or failed events, keeping index size tiny and polling blisteringly fast
CREATE INDEX idx_outbox_pending ON outbox_events (created_at ASC) 
    WHERE status IN ('PENDING', 'FAILED');
CREATE INDEX idx_outbox_event_type ON outbox_events (event_type);
