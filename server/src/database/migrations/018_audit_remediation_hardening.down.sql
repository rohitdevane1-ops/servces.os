-- ==============================================================================
-- Down Migration: 018_audit_remediation_hardening.down.sql
-- Rollback for migration 018_audit_remediation_hardening.sql
-- ==============================================================================

DO $$
DECLARE
  t RECORD;
  pending_amc INT := 0;
BEGIN
  FOR t IN SELECT id FROM tenants LOOP
    PERFORM set_config('app.current_tenant_id', t.id::text, true);
    SELECT COUNT(*)::int INTO pending_amc
    FROM customer_amc_subscriptions
    WHERE status = 'PENDING_PAYMENT';
    IF pending_amc > 0 THEN
      RAISE EXCEPTION 'Cannot roll back migration 018: % PENDING_PAYMENT AMC subscription(s) exist for tenant %', pending_amc, t.id;
    END IF;
  END LOOP;
  PERFORM set_config('app.current_tenant_id', '', true);
END $$;

ALTER TABLE provider_bonuses
  DROP COLUMN IF EXISTS request_fingerprint;

ALTER TABLE payment_refunds
  DROP COLUMN IF EXISTS request_fingerprint;

DROP POLICY IF EXISTS tenant_isolation_policy ON mfa_consumed_challenges;
DROP INDEX IF EXISTS idx_mfa_consumed_challenges_expires;
DROP TABLE IF EXISTS mfa_consumed_challenges CASCADE;

ALTER TABLE user_mfa_credentials
  DROP COLUMN IF EXISTS last_totp_step;

ALTER TABLE user_sessions
  DROP COLUMN IF EXISTS remember_me;

DROP INDEX IF EXISTS idx_contact_applications_lookup;
DROP INDEX IF EXISTS idx_tech_warranty_claims_lookup;
DROP INDEX IF EXISTS idx_tech_leave_requests_lookup;
DROP INDEX IF EXISTS idx_tech_documents_lookup;
DROP INDEX IF EXISTS idx_tech_work_gallery_lookup;
DROP INDEX IF EXISTS idx_booking_reviews_and_tips_tech;
DROP INDEX IF EXISTS idx_customer_amc_subs_user_status;

ALTER TABLE promo_offers DROP CONSTRAINT IF EXISTS chk_promo_percent_max_100;

ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_customer_tenant;
ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_booking_tenant;
ALTER TABLE technician_warranty_claims DROP CONSTRAINT IF EXISTS fk_tech_warranty_provider_tenant;
ALTER TABLE technician_leave_requests DROP CONSTRAINT IF EXISTS fk_tech_leave_provider_tenant;
ALTER TABLE technician_documents DROP CONSTRAINT IF EXISTS fk_tech_docs_provider_tenant;
ALTER TABLE technician_work_gallery DROP CONSTRAINT IF EXISTS fk_tech_gallery_booking_tenant;
ALTER TABLE technician_work_gallery DROP CONSTRAINT IF EXISTS fk_tech_gallery_provider_tenant;
ALTER TABLE app_notifications DROP CONSTRAINT IF EXISTS fk_app_notif_user_tenant;
ALTER TABLE referral_records DROP CONSTRAINT IF EXISTS fk_referral_user_tenant;
ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_provider_tenant;
ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_customer_tenant;
ALTER TABLE booking_reviews_and_tips DROP CONSTRAINT IF EXISTS fk_review_tip_booking_tenant;

ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS chk_customer_amc_subscriptions_status;
ALTER TABLE customer_amc_subscriptions ADD CONSTRAINT chk_customer_amc_subscriptions_status
  CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED'));

ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_address_tenant;
ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_plan_tenant;
ALTER TABLE customer_amc_subscriptions DROP CONSTRAINT IF EXISTS fk_amc_sub_user_tenant;
ALTER TABLE customer_favourite_technicians DROP CONSTRAINT IF EXISTS fk_fav_provider_tenant;
ALTER TABLE customer_favourite_technicians DROP CONSTRAINT IF EXISTS fk_fav_customer_tenant;
ALTER TABLE customer_emergency_contacts DROP CONSTRAINT IF EXISTS fk_cust_emerg_user_tenant;
ALTER TABLE customer_family_members DROP CONSTRAINT IF EXISTS fk_cust_family_address_tenant;
ALTER TABLE customer_family_members DROP CONSTRAINT IF EXISTS fk_cust_family_user_tenant;

ALTER TABLE amc_plans DROP CONSTRAINT IF EXISTS uq_amc_plans_id_tenant;

DROP POLICY IF EXISTS unmatched_webhook_insert_policy ON webhook_events;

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
  INSERT INTO webhook_events (id, tenant_id, provider, event_type, payload)
  VALUES (p_id, NULL, p_provider, p_event_type, p_redacted_payload)
  ON CONFLICT (id) DO NOTHING
  RETURNING id INTO v_inserted;
  RETURN v_inserted IS NOT NULL;
END;
$$;

REVOKE ALL ON FUNCTION rls_record_unmatched_webhook_event(TEXT, TEXT, TEXT, JSONB) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION rls_record_unmatched_webhook_event(TEXT, TEXT, TEXT, JSONB) TO serviceos_rls_runtime;
