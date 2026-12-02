import pg from 'pg';
import crypto from 'node:crypto';
import dotenv from 'dotenv';
import path from 'node:path';
import { AuthService } from '../modules/auth/auth.service.js';
import { migrateUp } from './migrate.js';
import { resolveSslConfig } from './pool.js';

dotenv.config({ path: path.resolve(process.cwd(), '../.env') });
dotenv.config();

const METRO_ZONES = [
  { area: 'Downtown Metro', address: '120 Congress Ave, Suite 400', lat: 30.2672, lng: -97.7431 },
  { area: 'Northside Heights', address: '4800 Burnet Rd, Bldg C', lat: 30.3192, lng: -97.7392 },
  { area: 'Westlake District', address: '3200 Bee Caves Rd, Unit 12', lat: 30.2896, lng: -97.8075 },
  { area: 'Harbor View', address: '910 S Lakeshore Blvd, Apt 204', lat: 30.2442, lng: -97.7215 },
  { area: 'Oakridge Park', address: '6500 Oakridge Pkwy, Suite 8B', lat: 30.2289, lng: -97.7724 },
];

const DEMO_SERVICES = [
  { catSlug: 'hvac-ac', name: 'Split AC Deep Cleaning', slug: 'split-ac-deep-cleaning', priceUsd: 180, duration: 75 },
  { catSlug: 'plumbing', name: 'Emergency Plumbing Repair', slug: 'emergency-plumbing-repair', priceUsd: 150, duration: 60 },
  { catSlug: 'electrical', name: 'Electrical Safety Inspection', slug: 'electrical-safety-inspection', priceUsd: 250, duration: 90 },
  { catSlug: 'hvac-ac', name: 'AC Duct Sanitization & Coil Wash', slug: 'ac-duct-sanitization', priceUsd: 320, duration: 120 },
  { catSlug: 'cleaning', name: 'Deep Home Cleaning (4BR)', slug: 'deep-villa-cleaning', priceUsd: 450, duration: 180 },
  { catSlug: 'plumbing', name: 'Water Heater Repair & Descaling', slug: 'water-heater-repair', priceUsd: 220, duration: 75 },
  { catSlug: 'electrical', name: 'Smart Door Lock Installation', slug: 'smart-lock-installation', priceUsd: 290, duration: 60 },
  { catSlug: 'cleaning', name: 'Pest Control & Prevention', slug: 'pest-control-treatment', priceUsd: 195, duration: 60 },
  { catSlug: 'plumbing', name: 'Thermal Water Leak Detection', slug: 'thermal-leak-detection', priceUsd: 210, duration: 60 },
  { catSlug: 'hvac-ac', name: 'HVAC Chiller & Air Handler Service', slug: 'chiller-maintenance', priceUsd: 380, duration: 120 },
  { catSlug: 'appliances', name: 'Kitchen Appliance Diagnostics & Repair', slug: 'appliance-repair', priceUsd: 175, duration: 60 },
  { catSlug: 'appliances', name: 'Interior Painting & Wall Touch-Up', slug: 'painting-touch-up', priceUsd: 340, duration: 150 },
];

const DEMO_TECHNICIANS = [
  { name: 'Ryan Cooper', email: 'tech@demo.serviceos.app', trade: 'HVAC & AC', rateUsd: 95, rating: 4.9, zoneIdx: 0 },
  { name: 'Marcus Reid', email: 'marcus.tech@demo.serviceos.app', trade: 'Plumbing', rateUsd: 85, rating: 4.8, zoneIdx: 1 },
  { name: 'Ethan Clark', email: 'ethan.tech@demo.serviceos.app', trade: 'Electrical', rateUsd: 110, rating: 4.9, zoneIdx: 2 },
  { name: 'Noah Hayes', email: 'noah.tech@demo.serviceos.app', trade: 'HVAC & AC', rateUsd: 90, rating: 4.7, zoneIdx: 3 },
  { name: 'Lucas Reed', email: 'lucas.tech@demo.serviceos.app', trade: 'Appliances', rateUsd: 80, rating: 4.8, zoneIdx: 4 },
  { name: 'Liam Parker', email: 'liam.tech@demo.serviceos.app', trade: 'Plumbing', rateUsd: 85, rating: 4.9, zoneIdx: 0 },
  { name: 'Mason Ross', email: 'mason.tech@demo.serviceos.app', trade: 'Electrical', rateUsd: 105, rating: 4.8, zoneIdx: 1 },
  { name: 'Owen Kelly', email: 'owen.tech@demo.serviceos.app', trade: 'Cleaning & Pest', rateUsd: 75, rating: 4.7, zoneIdx: 2 },
  { name: 'Caleb Foster', email: 'caleb.tech@demo.serviceos.app', trade: 'HVAC & AC', rateUsd: 95, rating: 4.9, zoneIdx: 3 },
  { name: 'Nathan Wright', email: 'nathan.tech@demo.serviceos.app', trade: 'Appliances', rateUsd: 80, rating: 4.8, zoneIdx: 4 },
];

