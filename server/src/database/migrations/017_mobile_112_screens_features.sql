-- ==============================================================================
-- Migration: 017_mobile_112_screens_features.sql
-- Purpose:
--   1. Extend customer_addresses with label & landmark, and provider_profiles
--      with bio, skills_json, service_areas_json, languages_json, experience_years,
--      and preferred_radius_km for the 112-screen mobile experience.
--   2. Add FORCE-RLS tenant-scoped tables for customer family members, emergency
--      contacts, favourite technicians, promo offers, AMC plans & subscriptions,
--      booking reviews/tips, referrals, notifications, technician gallery/docs/
--      leave/warranty claims/incentives, CMS content, and public submissions.
-- Target: PostgreSQL 16 + PostGIS
-- ==============================================================================

-- ------------------------------------------------------------------------------
-- 1. Additive Columns on Existing Tables
-- ------------------------------------------------------------------------------
ALTER TABLE customer_addresses
  ADD COLUMN IF NOT EXISTS label VARCHAR(40) NOT NULL DEFAULT 'Home',
  ADD COLUMN IF NOT EXISTS landmark VARCHAR(255);

ALTER TABLE provider_profiles
  ADD COLUMN IF NOT EXISTS bio TEXT,
  ADD COLUMN IF NOT EXISTS skills_json JSONB NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS service_areas_json JSONB NOT NULL DEFAULT '[]'::jsonb,
  ADD COLUMN IF NOT EXISTS languages_json JSONB NOT NULL DEFAULT '["en"]'::jsonb,
  ADD COLUMN IF NOT EXISTS experience_years INTEGER NOT NULL DEFAULT 1 CHECK (experience_years >= 0),
  ADD COLUMN IF NOT EXISTS skill_level VARCHAR(40) NOT NULL DEFAULT 'Certified',
  ADD COLUMN IF NOT EXISTS preferred_radius_km INTEGER NOT NULL DEFAULT 15 CHECK (preferred_radius_km BETWEEN 1 AND 500),
  ADD COLUMN IF NOT EXISTS emergency_alerts_enabled BOOLEAN NOT NULL DEFAULT TRUE;

ALTER TABLE customer_profiles
  ADD COLUMN IF NOT EXISTS gender VARCHAR(30),
  ADD COLUMN IF NOT EXISTS date_of_birth DATE,
  ADD COLUMN IF NOT EXISTS preferred_language VARCHAR(20) NOT NULL DEFAULT 'en';

-- ------------------------------------------------------------------------------
-- 2. Customer Family Members
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customer_family_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    full_name VARCHAR(255) NOT NULL,
    relationship VARCHAR(60) NOT NULL,
    phone VARCHAR(40) NOT NULL,
    email VARCHAR(255),
    address_id UUID REFERENCES customer_addresses(id) ON DELETE SET NULL,
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_customer_family_members_user
  ON customer_family_members (tenant_id, user_id);

DROP TRIGGER IF EXISTS trg_customer_family_members_updated_at ON customer_family_members;
CREATE TRIGGER trg_customer_family_members_updated_at
  BEFORE UPDATE ON customer_family_members
  FOR EACH ROW EXECUTE FUNCTION set_updated_at_timestamp();

ALTER TABLE customer_family_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_family_members FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON customer_family_members;
CREATE POLICY tenant_isolation_policy ON customer_family_members
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 3. Customer Emergency Contacts
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customer_emergency_contacts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    contact_name VARCHAR(255) NOT NULL,
    relationship VARCHAR(60) NOT NULL,
    phone VARCHAR(40) NOT NULL,
    alt_phone VARCHAR(40),
    prefs_json JSONB NOT NULL DEFAULT '{"primaryContact":true,"smsNotifications":true,"emergencyCalls":true}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_customer_emergency_contacts_user
  ON customer_emergency_contacts (tenant_id, user_id);

DROP TRIGGER IF EXISTS trg_customer_emergency_contacts_updated_at ON customer_emergency_contacts;
CREATE TRIGGER trg_customer_emergency_contacts_updated_at
  BEFORE UPDATE ON customer_emergency_contacts
  FOR EACH ROW EXECUTE FUNCTION set_updated_at_timestamp();

