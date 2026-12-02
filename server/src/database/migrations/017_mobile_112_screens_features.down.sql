-- ==============================================================================
-- Down Migration: 017_mobile_112_screens_features.down.sql
-- Rollback for migration 017_mobile_112_screens_features.sql
-- ==============================================================================

DO $$
DECLARE
  t RECORD;
  v_count INT := 0;
BEGIN
  FOR t IN SELECT id FROM tenants LOOP
    PERFORM set_config('app.current_tenant_id', t.id::text, true);

    SELECT (
      (SELECT COUNT(*) FROM customer_amc_subscriptions) +
      (SELECT COUNT(*) FROM booking_reviews_and_tips) +
      (SELECT COUNT(*) FROM technician_warranty_claims) +
      (SELECT COUNT(*) FROM referral_records) +
      (SELECT COUNT(*) FROM technician_documents) +
      (SELECT COUNT(*) FROM technician_leave_requests)
    )::int INTO v_count;

    IF v_count > 0 THEN
      RAISE EXCEPTION 'ABORTED: Cannot roll back migration 017 because % non-empty user/mobile records exist for tenant %', v_count, t.id;
    END IF;
  END LOOP;
  PERFORM set_config('app.current_tenant_id', '', true);
END $$;

DROP POLICY IF EXISTS tenant_isolation_policy ON contact_and_applications;
DROP TABLE IF EXISTS contact_and_applications CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON cms_content_items;
DROP INDEX IF EXISTS idx_cms_content_lookup;
DROP TABLE IF EXISTS cms_content_items CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON technician_incentives;
DROP TABLE IF EXISTS technician_incentives CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON technician_warranty_claims;
DROP TABLE IF EXISTS technician_warranty_claims CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON technician_leave_requests;
DROP TABLE IF EXISTS technician_leave_requests CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON technician_documents;
DROP TRIGGER IF EXISTS trg_technician_documents_updated_at ON technician_documents;
DROP TABLE IF EXISTS technician_documents CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON technician_work_gallery;
DROP TABLE IF EXISTS technician_work_gallery CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON app_notifications;
DROP INDEX IF EXISTS idx_app_notifications_user_created;
DROP TABLE IF EXISTS app_notifications CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON referral_records;
DROP INDEX IF EXISTS idx_referral_records_user;
DROP TABLE IF EXISTS referral_records CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON booking_reviews_and_tips;
DROP TABLE IF EXISTS booking_reviews_and_tips CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON customer_amc_subscriptions;
DROP TABLE IF EXISTS customer_amc_subscriptions CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON amc_plans;
DROP TABLE IF EXISTS amc_plans CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON promo_offers;
DROP TABLE IF EXISTS promo_offers CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON customer_favourite_technicians;
DROP TABLE IF EXISTS customer_favourite_technicians CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON customer_emergency_contacts;
DROP TRIGGER IF EXISTS trg_customer_emergency_contacts_updated_at ON customer_emergency_contacts;
DROP TABLE IF EXISTS customer_emergency_contacts CASCADE;

DROP POLICY IF EXISTS tenant_isolation_policy ON customer_family_members;
DROP TRIGGER IF EXISTS trg_customer_family_members_updated_at ON customer_family_members;
DROP TABLE IF EXISTS customer_family_members CASCADE;

ALTER TABLE customer_profiles
  DROP COLUMN IF EXISTS preferred_language,
  DROP COLUMN IF EXISTS date_of_birth,
  DROP COLUMN IF EXISTS gender;

ALTER TABLE provider_profiles
  DROP COLUMN IF EXISTS emergency_alerts_enabled,
  DROP COLUMN IF EXISTS preferred_radius_km,
  DROP COLUMN IF EXISTS skill_level,
  DROP COLUMN IF EXISTS experience_years,
  DROP COLUMN IF EXISTS languages_json,
  DROP COLUMN IF EXISTS service_areas_json,
  DROP COLUMN IF EXISTS skills_json,
  DROP COLUMN IF EXISTS bio;

ALTER TABLE customer_addresses
  DROP COLUMN IF EXISTS landmark,
  DROP COLUMN IF EXISTS label;
