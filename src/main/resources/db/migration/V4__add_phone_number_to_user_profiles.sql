-- ==============================================================================
-- V4__add_phone_number_to_user_profiles.sql
-- Auth & Identity Service - Add Phone Number to User Profiles
-- Specifications: Requirement #3 & flyway-database-engineer skill
-- ==============================================================================

ALTER TABLE user_profiles
ADD COLUMN IF NOT EXISTS phone_number VARCHAR(20);

-- Partial index for querying users by phone number
CREATE INDEX IF NOT EXISTS idx_user_profiles_phone_number
ON user_profiles (phone_number)
WHERE phone_number IS NOT NULL;