ALTER TABLE customer_emergency_contacts ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_emergency_contacts FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON customer_emergency_contacts;
CREATE POLICY tenant_isolation_policy ON customer_emergency_contacts
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 4. Customer Favourite Technicians
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS customer_favourite_technicians (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    customer_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    technician_user_id UUID NOT NULL REFERENCES provider_profiles(user_id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_customer_fav_tech UNIQUE (tenant_id, customer_user_id, technician_user_id)
);

ALTER TABLE customer_favourite_technicians ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_favourite_technicians FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON customer_favourite_technicians;
CREATE POLICY tenant_isolation_policy ON customer_favourite_technicians
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 5. Promo Offers & Coupons
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS promo_offers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    code VARCHAR(40) NOT NULL,
    title VARCHAR(180) NOT NULL,
    subtitle TEXT NOT NULL,
    discount_type VARCHAR(20) NOT NULL CHECK (discount_type IN ('PERCENT', 'FLAT_CENTS')),
    discount_value INTEGER NOT NULL CHECK (discount_value > 0),
    max_discount_cents BIGINT NOT NULL DEFAULT 0 CHECK (max_discount_cents >= 0),
    min_order_cents BIGINT NOT NULL DEFAULT 0 CHECK (min_order_cents >= 0),
    valid_until TIMESTAMPTZ,
    applicable_categories JSONB NOT NULL DEFAULT '["All Services"]'::jsonb,
    terms JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_promo_offers_tenant_code UNIQUE (tenant_id, code)
);

ALTER TABLE promo_offers ENABLE ROW LEVEL SECURITY;
ALTER TABLE promo_offers FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON promo_offers;
CREATE POLICY tenant_isolation_policy ON promo_offers
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 6. AMC Service Packages & Customer Subscriptions
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS amc_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    slug VARCHAR(80) NOT NULL,
    name VARCHAR(180) NOT NULL,
    category VARCHAR(100) NOT NULL,
    price_cents BIGINT NOT NULL CHECK (price_cents >= 0),
    original_price_cents BIGINT NOT NULL DEFAULT 0 CHECK (original_price_cents >= 0),
    duration_months INTEGER NOT NULL DEFAULT 12 CHECK (duration_months > 0),
    total_visits INTEGER NOT NULL DEFAULT 4 CHECK (total_visits > 0),
    inclusions JSONB NOT NULL DEFAULT '[]'::jsonb,
    benefits JSONB NOT NULL DEFAULT '[]'::jsonb,
    exclusions JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_popular BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_amc_plans_tenant_slug UNIQUE (tenant_id, slug)
);