export async function runDemoSeed(targetPool?: pg.Pool): Promise<{
  tenantId: string;
  servicesSeeded: number;
  techniciansSeeded: number;
  bookingsSeeded: number;
}> {
  const connectionString = process.env.DEMO_DATABASE_URL?.trim();
  if (!targetPool) {
    if (!connectionString) {
      throw new Error('DEMO_DATABASE_URL must be configured to run seed:demo (never falls back to DATABASE_URL).');
    }
    if (process.env.DATABASE_URL && connectionString === process.env.DATABASE_URL.trim()) {
      throw new Error('REFUSING seed:demo — DEMO_DATABASE_URL MUST NOT equal DATABASE_URL.');
    }
  }

  const ownsPool = !targetPool;
  const db = targetPool || new pg.Pool({ connectionString, ssl: resolveSslConfig(connectionString) });

  try {
    if (ownsPool) {
      await migrateUp(db);
    }

    const client = await db.connect();
    try {
      await client.query('BEGIN');

      // 1. Upsert Interactive Sandbox Demo Tenant (USD + 5% Sales Tax = 500 bps)
      const existingTenant = await client.query<{ id: string }>(
        `SELECT id FROM tenants WHERE slug = 'dubai-demo' LIMIT 1`
      );
      let tenantId: string;
      if (existingTenant.rows.length > 0) {
        tenantId = existingTenant.rows[0].id;
        await client.query(
          `UPDATE tenants
           SET name = 'ServiceOS Home Services',
               primary_color = '#087B59',
               currency_code = 'USD',
               currency_symbol = '$',
               timezone = 'America/Chicago',
               default_platform_commission_bps = 1500,
               default_tax_rate_bps = 500,
               country_code = 'US',
               tax_name = 'Tax',
               distance_unit = 'mi',
               default_map_lat = 30.267200,
               default_map_lng = -97.743100,
               support_phone = '+1 (800) 555-0199',
               support_whatsapp = '+15125550199',
               default_locale = 'en',
               is_active = TRUE,
               installer_completed_at = COALESCE(installer_completed_at, NOW())
           WHERE id = $1`,
          [tenantId]
        );
      } else {
        const tRes = await client.query<{ id: string }>(
          `INSERT INTO tenants (
            name, slug, primary_color, currency_code, currency_symbol, timezone,
            default_platform_commission_bps, default_tax_rate_bps,
            country_code, tax_name, distance_unit, default_map_lat, default_map_lng,
            support_phone, support_whatsapp, default_locale, is_active, installer_completed_at
          ) VALUES (
            'ServiceOS Home Services', 'dubai-demo', '#087B59', 'USD', '$', 'America/Chicago',
            1500, 500,
            'US', 'Tax', 'mi', 30.267200, -97.743100,
            '+1 (800) 555-0199', '+15125550199', 'en', TRUE, NOW()
          ) RETURNING id`
        );
        tenantId = tRes.rows[0].id;
      }

      // Bind transaction-local FORCE RLS tenant context
      await client.query(`SELECT set_config('app.current_tenant_id', $1, true)`, [tenantId]);

      // 2. Ensure Chart of Accounts (USD)
      const coa = [
        ['1010', 'Operating Cash Clearing (USD)', 'ASSET'],
        ['1020', 'Payment Gateway Escrow Clearing', 'ASSET'],
        ['2010', 'Customer Escrow Deposits Liability', 'LIABILITY'],
        ['2020', 'Technician Unpaid Payables', 'LIABILITY'],
        ['2030', 'Sales Tax / VAT Payable', 'LIABILITY'],
        ['4010', 'Platform Commission Revenue', 'REVENUE'],
        ['5010', 'Gateway Processing Expense', 'EXPENSE'],
        ['5020', 'Promotional Bonus & Incentive Expense', 'EXPENSE'],
      ];
      const accountIds: Record<string, string> = {};
      for (const [no, name, type] of coa) {
        const acc = await client.query<{ id: string }>(
          `INSERT INTO ledger_accounts (tenant_id, account_number, account_name, account_type, currency_code)
           VALUES ($1, $2, $3, $4, 'USD')
           ON CONFLICT (tenant_id, account_number) DO UPDATE SET account_name = EXCLUDED.account_name, currency_code = 'USD'
           RETURNING id`,
          [tenantId, no, name, type]
        );
        accountIds[no] = acc.rows[0].id;
      }

      // 3. Upsert CMS White-Label Config
      await client.query(
        `INSERT INTO tenant_cms_configs (tenant_id, hero_heading, hero_subheading, search_placeholder)
         VALUES ($1, 'On-Demand Home Services in 60 Mins', 'Certified HVAC, Plumbing, Electrical & Cleaning specialists with upfront USD pricing and instant escrow protection.', 'Search AC repair, plumbing, electrical...')
         ON CONFLICT (tenant_id) DO UPDATE SET
           hero_heading = EXCLUDED.hero_heading,
           hero_subheading = EXCLUDED.hero_subheading,
           search_placeholder = EXCLUDED.search_placeholder`,
        [tenantId]
      );

      const demoPasswordHash = await AuthService.hashPassword(process.env.DEMO_DEFAULT_PASSWORD || 'DubaiDemo2026!');

      const upsertUser = async (email: string, role: string): Promise<string> => {
        const res = await client.query<{ id: string }>(
          `INSERT INTO users (tenant_id, email, password_hash, role, is_active, is_verified)
           VALUES ($1, $2, $3, $4, TRUE, TRUE)
           ON CONFLICT (tenant_id, email) DO UPDATE SET is_active = TRUE, is_verified = TRUE
           RETURNING id`,
          [tenantId, email.toLowerCase(), demoPasswordHash, role]
        );
        return res.rows[0].id;
      };

      // 4. Core Demo Persona Accounts (Admin, Staff, Primary Customer + 4 Metro Residents)
      const adminId = await upsertUser('admin@demo.serviceos.app', 'ADMIN');
      await client.query(
        `INSERT INTO admin_profiles (user_id, tenant_id, full_name)
         VALUES ($1, $2, 'Daniel Carter (Demo Admin)')
         ON CONFLICT (user_id) DO UPDATE SET full_name = EXCLUDED.full_name`,
        [adminId, tenantId]
      );

      const staffId = await upsertUser('dispatch@demo.serviceos.app', 'STAFF');
      await client.query(
        `INSERT INTO staff_profiles (user_id, tenant_id, full_name, department, assigned_territory)
         VALUES ($1, $2, 'Rachel Bennett', 'Operations Dispatch Desk', 'Central Metro')
         ON CONFLICT (user_id) DO UPDATE SET full_name = EXCLUDED.full_name, department = EXCLUDED.department, assigned_territory = EXCLUDED.assigned_territory`,
        [staffId, tenantId]
      );

      const demoCustomers = [
        { email: 'customer@demo.serviceos.app', name: 'Olivia Turner', zoneIdx: 0 },
        { email: 'emily.c@demo.serviceos.app', name: 'Emily Brooks', zoneIdx: 1 },
        { email: 'claire.c@demo.serviceos.app', name: 'Claire Dawson', zoneIdx: 2 },
        { email: 'james.c@demo.serviceos.app', name: 'James Thornton', zoneIdx: 3 },
        { email: 'sophia.c@demo.serviceos.app', name: 'Sophia Miller', zoneIdx: 4 },
      ];
      const customerIds: string[] = [];
      const customerAddressIds: string[] = [];

      for (const c of demoCustomers) {
        const cid = await upsertUser(c.email, 'CUSTOMER');
        customerIds.push(cid);
        const zone = METRO_ZONES[c.zoneIdx];
        await client.query(
          `INSERT INTO customer_profiles (user_id, tenant_id, full_name, default_address_text)
           VALUES ($1, $2, $3, $4)
           ON CONFLICT (user_id) DO UPDATE SET full_name = EXCLUDED.full_name, default_address_text = EXCLUDED.default_address_text`,
          [cid, tenantId, c.name, `${zone.address}, ${zone.area}, Austin, TX`]
        );
        const existingAddr = await client.query<{ id: string }>(
          `SELECT id FROM customer_addresses WHERE customer_id = $1 AND tenant_id = $2 LIMIT 1`,
          [cid, tenantId]
        );
        if (existingAddr.rows.length > 0) {
          customerAddressIds.push(existingAddr.rows[0].id);
        } else {
          const addrRes = await client.query<{ id: string }>(
            `INSERT INTO customer_addresses (customer_id, tenant_id, address_line1, city, state_province, postal_code, location, is_default)
             VALUES ($1, $2, $3, 'Austin', 'TX', '78701', ST_SetSRID(ST_MakePoint($4, $5), 4326)::geography, TRUE)
             RETURNING id`,
            [cid, tenantId, `${zone.address}, ${zone.area}`, zone.lng, zone.lat]
          );
          customerAddressIds.push(addrRes.rows[0].id);
        }
      }

      // 5. Seed 10 Verified Technicians with Live GPS across 5 Metro Districts
      const techIds: string[] = [];
      for (let i = 0; i < DEMO_TECHNICIANS.length; i++) {
        const t = DEMO_TECHNICIANS[i];
        const tid = await upsertUser(t.email, 'TECHNICIAN');
        techIds.push(tid);
        const zone = METRO_ZONES[t.zoneIdx];
        const jitterLat = zone.lat + ((i % 3) - 1) * 0.004;
        const jitterLng = zone.lng + ((i % 2) * 2 - 1) * 0.004;

        await client.query(
          `INSERT INTO provider_profiles (
            user_id, tenant_id, full_name, trade_category, hourly_rate_cents,
            is_verified, is_active, stripe_connect_account_id, stripe_payouts_enabled
          ) VALUES ($1, $2, $3, $4, $5, TRUE, TRUE, $6, TRUE)
          ON CONFLICT (user_id) DO UPDATE
            SET full_name = EXCLUDED.full_name, is_verified = TRUE, is_active = TRUE, stripe_payouts_enabled = TRUE`,
          [tid, tenantId, t.name, t.trade, t.rateUsd * 100, `acct_demo_${i + 1}`]
        );

        await client.query(
          `INSERT INTO provider_locations (provider_id, tenant_id, location, duty_status, last_ping_at)
           VALUES ($1, $2, ST_SetSRID(ST_MakePoint($3, $4), 4326)::geography, $5, NOW())
           ON CONFLICT (provider_id) DO UPDATE
             SET location = EXCLUDED.location, duty_status = EXCLUDED.duty_status, last_ping_at = NOW()`,
          [tid, tenantId, jitterLng, jitterLat, i < 7 ? 'ONLINE' : 'EN_ROUTE']
        );
      }

      // 6. Seed 5 Categories & 12 Home Maintenance Services (Priced in USD)
      const categories = [
        { slug: 'hvac-ac', name: 'AC & HVAC Maintenance' },
        { slug: 'plumbing', name: 'Plumbing & Water Systems' },
        { slug: 'electrical', name: 'Electrical & Smart Home' },
        { slug: 'cleaning', name: 'Deep Cleaning & Pest Control' },
        { slug: 'appliances', name: 'Appliances & Handyman' },
      ];
      const catIds: Record<string, string> = {};
      for (const cat of categories) {
        const cRes = await client.query<{ id: string }>(
          `INSERT INTO service_categories (tenant_id, name, slug, is_active)
           VALUES ($1, $2, $3, TRUE)
           ON CONFLICT (tenant_id, slug) DO UPDATE SET name = EXCLUDED.name, is_active = TRUE
           RETURNING id`,
          [tenantId, cat.name, cat.slug]
        );
        catIds[cat.slug] = cRes.rows[0].id;
      }

      const serviceIds: Array<{ id: string; priceCents: number; name: string }> = [];
      for (const srv of DEMO_SERVICES) {
        const sRes = await client.query<{ id: string }>(
          `INSERT INTO services (tenant_id, category_id, name, slug, base_price_cents, estimated_duration_minutes, is_active)
           VALUES ($1, $2, $3, $4, $5, $6, TRUE)
           ON CONFLICT (tenant_id, slug) DO UPDATE SET name = EXCLUDED.name, base_price_cents = EXCLUDED.base_price_cents, is_active = TRUE
           RETURNING id`,
          [tenantId, catIds[srv.catSlug], srv.name, srv.slug, srv.priceUsd * 100, srv.duration]
        );
        serviceIds.push({ id: sRes.rows[0].id, priceCents: srv.priceUsd * 100, name: srv.name });
      }

      // 7. Seed 45 Realistic Historical Bookings across the Past 30 Days (Idempotent by booking_reference)
      let bookingsSeeded = 0;
      const existingBookings = await client.query<{ cnt: string }>(
        `SELECT COUNT(*)::text AS cnt FROM bookings WHERE tenant_id = $1 AND booking_reference LIKE 'ORD-%'`,
        [tenantId]
      );
      if (parseInt(existingBookings.rows[0].cnt, 10) < 45) {
        for (let idx = 1; idx <= 45; idx++) {
          const ref = `ORD-${String(1000 + idx)}`;
          const exists = await client.query(`SELECT 1 FROM bookings WHERE tenant_id = $1 AND booking_reference = $2`, [tenantId, ref]);
          if (exists.rows.length > 0) continue;

          const daysAgo = Math.floor(((45 - idx) / 45) * 29);
          const scheduledAt = new Date(Date.now() - daysAgo * 86400_000);
          const srv = serviceIds[idx % serviceIds.length];
          const custIdx = idx % customerIds.length;
          const techIdx = idx % techIds.length;
          const status = idx <= 34 ? 'COMPLETED' : idx <= 40 ? 'ON_SITE' : idx <= 42 ? 'EN_ROUTE' : 'REQUESTED';
          const assignedTech = status === 'REQUESTED' ? null : techIds[techIdx];
          const pin = String(1000 + ((idx * 733) % 9000));

          const bRes = await client.query<{ id: string }>(
            `INSERT INTO bookings (
              tenant_id, booking_reference, customer_id, service_id, address_id,
              assigned_provider_id, status, priority, scheduled_start, customer_safety_pin, created_at
            ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $9)
            RETURNING id`,
            [
              tenantId,
              ref,
              customerIds[custIdx],
              srv.id,
              customerAddressIds[custIdx],
              assignedTech,
              status,
              idx % 5 === 0 ? 'EMERGENCY' : 'STANDARD',
              scheduledAt,
              pin,
            ]
          );
          const bookingId = bRes.rows[0].id;

          // Server-side 5% Sales Tax invoice calculation
          const laborCents = srv.priceCents;
          const diagnosticCents = idx % 5 === 0 ? 4900 : 2000;
          const subtotalCents = laborCents + diagnosticCents;
          const taxRateBps = 500; // 5% Sales Tax
          const vatCents = Math.round((subtotalCents * taxRateBps) / 10000);
          const totalCents = subtotalCents + vatCents;
          const invStatus = status === 'COMPLETED' ? 'PAID' : 'AUTHORIZED';

          const invRes = await client.query<{ id: string }>(
            `INSERT INTO invoices (
              tenant_id, booking_id, invoice_number, labor_subtotal_cents, diagnostic_fee_cents,
              tax_rate_bps, tax_total_cents, total_amount_cents, commission_bps_snapshot, status, issued_at, paid_at
            ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, 1500, $9, $10, $11)
            RETURNING id`,
            [
              tenantId,
              bookingId,
              `INV-ORD-${String(1000 + idx)}`,
              laborCents,
              diagnosticCents,
              taxRateBps,
              vatCents,
              totalCents,
              invStatus,
              scheduledAt,
              status === 'COMPLETED' ? scheduledAt : null,
            ]
          );
          const invoiceId = invRes.rows[0].id;

          await client.query(
            `INSERT INTO invoice_items (invoice_id, description, item_type, quantity, unit_price_cents, total_cents)
             VALUES ($1, $2, 'LABOR', 1, $3, $3),
                    ($1, 'Standard Dispatch Fee', 'DIAGNOSTIC', 1, $4, $4),
                    ($1, 'Sales Tax (5.00%)', 'TAX', 1, $5, $5)`,
            [invoiceId, srv.name, laborCents, diagnosticCents, vatCents]
          );

          const txRes = await client.query<{ id: string }>(
            `INSERT INTO payment_transactions (
              tenant_id, invoice_id, stripe_payment_intent_id, idempotency_key,
              authorized_amount_cents, captured_amount_cents, currency, transaction_type, status, created_at
            ) VALUES ($1, $2, $3, $4, $5, $6, 'usd', $7, $8, $9)
            RETURNING id`,
            [
              tenantId,
              invoiceId,
              `pi_demo_${idx}_${crypto.randomBytes(3).toString('hex')}`,
              `idem_ord_${ref}`,
              totalCents,
              status === 'COMPLETED' ? totalCents : 0,
              status === 'COMPLETED' ? 'CAPTURE' : 'PRE_AUTH',
              status === 'COMPLETED' ? 'SUCCEEDED' : 'REQUIRES_CAPTURE',
              scheduledAt,
            ]
          );
          const txId = txRes.rows[0].id;

          if (status === 'COMPLETED') {
            const commissionCents = Math.round((subtotalCents * 1500) / 10000);
            const techNetCents = subtotalCents - commissionCents;
            await client.query(
              `INSERT INTO ledger_entries (tenant_id, transaction_id, posting_type, debit_account_id, credit_account_id, amount_cents, description, posted_at)
               VALUES
                 ($1, $2, 'ESCROW_CAPTURE', $3, $4, $5, $6, $9),
                 ($1, $2, 'TAX_PAYABLE', $4, $14, $15, $16, $9),
                 ($1, $2, 'PLATFORM_FEE', $4, $7, $8, $10, $9),
                 ($1, $2, 'TECH_PAYABLE', $4, $11, $12, $13, $9)
               ON CONFLICT (transaction_id, posting_type) DO NOTHING`,
              [
                tenantId,
                txId,
                accountIds['1020'],
                accountIds['2010'],
                totalCents,
                `Escrow Capture ${ref}`,
                accountIds['4010'],
                commissionCents,
                scheduledAt,
                `Platform 15% Commission ${ref}`,
                accountIds['2020'],
                techNetCents,
                `Technician Net Payable ${ref}`,
                accountIds['2030'],
                vatCents,
                `Sales Tax Liability ${ref}`,
              ]
            );

            // Seed high-trust customer review (4.7–5.0)
            const rating = idx % 3 === 0 ? 4 : 5;
            await client.query(
              `INSERT INTO customer_reviews (tenant_id, booking_id, customer_id, provider_id, rating, comment, is_public, created_at)
               VALUES ($1, $2, $3, $4, $5, $6, TRUE, $7)
               ON CONFLICT (booking_id) DO NOTHING`,
              [
                tenantId,
                bookingId,
                customerIds[custIdx],
                techIds[techIdx],
                rating,
                `Punctual and professional ${srv.name} in ${METRO_ZONES[custIdx].area}. Transparent USD itemized invoice.`,
                scheduledAt,
              ]
            );
          }

          bookingsSeeded++;
        }
      }

      // 8. Seed Promotional Bonuses in Interactive Sandbox
      const existingBonuses = await client.query<{ cnt: string }>(
        `SELECT COUNT(*)::text AS cnt FROM provider_bonuses WHERE tenant_id = $1`,
        [tenantId]
      );
      if (parseInt(existingBonuses.rows[0].cnt, 10) === 0 && techIds.length >= 3) {
        const bonusSeeds = [
          { key: 'demo_bonus_sla_1', providerId: techIds[0], amountCents: 25000, category: 'PERFORMANCE', reason: '5-Star SLA Excellence Award' },
          { key: 'demo_bonus_zero_resched_2', providerId: techIds[1], amountCents: 15000, category: 'QUALITY', reason: 'Zero-Reschedule Weekly Target' },
          { key: 'demo_bonus_emergency_speed_3', providerId: techIds[2], amountCents: 20000, category: 'EMERGENCY', reason: 'Emergency Response Speed Bonus' },
        ];
        for (const b of bonusSeeds) {
          const bIns = await client.query<{ id: string }>(
            `INSERT INTO provider_bonuses (tenant_id, provider_id, awarded_by, amount_cents, currency, category, reason, idempotency_key, status)
             VALUES ($1, $2, $3, $4, 'USD', $5, $6, $7, 'APPROVED')
             ON CONFLICT (tenant_id, idempotency_key) DO NOTHING
             RETURNING id`,
            [tenantId, b.providerId, adminId, b.amountCents, b.category, b.reason, b.key]
          );
          if (bIns.rows.length > 0) {
            await client.query(
              `INSERT INTO ledger_entries (tenant_id, bonus_id, posting_type, debit_account_id, credit_account_id, amount_cents, description)
               VALUES ($1, $2, 'BONUS_AWARD', $3, $4, $5, $6)
               ON CONFLICT DO NOTHING`,
              [tenantId, bIns.rows[0].id, accountIds['5020'], accountIds['2020'], b.amountCents, `Demo Bonus: ${b.reason}`]
            );
          }
        }
      }

      // 9. Seed Mobile 112-Screen Demo Sandbox Data (2nd DB Only)
      const primaryCustomerId = customerIds[0];
      const primaryTechId = techIds[0];

      if (primaryCustomerId && primaryTechId) {
        await client.query(
          `UPDATE provider_profiles
           SET bio = 'Certified residential and light-commercial HVAC technician specializing in diagnostics, coil cleaning, and preventive maintenance.',
               skills_json = '["AC Repair","AC Installation","Duct Cleaning","Preventive Maintenance","Cooling Diagnostics"]'::jsonb,
               service_areas_json = '["Downtown Metro","Northside Heights","Westlake District"]'::jsonb,
               languages_json = '["en","es"]'::jsonb,
               experience_years = 6,
               skill_level = 'Master Pro',
               preferred_radius_km = 25
           WHERE tenant_id = $1 AND user_id = $2`,
          [tenantId, primaryTechId]
        );

        await client.query(
          `INSERT INTO customer_family_members (tenant_id, user_id, full_name, relationship, phone, email, address_id, is_default)
           SELECT $1, $2, 'Ethan Turner', 'Brother', '+1-512-555-0144', 'ethan.family@demo.serviceos.app', $3, TRUE
           WHERE NOT EXISTS (SELECT 1 FROM customer_family_members WHERE tenant_id = $1 AND user_id = $2)`,
          [tenantId, primaryCustomerId, customerAddressIds[0] || null]
        );

        await client.query(
          `INSERT INTO customer_emergency_contacts (tenant_id, user_id, contact_name, relationship, phone, alt_phone)
           SELECT $1, $2, 'Claire Dawson', 'Spouse', '+1-512-555-0188', '+1-512-555-0189'
           WHERE NOT EXISTS (SELECT 1 FROM customer_emergency_contacts WHERE tenant_id = $1 AND user_id = $2)`,
          [tenantId, primaryCustomerId]
        );

        await client.query(
          `INSERT INTO customer_favourite_technicians (tenant_id, customer_user_id, technician_user_id)
           VALUES ($1, $2, $3), ($1, $2, $4)
           ON CONFLICT (tenant_id, customer_user_id, technician_user_id) DO NOTHING`,
          [tenantId, primaryCustomerId, techIds[0], techIds[1] || techIds[0]]
        );

        const promoSeeds = [
          { code: 'WELCOME20', title: '20% OFF First Booking', subtitle: 'Valid for new residential service orders', type: 'PERCENT', val: 20, maxCents: 6000, minCents: 7500 },
          { code: 'SAVE50', title: '$50 OFF Major Repairs', subtitle: 'Save $50 on bookings above $250', type: 'FLAT_CENTS', val: 5000, maxCents: 5000, minCents: 25000 },
          { code: 'SERVICE10', title: '10% OFF Preventive Care', subtitle: 'Enjoy 10% savings on scheduled maintenance', type: 'PERCENT', val: 10, maxCents: 4000, minCents: 5000 },
        ];
        for (const p of promoSeeds) {
          await client.query(
            `INSERT INTO promo_offers (tenant_id, code, title, subtitle, discount_type, discount_value, max_discount_cents, min_order_cents, valid_until, terms)
             VALUES ($1, $2, $3, $4, $5, $6, $7, $8, NOW() + INTERVAL '90 days', '["One-time redemption per order","Valid on eligible categories"]'::jsonb)
             ON CONFLICT (tenant_id, code) DO NOTHING`,
            [tenantId, p.code, p.title, p.subtitle, p.type, p.val, p.maxCents, p.minCents]
          );
        }

        const amcSeeds = [
          {
            slug: 'home-care-premium',
            name: 'Home Care Premium',
            category: 'Complete Home Care',
            priceCents: 29900,
            originalCents: 49900,
            visits: 8,
            popular: true,
            inclusions: ['4 AC Maintenance Visits', '2 Electrical Safety Inspections', '2 Plumbing Checkups', 'Priority Dispatch Support'],
            benefits: ['Reduce unexpected breakdowns with preventive care', 'Save up to 40% over single-visit pricing', 'Priority technician assignment'],
          },
          {
            slug: 'ac-annual-shield',
            name: 'AC & HVAC Annual Shield',
            category: 'AC Maintenance',
            priceCents: 18900,
            originalCents: 28000,
            visits: 4,
            popular: false,
            inclusions: ['4 Seasonal AC Tune-Ups', 'Filter & Coil Deep Wash', 'Thermostat Calibration'],
            benefits: ['Lower monthly cooling energy usage', 'Extended compressor lifespan'],
          },
        ];
        for (const plan of amcSeeds) {
          await client.query(
            `INSERT INTO amc_plans (tenant_id, slug, name, category, price_cents, original_price_cents, duration_months, total_visits, inclusions, benefits, exclusions, is_popular)
             VALUES ($1, $2, $3, $4, $5, $6, 12, $7, $8::jsonb, $9::jsonb, '["Spare hardware replacement parts billed separately"]'::jsonb, $10)
             ON CONFLICT (tenant_id, slug) DO NOTHING`,
            [tenantId, plan.slug, plan.name, plan.category, plan.priceCents, plan.originalCents, plan.visits, JSON.stringify(plan.inclusions), JSON.stringify(plan.benefits), plan.popular]
          );
        }

        await client.query(
          `INSERT INTO referral_records (tenant_id, referrer_user_id, referrer_role, referral_code, referred_name, status, reward_cents)
           SELECT $1, $2, 'CUSTOMER', 'OLIVIA25', 'Emily Brooks', 'CREDITED', 2500
           WHERE NOT EXISTS (SELECT 1 FROM referral_records WHERE tenant_id = $1 AND referrer_user_id = $2)`,
          [tenantId, primaryCustomerId]
        );
        await client.query(
          `INSERT INTO referral_records (tenant_id, referrer_user_id, referrer_role, referral_code, referred_name, status, reward_cents)
           SELECT $1, $2, 'TECHNICIAN', 'RYANPRO50', 'Marcus Reid', 'CREDITED', 5000
           WHERE NOT EXISTS (SELECT 1 FROM referral_records WHERE tenant_id = $1 AND referrer_user_id = $2)`,
          [tenantId, primaryTechId]
        );

        await client.query(
          `INSERT INTO app_notifications (tenant_id, user_id, role, category, title, body, is_urgent)
           SELECT $1, $2, 'CUSTOMER', 'Bookings', 'Technician On The Way', 'Ryan Cooper is en route to your scheduled service address.', FALSE
           WHERE NOT EXISTS (SELECT 1 FROM app_notifications WHERE tenant_id = $1 AND user_id = $2)`,
          [tenantId, primaryCustomerId]
        );
        await client.query(
          `INSERT INTO app_notifications (tenant_id, user_id, role, category, title, body, is_urgent)
           SELECT $1, $2, 'TECHNICIAN', 'Jobs', 'New Job Request Near You', 'Split AC Deep Cleaning in Downtown Metro — respond within 60 seconds.', TRUE
           WHERE NOT EXISTS (SELECT 1 FROM app_notifications WHERE tenant_id = $1 AND user_id = $2)`,
          [tenantId, primaryTechId]
        );

        await client.query(
          `INSERT INTO technician_work_gallery (tenant_id, technician_user_id, title, category, location_label, description, views_count, likes_count)
           SELECT $1, $2, 'Split AC Coil & Airflow Overhaul', 'AC & HVAC Maintenance', 'Downtown Metro', 'Completed deep coil cleaning, drain flush, and airflow calibration.', 142, 38
           WHERE NOT EXISTS (SELECT 1 FROM technician_work_gallery WHERE tenant_id = $1 AND technician_user_id = $2)`,
          [tenantId, primaryTechId]
        );

        const docSeeds = [
          { group: 'Identity Verification', type: 'Government Photo ID', status: 'VERIFIED' },
          { group: 'Professional Documents', type: 'HVAC Trade Certification', status: 'VERIFIED' },
          { group: 'Bank Verification', type: 'Payout Bank Verification', status: 'VERIFIED' },
        ];
        for (const doc of docSeeds) {
          await client.query(
            `INSERT INTO technician_documents (tenant_id, technician_user_id, doc_group, doc_type, status)
             VALUES ($1, $2, $3, $4, $5)
             ON CONFLICT (tenant_id, technician_user_id, doc_type) DO NOTHING`,
            [tenantId, primaryTechId, doc.group, doc.type, doc.status]
          );
        }

        await client.query(
          `INSERT INTO technician_leave_requests (tenant_id, technician_user_id, leave_type, start_date, end_date, reason, status)
           SELECT $1, $2, 'FULL_DAY', (CURRENT_DATE + 7), (CURRENT_DATE + 7), 'Personal Work', 'APPROVED'
           WHERE NOT EXISTS (SELECT 1 FROM technician_leave_requests WHERE tenant_id = $1 AND technician_user_id = $2)`,
          [tenantId, primaryTechId]
        );

        await client.query(
          `INSERT INTO technician_warranty_claims (tenant_id, technician_user_id, issue_summary, description, status, warranty_days)
           SELECT $1, $2, 'Cooling efficiency check within 30-day warranty', 'Customer requested follow-up inspection on thermostat calibration.', 'UNDER_REVIEW', 30
           WHERE NOT EXISTS (SELECT 1 FROM technician_warranty_claims WHERE tenant_id = $1 AND technician_user_id = $2)`,
          [tenantId, primaryTechId]
        );

        const incSeeds = [
          { slug: 'ten-jobs-bonus', title: 'Complete 10 Jobs This Week', target: 10, bonus: 7500, rating: 4.7, period: 'Weekly Campaign' },
          { slug: 'five-star-sla', title: 'Maintain 4.8+ Customer Rating', target: 20, bonus: 15000, rating: 4.8, period: 'Monthly Excellence' },
        ];
        for (const inc of incSeeds) {
          await client.query(
            `INSERT INTO technician_incentives (tenant_id, slug, title, target_jobs, bonus_cents, min_rating, period_label)
             VALUES ($1, $2, $3, $4, $5, $6, $7)
             ON CONFLICT (tenant_id, slug) DO NOTHING`,
            [tenantId, inc.slug, inc.title, inc.target, inc.bonus, inc.rating, inc.period]
          );
        }

        const cmsSeeds = [
          { type: 'FAQ', slug: 'faq-track-tech', cat: 'Bookings & Services', title: 'How do I track my technician in real time?', body: 'Open My Bookings and tap Live Dispatch Radar on any active booking to view technician progress and arrival updates.', order: 1 },
          { type: 'FAQ', slug: 'faq-cancel-booking', cat: 'Payments & Refunds', title: 'How can I cancel or reschedule a booking?', body: 'Go to Booking Details and choose Reschedule or Cancel Booking. Eligible pre-dispatch cancellations are refunded automatically.', order: 2 },
          { type: 'FAQ', slug: 'faq-warranty', cat: 'Safety & Support', title: 'How does the service workmanship warranty work?', body: 'Completed bookings include a documented service warranty window shown on your completion summary and digital receipt.', order: 3 },
          { type: 'BLOG', slug: 'blog-ac-signs', cat: 'AC Care', title: '5 Signs Your Air Conditioner Needs Preventive Servicing', subtitle: 'Early warning signs that save energy and prevent compressor failure.', body: 'Warm airflow, unusual fan noise, musty vent odors, moisture leaks, and rising electricity bills are the top five indicators your AC unit needs inspection and coil cleaning.', order: 1 },
          { type: 'BLOG', slug: 'blog-electrical-safety', cat: 'Electrical Safety', title: 'Home Electrical Panel Safety Checklist', subtitle: 'Simple seasonal checks every homeowner should know.', body: 'Inspect breaker labels, test GFCI outlets monthly, avoid overloaded power strips, and schedule a certified electrician whenever outlets feel warm.', order: 2 },
          { type: 'CAREER', slug: 'career-dispatch-lead', cat: 'Operations', title: 'Dispatch Operations Specialist', subtitle: 'Central Metro • Full Time', body: 'Coordinate live field service dispatch, support technicians, and maintain high on-time arrival standards across metro territories.', order: 1 },
          { type: 'CAREER', slug: 'career-support-exec', cat: 'Customer Experience', title: 'Customer Support Executive', subtitle: 'Remote / Metro • Full Time', body: 'Resolve customer booking enquiries, warranty follow-ups, and billing questions with empathy and speed.', order: 2 },
          { type: 'TESTIMONIAL', slug: 'rev-olivia', cat: 'AC & HVAC Maintenance', title: 'Olivia Turner', subtitle: '5.0 ★ Verified Customer', body: 'Upfront pricing, punctual technician arrival, and a clean itemized invoice right in the app.', order: 1 },
          { type: 'TESTIMONIAL', slug: 'rev-james', cat: 'Plumbing & Water Systems', title: 'James Thornton', subtitle: '4.9 ★ Verified Customer', body: 'Booked an emergency leak repair in under a minute and tracked the technician all the way to my door.', order: 2 },
          { type: 'LEGAL_TERMS', slug: 'terms-overview', cat: 'Overview', title: '1. Platform Services & Bookings', body: 'ServicePro OS connects customers with independent verified service professionals and provides transparent quoting, scheduling, and escrow-protected payment processing.', order: 1 },
          { type: 'LEGAL_TERMS', slug: 'terms-cancellations', cat: 'Payments', title: '2. Bookings, Cancellations & Refunds', body: 'Bookings may be cancelled or rescheduled prior to technician dispatch subject to configured tenant cancellation policies. Approved refunds return to the original payment method.', order: 2 },
          { type: 'LEGAL_PRIVACY', slug: 'privacy-data-use', cat: 'Overview', title: '1. Information We Collect & Purpose', body: 'We collect account contact details, service addresses, and booking telemetry solely to fulfill requested home services, enable live dispatch, and secure payments.', order: 1 },
          { type: 'LEGAL_PRIVACY', slug: 'privacy-rights', cat: 'Your Rights', title: '2. Data Security & Account Rights', body: 'All tenant records are protected with PostgreSQL Row-Level Security and encrypted credential storage. You may update your profile or request account assistance anytime.', order: 2 },
        ];
        for (const item of cmsSeeds) {
          await client.query(
            `INSERT INTO cms_content_items (tenant_id, content_type, slug, category, title, subtitle, body, sort_order)
             VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
             ON CONFLICT (tenant_id, content_type, slug) DO NOTHING`,
            [tenantId, item.type, item.slug, item.cat, item.title, (item as any).subtitle || null, item.body, item.order]
          );
        }
      }

      await client.query('COMMIT');
      console.log(`✅ [seed:demo] Interactive Sandbox seeded successfully!`);
      console.log(`   Tenant: ServiceOS Home Services (USD, 5% Sales Tax, America/Chicago)`);
      console.log(`   Demo Logins: admin@demo.serviceos.app / customer@demo.serviceos.app / tech@demo.serviceos.app`);
      console.log(`   Services: ${serviceIds.length} | Verified Technicians: ${techIds.length} | New Bookings Seeded: ${bookingsSeeded}`);
      return {
        tenantId,
        servicesSeeded: serviceIds.length,
        techniciansSeeded: techIds.length,
        bookingsSeeded,
      };
    } catch (err) {
      await client.query('ROLLBACK');
      throw err;
    } finally {
      client.release();
    }
  } finally {
    if (ownsPool) {
      await db.end();
    }
  }
}

const isDirectRun = process.argv[1] && path.resolve(process.argv[1]).includes('seed-demo');
if (isDirectRun) {
  runDemoSeed()
    .then(() => process.exit(0))
    .catch((err) => {
      console.error('❌ [seed:demo] Failed:', err);
      process.exit(1);
    });
}
