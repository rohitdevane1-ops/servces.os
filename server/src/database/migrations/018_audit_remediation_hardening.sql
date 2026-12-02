-- ==============================================================================
-- Migration: 018_audit_remediation_hardening.sql
-- Purpose:
--   1. Fix rls_record_unmatched_webhook_event() for non-superuser managed PG
--      under FORCE RLS using a transaction-local GUC insert policy.
--   2. Harden Migration 017 tables:
--      - Add composite (col, tenant_id) FKs and 4 missing FKs (booking_reviews_and_tips,
--        technician_work_gallery, technician_warranty_claims).
--      - Add 7 missing lookup indexes on 017 tables.
--      - Enforce CHECK (discount_type <> 'PERCENT' OR discount_value <= 100) on promo_offers.
--      - Allow 'PENDING_PAYMENT' on customer_amc_subscriptions.status.
--   3. Schema support for security & financial hardening:
--      - user_sessions.remember_me BOOLEAN
--      - user_mfa_credentials.last_totp_step BIGINT
--      - mfa_consumed_challenges table (FORCE RLS) for single-use mfaSessionToken jti
--      - payment_refunds.request_fingerprint & provider_bonuses.request_fingerprint
-- Target: PostgreSQL 16 + PostGIS
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Unmatched Webhook Event FORCE-RLS Compatibility (BUG-DB-001)
-- ------------------------------------------------------------------------------
DROP POLICY IF EXISTS unmatched_webhook_insert_policy ON webhook_events;
CREATE POLICY unmatched_webhook_insert_policy ON webhook_events
  FOR INSERT
  WITH CHECK (
    tenant_id IS NULL
    AND current_setting('app.allow_unmatched_webhook', true) = 'true'
  );

CREATE OR REPLACE FUNCTION rls_record_unmatched_webhook_event(
  p_id TEXT,
  p_provider TEXT,
  p_event_type TEXT,
  p_redacted_payload JSONB
) RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  v_inserted TEXT;
BEGIN
  PERFORM set_config('app.allow_unmatched_webhook', 'true', true);
  INSERT INTO webhook_events (id, tenant_id, provider, event_type, payload)
  VALUES (p_id, NULL, p_provider, p_event_type, p_redacted_payload)
  ON CONFLICT (id) DO NOTHING
  RETURNING id INTO v_inserted;
  PERFORM set_config('app.allow_unmatched_webhook', '', true);
  RETURN v_inserted IS NOT NULL;
EXCEPTION
  WHEN OTHERS THEN
    PERFORM set_config('app.allow_unmatched_webhook', '', true);
    RAISE;
END;
$$;

REVOKE ALL ON FUNCTION rls_record_unmatched_webhook_event(TEXT, TEXT, TEXT, JSONB) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION rls_record_unmatched_webhook_event(TEXT, TEXT, TEXT, JSONB) TO serviceos_rls_runtime;

-- ------------------------------------------------------------------------------
-- 2. Harden Migration 017 Foreign Keys, Indexes & Check Constraints (BUG-DB-002)
-- ------------------------------------------------------------------------------
ALTER TABLE amc_plans DROP CONSTRAINT IF EXISTS uq_amc_plans_id_tenant;
ALTER TABLE amc_plans ADD CONSTRAINT uq_amc_plans_id_tenant UNIQUE (id, tenant_id);