ALTER TABLE amc_plans ENABLE ROW LEVEL SECURITY;
ALTER TABLE amc_plans FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON amc_plans;
CREATE POLICY tenant_isolation_policy ON amc_plans
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS customer_amc_subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    plan_id UUID NOT NULL REFERENCES amc_plans(id) ON DELETE RESTRICT,
    address_id UUID REFERENCES customer_addresses(id) ON DELETE SET NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'EXPIRED', 'CANCELLED')),
    started_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    expires_at TIMESTAMPTZ NOT NULL,
    remaining_visits INTEGER NOT NULL DEFAULT 0 CHECK (remaining_visits >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE customer_amc_subscriptions ENABLE ROW LEVEL SECURITY;
ALTER TABLE customer_amc_subscriptions FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON customer_amc_subscriptions;
CREATE POLICY tenant_isolation_policy ON customer_amc_subscriptions
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 7. Extended Booking Reviews & Tips
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS booking_reviews_and_tips (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    booking_id UUID NOT NULL REFERENCES bookings(id) ON DELETE CASCADE,
    customer_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    technician_user_id UUID,
    overall_rating SMALLINT NOT NULL CHECK (overall_rating BETWEEN 1 AND 5),
    quality_rating SMALLINT CHECK (quality_rating IS NULL OR quality_rating BETWEEN 1 AND 5),
    professionalism_rating SMALLINT CHECK (professionalism_rating IS NULL OR professionalism_rating BETWEEN 1 AND 5),
    punctuality_rating SMALLINT CHECK (punctuality_rating IS NULL OR punctuality_rating BETWEEN 1 AND 5),
    communication_rating SMALLINT CHECK (communication_rating IS NULL OR communication_rating BETWEEN 1 AND 5),
    review_text TEXT,
    tip_cents BIGINT NOT NULL DEFAULT 0 CHECK (tip_cents >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_booking_review_tip UNIQUE (tenant_id, booking_id)
);

ALTER TABLE booking_reviews_and_tips ENABLE ROW LEVEL SECURITY;
ALTER TABLE booking_reviews_and_tips FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON booking_reviews_and_tips;
CREATE POLICY tenant_isolation_policy ON booking_reviews_and_tips
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 8. Referral Records (Customer & Technician)
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS referral_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    referrer_user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    referrer_role VARCHAR(20) NOT NULL CHECK (referrer_role IN ('CUSTOMER', 'TECHNICIAN')),
    referral_code VARCHAR(40) NOT NULL,
    referred_name VARCHAR(180) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'REGISTERED', 'CREDITED')),
    reward_cents BIGINT NOT NULL DEFAULT 0 CHECK (reward_cents >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_referral_records_user
  ON referral_records (tenant_id, referrer_user_id);

ALTER TABLE referral_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE referral_records FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON referral_records;
CREATE POLICY tenant_isolation_policy ON referral_records
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 9. App Notifications Inbox
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS app_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role VARCHAR(20) NOT NULL CHECK (role IN ('CUSTOMER', 'TECHNICIAN')),
    category VARCHAR(40) NOT NULL,
    title VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    is_urgent BOOLEAN NOT NULL DEFAULT FALSE,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    reference_id VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_app_notifications_user_created
  ON app_notifications (tenant_id, user_id, created_at DESC);

ALTER TABLE app_notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE app_notifications FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON app_notifications;
CREATE POLICY tenant_isolation_policy ON app_notifications
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 10. Technician Work Gallery, Documents, Leave, Warranty Claims & Incentives
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS technician_work_gallery (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    technician_user_id UUID NOT NULL REFERENCES provider_profiles(user_id) ON DELETE CASCADE,
    booking_id UUID,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(100) NOT NULL,
    location_label VARCHAR(180),
    description TEXT,
    photo_urls JSONB NOT NULL DEFAULT '[]'::jsonb,
    is_public BOOLEAN NOT NULL DEFAULT TRUE,
    views_count INTEGER NOT NULL DEFAULT 0 CHECK (views_count >= 0),
    likes_count INTEGER NOT NULL DEFAULT 0 CHECK (likes_count >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE technician_work_gallery ENABLE ROW LEVEL SECURITY;
ALTER TABLE technician_work_gallery FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON technician_work_gallery;
CREATE POLICY tenant_isolation_policy ON technician_work_gallery
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS technician_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    technician_user_id UUID NOT NULL REFERENCES provider_profiles(user_id) ON DELETE CASCADE,
    doc_group VARCHAR(60) NOT NULL,
    doc_type VARCHAR(120) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'UNDER_REVIEW', 'VERIFIED', 'REJECTED', 'EXPIRED')),
    file_url TEXT,
    expires_at DATE,
    rejection_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tech_doc_type UNIQUE (tenant_id, technician_user_id, doc_type)
);

DROP TRIGGER IF EXISTS trg_technician_documents_updated_at ON technician_documents;
CREATE TRIGGER trg_technician_documents_updated_at
  BEFORE UPDATE ON technician_documents
  FOR EACH ROW EXECUTE FUNCTION set_updated_at_timestamp();

ALTER TABLE technician_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE technician_documents FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON technician_documents;
CREATE POLICY tenant_isolation_policy ON technician_documents
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS technician_leave_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    technician_user_id UUID NOT NULL REFERENCES provider_profiles(user_id) ON DELETE CASCADE,
    leave_type VARCHAR(40) NOT NULL CHECK (leave_type IN ('FULL_DAY', 'MULTIPLE_DAYS', 'TEMPORARY_BREAK')),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    reason VARCHAR(120) NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING', 'APPROVED', 'CANCELLED', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT chk_leave_date_order CHECK (end_date >= start_date)
);

ALTER TABLE technician_leave_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE technician_leave_requests FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON technician_leave_requests;
CREATE POLICY tenant_isolation_policy ON technician_leave_requests
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS technician_warranty_claims (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    booking_id UUID,
    technician_user_id UUID NOT NULL REFERENCES provider_profiles(user_id) ON DELETE CASCADE,
    customer_user_id UUID,
    issue_summary VARCHAR(255) NOT NULL,
    description TEXT NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'NEW' CHECK (status IN ('NEW', 'UNDER_REVIEW', 'APPROVED', 'RESOLVED', 'REJECTED')),
    warranty_days INTEGER NOT NULL DEFAULT 30 CHECK (warranty_days >= 0),
    evidence_urls JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE technician_warranty_claims ENABLE ROW LEVEL SECURITY;
ALTER TABLE technician_warranty_claims FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON technician_warranty_claims;
CREATE POLICY tenant_isolation_policy ON technician_warranty_claims
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS technician_incentives (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    slug VARCHAR(80) NOT NULL,
    title VARCHAR(200) NOT NULL,
    target_jobs INTEGER NOT NULL DEFAULT 10 CHECK (target_jobs > 0),
    bonus_cents BIGINT NOT NULL DEFAULT 0 CHECK (bonus_cents >= 0),
    min_rating NUMERIC(3, 2) NOT NULL DEFAULT 4.50,
    period_label VARCHAR(80) NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_tech_incentives_tenant_slug UNIQUE (tenant_id, slug)
);

ALTER TABLE technician_incentives ENABLE ROW LEVEL SECURITY;
ALTER TABLE technician_incentives FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON technician_incentives;
CREATE POLICY tenant_isolation_policy ON technician_incentives
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

-- ------------------------------------------------------------------------------
-- 11. CMS Content Items (FAQ, Blog, Careers, Testimonials, Legal) & Submissions
-- ------------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS cms_content_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    content_type VARCHAR(40) NOT NULL CHECK (content_type IN ('FAQ', 'BLOG', 'CAREER', 'TESTIMONIAL', 'LEGAL_TERMS', 'LEGAL_PRIVACY')),
    slug VARCHAR(120) NOT NULL,
    category VARCHAR(80) NOT NULL DEFAULT 'General',
    title VARCHAR(255) NOT NULL,
    subtitle TEXT,
    body TEXT NOT NULL,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    sort_order INTEGER NOT NULL DEFAULT 0,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT uq_cms_content_tenant_type_slug UNIQUE (tenant_id, content_type, slug)
);

CREATE INDEX IF NOT EXISTS idx_cms_content_lookup
  ON cms_content_items (tenant_id, content_type, is_active, sort_order);

ALTER TABLE cms_content_items ENABLE ROW LEVEL SECURITY;
ALTER TABLE cms_content_items FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON cms_content_items;
CREATE POLICY tenant_isolation_policy ON cms_content_items
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);

CREATE TABLE IF NOT EXISTS contact_and_applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id UUID NOT NULL REFERENCES tenants(id) ON DELETE CASCADE,
    submission_type VARCHAR(40) NOT NULL CHECK (submission_type IN ('CONTACT', 'CAREER_APPLY', 'TECHNICIAN_APPLY')),
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255),
    phone VARCHAR(40),
    location VARCHAR(255),
    subject_or_role VARCHAR(255),
    message TEXT,
    payload JSONB NOT NULL DEFAULT '{}'::jsonb,
    status VARCHAR(30) NOT NULL DEFAULT 'RECEIVED' CHECK (status IN ('RECEIVED', 'IN_REVIEW', 'RESOLVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

ALTER TABLE contact_and_applications ENABLE ROW LEVEL SECURITY;
ALTER TABLE contact_and_applications FORCE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS tenant_isolation_policy ON contact_and_applications;
CREATE POLICY tenant_isolation_policy ON contact_and_applications
  USING (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid)
  WITH CHECK (tenant_id = NULLIF(current_setting('app.current_tenant_id', true), '')::uuid);