-- customer_family_members composite tenant FKs
ALTER TABLE customer_family_members DROP CONSTRAINT IF EXISTS fk_cust_family_user_tenant;
ALTER TABLE customer_family_members ADD CONSTRAINT fk_cust_family_user_tenant
  FOREIGN KEY (user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE customer_family_members DROP CONSTRAINT IF EXISTS fk_cust_family_address_tenant;
ALTER TABLE customer_family_members ADD CONSTRAINT fk_cust_family_address_tenant
  FOREIGN KEY (address_id, tenant_id) REFERENCES customer_addresses(id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (address_id);

-- customer_emergency_contacts composite tenant FK
ALTER TABLE customer_emergency_contacts DROP CONSTRAINT IF EXISTS fk_cust_emerg_user_tenant;
ALTER TABLE customer_emergency_contacts ADD CONSTRAINT fk_cust_emerg_user_tenant
  FOREIGN KEY (user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

-- customer_favourite_technicians composite tenant FKs
ALTER TABLE customer_favourite_technicians DROP CONSTRAINT IF EXISTS fk_fav_customer_tenant;
ALTER TABLE customer_favourite_technicians ADD CONSTRAINT fk_fav_customer_tenant
  FOREIGN KEY (customer_user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE customer_favourite_technicians DROP CONSTRAINT IF EXISTS fk_fav_provider_tenant;
ALTER TABLE customer_favourite_technicians ADD CONSTRAINT fk_fav_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id) ON DELETE CASCADE;

-- customer_amc_subscriptions composite tenant FKs & status extension ('PENDING_PAYMENT')
ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_user_tenant;
ALTER TABLE customer_amc_subscriptions ADD CONSTRAINT fk_amc_sub_user_tenant
  FOREIGN KEY (user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_plan_tenant;
ALTER TABLE customer_amc_subscriptions ADD CONSTRAINT fk_amc_sub_plan_tenant
  FOREIGN KEY (plan_id, tenant_id) REFERENCES amc_plans(id, tenant_id) ON DELETE RESTRICT;

ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_address_tenant;
ALTER TABLE customer_amc_subscriptions ADD CONSTRAINT fk_amc_sub_address_tenant
  FOREIGN KEY (address_id, tenant_id) REFERENCES customer_addresses(id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (address_id);

DO $$
DECLARE
  c RECORD;
BEGIN
  FOR c IN
    SELECT conname
    FROM pg_constraint
    WHERE conrelid = 'customer_amc_subscriptions'::regclass
      AND contype = 'c'
      AND pg_get_constraintdef(oid) ILIKE '%ACTIVE%'
  LOOP
    EXECUTE format('ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS %I', c.conname);
  END LOOP;
END $$;

ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS chk_customer_amc_subscriptions_status;
ALTER TABLE customer_amc_subscriptions ADD CONSTRAINT chk_customer_amc_subscriptions_status
  CHECK (status IN ('PENDING_PAYMENT', 'ACTIVE', 'EXPIRED', 'CANCELLED'));

-- booking_reviews_and_tips composite FKs (incl. previously missing technician_user_id FK)
ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_booking_tenant;
ALTER TABLE booking_reviews_and_tips ADD CONSTRAINT fk_review_tip_booking_tenant
  FOREIGN KEY (booking_id, tenant_id) REFERENCES bookings(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_customer_tenant;
ALTER TABLE booking_reviews_and_tips ADD CONSTRAINT fk_review_tip_customer_tenant
  FOREIGN KEY (customer_user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_provider_tenant;
ALTER TABLE booking_reviews_and_tips ADD CONSTRAINT fk_review_tip_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (technician_user_id);

-- referral_records & app_notifications composite tenant FKs
ALTER TABLE referral_records DROP CONSTRAINT IF EXISTS fk_referral_user_tenant;
ALTER TABLE referral_records ADD CONSTRAINT fk_referral_user_tenant
  FOREIGN KEY (referrer_user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

ALTER TABLE app_notifications DROP CONSTRAINT IF EXISTS fk_app_notif_user_tenant;
ALTER TABLE app_notifications ADD CONSTRAINT fk_app_notif_user_tenant
  FOREIGN KEY (user_id, tenant_id) REFERENCES users(id, tenant_id) ON DELETE CASCADE;

-- technician_work_gallery, technician_documents, technician_leave_requests, technician_warranty_claims
ALTER TABLE technician_work_gallery DROP CONSTRAINT IF EXISTS fk_tech_gallery_provider_tenant;
ALTER TABLE technician_work_gallery ADD CONSTRAINT fk_tech_gallery_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id) ON DELETE CASCADE;

ALTER TABLE technician_work_gallery DROP CONSTRAINT IF EXISTS fk_tech_gallery_booking_tenant;
ALTER TABLE technician_work_gallery ADD CONSTRAINT fk_tech_gallery_booking_tenant
  FOREIGN KEY (booking_id, tenant_id) REFERENCES bookings(id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (booking_id);

ALTER TABLE technician_documents DROP CONSTRAINT IF EXISTS fk_tech_docs_provider_tenant;
ALTER TABLE technician_documents ADD CONSTRAINT fk_tech_docs_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id) ON DELETE CASCADE;

ALTER TABLE technician_leave_requests DROP CONSTRAINT IF EXISTS fk_tech_leave_provider_tenant;
ALTER TABLE technician_leave_requests ADD CONSTRAINT fk_tech_leave_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id) ON DELETE CASCADE;

ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_provider_tenant;
ALTER TABLE technician_warranty_claims ADD CONSTRAINT fk_tech_warranty_provider_tenant
  FOREIGN KEY (technician_user_id, tenant_id) REFERENCES provider_profiles(user_id, tenant_id) ON DELETE CASCADE;

ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_booking_tenant;
ALTER TABLE technician_warranty_claims ADD CONSTRAINT fk_tech_warranty_booking_tenant
  FOREIGN KEY (booking_id, tenant_id) REFERENCES bookings(id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (booking_id);

ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_customer_tenant;
ALTER TABLE technician_warranty_claims ADD CONSTRAINT fk_tech_warranty_customer_tenant
  FOREIGN KEY (customer_user_id, tenant_id) REFERENCES users(id, tenant_id)
  MATCH SIMPLE ON DELETE SET NULL (customer_user_id);

-- promo_offers percentage cap <= 100%
ALTER TABLE promo_offers DROP CONSTRAINT IF EXISTS chk_promo_percent_max_100;
ALTER TABLE promo_offers ADD CONSTRAINT chk_promo_percent_max_100
  CHECK (discount_type <> 'PERCENT' OR discount_value <= 100);

-- Missing secondary lookup indexes on Migration 017 tables
CREATE INDEX IF NOT EXISTS idx_customer_amc_subs_user_status
  ON customer_amc_subscriptions (tenant_id, user_id, status);

CREATE INDEX IF NOT EXISTS idx_booking_reviews_and_tips_tech
  ON booking_reviews_and_tips (tenant_id, technician_user_id);

CREATE INDEX IF NOT EXISTS idx_tech_work_gallery_lookup
  ON technician_work_gallery (tenant_id, technician_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_tech_documents_lookup
  ON technician_documents (tenant_id, technician_user_id);

CREATE INDEX IF NOT EXISTS idx_tech_leave_requests_lookup
  ON technician_leave_requests (tenant_id, technician_user_id, start_date);

CREATE INDEX IF NOT EXISTS idx_tech_warranty_claims_lookup
  ON technician_warranty_claims (tenant_id, technician_user_id, status);

CREATE INDEX IF NOT EXISTS idx_contact_applications_lookup
  ON contact_and_applications (tenant_id, submission_type, created_at DESC);

-- ------------------------------------------------------------------------------
-- 3. Auth Session Remember-Me, Single-Use MFA Challenges, & Request Fingerprints
-- ------------------------------------------------------------------------------
ALTER TABLE user_sessions
  ADD COLUMN IF NOT EXISTS remember_me BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE user_mfa_credentials
  ADD COLUMN IF NOT EXISTS last_totp_step BIGINT;

CREATE TABLE IF NOT EXISTS mfa_consumed_challenges (
  jti VARCHAR(128) PRIMARY KEY,
  tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
  user_id UUID NOT NULL,
  consumed_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
  expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_mfa_consumed_challenges_expires
  ON mfa_consumed_challenges (expires_at);

ALTER TABLE mfa_consumed_challenges ENABLE ROW LEVEL SECURITY;
ALTER TABLE mfa_consumed_challenges FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON mfa_consumed_challenges;
CREATE POLICY tenant_isolation_policy ON mfa_consumed_challenges
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

ALTER TABLE payment_refunds
  ADD COLUMN IF NOT EXISTS request_fingerprint VARCHAR(128);

ALTER TABLE provider_bonuses
  ADD COLUMN IF NOT EXISTS request_fingerprint VARCHAR(128);
