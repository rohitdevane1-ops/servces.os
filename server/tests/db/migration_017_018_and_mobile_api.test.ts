import { describe, test, before, after } from 'node:test';
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import type { FastifyInstance } from 'fastify';
import {
  createEphemeralAppRole,
  seedBooking,
  seedWorld,
  startTestDb,
  type TestDb,
} from '../helpers/db.js';

describe('Migration 017/018, Security Hardening & Mobile API Integration Suite', () => {
  let db: TestDb;
  let app: FastifyInstance;
  let AuthService: typeof import('../../src/modules/auth/auth.service.js').AuthService;

  before(async () => {
    db = await startTestDb();
    process.env.DATABASE_URL = db.url;
    process.env.NODE_ENV = 'test';
    process.env.APP_DEMO_MODE = 'false';
    process.env.OUTBOX_WORKER_ENABLED = 'false';

    ({ AuthService } = await import('../../src/modules/auth/auth.service.js'));
    const { buildApp } = await import('../../src/app.js');
    app = await buildApp();
    await app.ready();
  });

  after(async () => {
    await app?.close();
    await db?.stop();
  });

  test('Migration 018 artifacts and non-superuser RLS enforcement on webhook_events (BUG-DB-001)', async () => {
    const tablesRes = await db.pool.query<{ table_name: string }>(
      `SELECT table_name FROM information_schema.tables
       WHERE table_schema = 'public' AND table_name = 'mfa_consumed_challenges'`
    );
    assert.equal(tablesRes.rows.length, 1);

    const colsRes = await db.pool.query<{ table_name: string; column_name: string }>(
      `SELECT table_name, column_name FROM information_schema.columns
       WHERE table_schema = 'public'
         AND (
           (table_name = 'user_sessions' AND column_name = 'remember_me') OR
           (table_name = 'user_mfa_credentials' AND column_name = 'last_totp_step') OR
           (table_name = 'payment_refunds' AND column_name = 'request_fingerprint') OR
           (table_name = 'provider_bonuses' AND column_name = 'request_fingerprint')
         )`
    );
    assert.equal(colsRes.rows.length, 4);

    const constraintRes = await db.pool.query<{ conname: string }>(
      `SELECT conname FROM pg_constraint WHERE conname = 'chk_promo_percent_max_100'`
    );
    assert.equal(constraintRes.rows.length, 1);

    const appRole = await createEphemeralAppRole(db.pool, db.url);
    try {
      const client = await appRole.pool.connect();
      try {
        // Without setting app.rls_unmatched_webhook_write, direct INSERT must be blocked by FORCE RLS
        await assert.rejects(
          client.query(
            `INSERT INTO webhook_events (id, provider, event_type, payload)
             VALUES ($1, 'stripe', 'charge.refunded', '{}'::jsonb)`,
            [`evt_direct_${crypto.randomBytes(4).toString('hex')}`]
          ),
          /row-level security/i
        );

        // Authorized SECURITY DEFINER helper succeeds under non-superuser role
        const evtId = `evt_helper_${crypto.randomBytes(4).toString('hex')}`;
        await client.query(
          `SELECT rls_record_unmatched_webhook_event($1, 'stripe', 'charge.refunded', '{}'::jsonb)`,
          [evtId]
        );
        const check = await db.pool.query(
          `SELECT id FROM webhook_events WHERE id = $1`,
          [evtId]
        );
        assert.equal(check.rows.length, 1);
      } finally {
        client.release();
      }
    } finally {
      await appRole.cleanup();
    }
  });

  test('DOM-BE-01: Booking creation updates users.phone and list returns IDs/coords without customer_safety_pin', async () => {
    const w = await seedWorld(db.pool, 'bk-cust-phone');
    const custToken = AuthService.generateAccessToken({
      id: w.customerId,
      email: 'cust@bk-cust-phone.test',
      role: 'CUSTOMER',
      tenantId: w.tenantId,
    });

    const createRes = await app.inject({
      method: 'POST',
      url: '/api/v1/bookings',
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
      payload: {
        serviceId: w.serviceId,
        customerPhone: '+971501234567',
        addressText: '101 Marina Blvd, Apt 4B',
        city: 'Dubai',
        state: 'DU',
        postalCode: '00000',
        latitude: 25.0801,
        longitude: 55.1403,
        accessInstructions: 'Call gate security 4B',
        priority: 'STANDARD',
      },
    });
    assert.equal(createRes.statusCode, 202, createRes.body);

    const userRow = await db.pool.query<{ phone: string | null }>(
      `SELECT phone FROM users WHERE id = $1`,
      [w.customerId]
    );
    assert.equal(userRow.rows[0]?.phone, '+971501234567');

    const listRes = await app.inject({
      method: 'GET',
      url: '/api/v1/bookings',
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(listRes.statusCode, 200, listRes.body);
    const items = listRes.json().data;
    assert.ok(items.length >= 1);
    const row = items[0];
    assert.equal(row.customer_id, w.customerId);
    assert.equal(row.service_id, w.serviceId);
    assert.equal(typeof row.latitude, 'number');
    assert.equal(typeof row.longitude, 'number');
    assert.equal(row.access_instructions, 'Call gate security 4B');
    assert.equal('customer_safety_pin' in row, false);
    assert.equal('customerSafetyPin' in row, false);
  });

  test('Mobile API: RBAC isolation (DOM-SEC-01/02), AMC PENDING_PAYMENT (FIN-07), review-tip guards (FIN-08), sorting & validation', async () => {
    const w = await seedWorld(db.pool, 'mob-sec');
    const custToken = AuthService.generateAccessToken({
      id: w.customerId,
      email: 'cust@mob-sec.test',
      role: 'CUSTOMER',
      tenantId: w.tenantId,
    });
    const techToken = AuthService.generateAccessToken({
      id: w.techId,
      email: 'tech@mob-sec.test',
      role: 'TECHNICIAN',
      tenantId: w.tenantId,
    });

    // Seed second technician with lower rating & add flagged 1-star review against first tech (must be ignored)
    const tech2Id = (
      await db.pool.query<{ id: string }>(
        `INSERT INTO users (tenant_id, email, password_hash, role, is_verified)
         VALUES ($1, 'tech2@mob-sec.test', 'x', 'TECHNICIAN', TRUE) RETURNING id`,
        [w.tenantId]
      )
    ).rows[0].id;
    await db.pool.query(
      `INSERT INTO provider_profiles (user_id, tenant_id, full_name, trade_category, is_verified, is_active)
       VALUES ($1, $2, 'Tech Two', 'PLUMBING', TRUE, TRUE)`,
      [tech2Id, w.tenantId]
    );

    const bActive = await seedBooking(db.pool, w, { status: 'ASSIGNED', totalCents: 10500 });
    const bDone = await seedBooking(db.pool, w, { status: 'COMPLETED', totalCents: 10500 });
    await db.pool.query(
      `UPDATE invoices SET tax_total_cents = 500, commission_bps_snapshot = 1500, status = 'PAID' WHERE id = $1`,
      [bDone.invoiceId]
    );
    await db.pool.query(
      `UPDATE payment_transactions SET status = 'SUCCEEDED', captured_amount_cents = 10500 WHERE id = $1`,
      [bDone.txId]
    );

    // Booking for tech2 with a visible 2-star review so tech1 (5-star) sorts above tech2
    const bTech2 = await db.pool.query<{ id: string }>(
      `INSERT INTO bookings (tenant_id, booking_reference, customer_id, service_id, address_id, status, scheduled_start, assigned_provider_id)
       SELECT $1, 'SVC-TECH2-1', $2, $3, address_id, 'COMPLETED', NOW(), $4
       FROM bookings WHERE id = $5 RETURNING id`,
      [w.tenantId, w.customerId, w.serviceId, tech2Id, bDone.bookingId]
    );
    await db.pool.query(
      `INSERT INTO customer_reviews (tenant_id, booking_id, customer_id, provider_id, rating, is_public, moderation_flagged)
       VALUES ($1, $2, $3, $4, 2, TRUE, FALSE)`,
      [w.tenantId, bTech2.rows[0].id, w.customerId, tech2Id]
    );

    // 1. RBAC isolation (DOM-SEC-01 / DOM-SEC-02)
    assert.equal(
      (await app.inject({ method: 'GET', url: '/api/v1/mobile/tech/profile', headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId } })).statusCode,
      403
    );
    assert.equal(
      (await app.inject({ method: 'GET', url: '/api/v1/mobile/tech/weekly-report', headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId } })).statusCode,
      403
    );
    assert.equal(
      (await app.inject({ method: 'GET', url: '/api/v1/mobile/addresses', headers: { authorization: `Bearer ${techToken}`, 'x-tenant-id': w.tenantId } })).statusCode,
      403
    );
    assert.equal(
      (await app.inject({ method: 'GET', url: '/api/v1/mobile/amc-subscriptions', headers: { authorization: `Bearer ${techToken}`, 'x-tenant-id': w.tenantId } })).statusCode,
      403
    );

    // 2. FIN-07: Paid AMC plan starts in PENDING_PAYMENT with 0 visits
    const planId = (
      await db.pool.query<{ id: string }>(
        `INSERT INTO amc_plans (tenant_id, slug, name, category, price_cents, original_price_cents, duration_months, total_visits)
         VALUES ($1, 'gold-annual', 'Gold Annual', 'HVAC', 49900, 59900, 12, 6) RETURNING id`,
        [w.tenantId]
      )
    ).rows[0].id;
    const amcRes = await app.inject({
      method: 'POST',
      url: '/api/v1/mobile/amc-subscriptions',
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
      payload: { planId },
    });
    assert.equal(amcRes.statusCode, 201, amcRes.body);
    assert.equal(amcRes.json().data.status, 'PENDING_PAYMENT');
    assert.equal(amcRes.json().data.remainingVisits, 0);
    assert.equal(amcRes.json().data.paymentRequired, true);

    // 3. FIN-08: review-tip rejects active booking, rejects unpaid tip > 0, succeeds on COMPLETED with tipCents=0 & syncs customer_reviews
    const activeReviewRes = await app.inject({
      method: 'POST',
      url: `/api/v1/mobile/bookings/${bActive.bookingId}/review-tip`,
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
      payload: { overallRating: 5, tipCents: 0 },
    });
    assert.equal(activeReviewRes.statusCode, 409, activeReviewRes.body);

    const unpaidTipRes = await app.inject({
      method: 'POST',
      url: `/api/v1/mobile/bookings/${bDone.bookingId}/review-tip`,
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
      payload: { overallRating: 5, tipCents: 500 },
    });
    assert.equal(unpaidTipRes.statusCode, 422, unpaidTipRes.body);

    const okReviewRes = await app.inject({
      method: 'POST',
      url: `/api/v1/mobile/bookings/${bDone.bookingId}/review-tip`,
      headers: { authorization: `Bearer ${custToken}`, 'x-tenant-id': w.tenantId },
      payload: { overallRating: 5, reviewText: 'Spotless work', tipCents: 0 },
    });
    assert.equal(okReviewRes.statusCode, 200, okReviewRes.body);

    const syncedReview = await db.pool.query<{ rating: number; is_public: boolean }>(
      `SELECT rating, is_public FROM customer_reviews WHERE booking_id = $1`,
      [bDone.bookingId]
    );
    assert.equal(syncedReview.rows.length, 1);
    assert.equal(syncedReview.rows[0].rating, 5);
    assert.equal(syncedReview.rows[0].is_public, true);

    // 4. DOM-BE-02: GET /technicians sorted by avgRating DESC and excludes flagged reviews
    const flaggedBooking = await seedBooking(db.pool, w, { status: 'COMPLETED', totalCents: 10000 });
    await db.pool.query(
      `INSERT INTO customer_reviews (tenant_id, booking_id, customer_id, provider_id, rating, is_public, moderation_flagged)
       VALUES ($1, $2, $3, $4, 1, TRUE, TRUE)`,
      [w.tenantId, flaggedBooking.bookingId, w.customerId, w.techId]
    );
    const techListRes = await app.inject({
      method: 'GET',
      url: '/api/v1/mobile/technicians',
      headers: { 'x-tenant-id': w.tenantId },
    });
    assert.equal(techListRes.statusCode, 200, techListRes.body);
    const techs = techListRes.json().data.technicians as Array<{ id: string; avgRating: number }>;
    assert.equal(techs.length, 2);
    assert.equal(techs[0].id, w.techId);
    assert.equal(techs[0].avgRating, 5);

    // 5. Offers validation: rejects negative/NaN orderCents and clamps fixed discount <= orderCents
    await db.pool.query(
      `INSERT INTO promo_offers (tenant_id, code, title, subtitle, discount_type, discount_value, max_discount_cents, min_order_cents)
       VALUES ($1, 'SAVE500', 'Flat 500 Off', 'Test offer subtitle', 'FLAT_CENTS', 5000, 0, 100)`,
      [w.tenantId]
    );
    const badOfferRes = await app.inject({
      method: 'POST',
      url: '/api/v1/mobile/offers/validate',
      headers: { 'x-tenant-id': w.tenantId },
      payload: { code: 'SAVE500', orderCents: -50 },
    });
    assert.equal(badOfferRes.statusCode, 400);

    const clampedOfferRes = await app.inject({
      method: 'POST',
      url: '/api/v1/mobile/offers/validate',
      headers: { 'x-tenant-id': w.tenantId },
      payload: { code: 'SAVE500', orderCents: 1200 },
    });
    assert.equal(clampedOfferRes.statusCode, 200, clampedOfferRes.body);
    assert.equal(clampedOfferRes.json().data.discountCents, 1200);

    // 6. Weekly report returns netEarningsCents <= grossCents
    const reportRes = await app.inject({
      method: 'GET',
      url: '/api/v1/mobile/tech/weekly-report?days=7',
      headers: { authorization: `Bearer ${techToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(reportRes.statusCode, 200, reportRes.body);
    const report = reportRes.json().data;
    assert.equal(typeof report.grossCents, 'number');
    assert.equal(typeof report.netEarningsCents, 'number');
    assert.ok(report.grossCents >= 10500);
    assert.ok(report.netEarningsCents <= report.grossCents);
  });

  test('CORE-SEC-03, UUID validation, and FIN-04 bonus idempotency + reconciliation escrow check', async () => {
    const w = await seedWorld(db.pool, 'sec-fin');
    const adminToken = AuthService.generateAccessToken({
      id: w.adminId,
      email: 'admin@sec-fin.test',
      role: 'ADMIN',
      tenantId: w.tenantId,
    });

    // 1. CORE-SEC-03: Revoked or locked session invalidates token carrying sessionId
    const sid = crypto.randomUUID();
    await db.pool.query(
      `INSERT INTO user_sessions (id, tenant_id, user_id, refresh_token_hash, expires_at)
       VALUES ($1, $2, $3, $4, NOW() + INTERVAL '1 hour')`,
      [sid, w.tenantId, w.customerId, crypto.randomBytes(32).toString('hex')]
    );
    const sidToken = AuthService.generateAccessToken({
      id: w.customerId,
      email: 'cust@sec-fin.test',
      role: 'CUSTOMER',
      tenantId: w.tenantId,
      sessionId: sid,
    });
    const okBefore = await app.inject({
      method: 'GET',
      url: '/api/v1/mobile/wallet',
      headers: { authorization: `Bearer ${sidToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(okBefore.statusCode, 200);

    await db.pool.query(`UPDATE user_sessions SET locked_at = NOW() WHERE id = $1`, [sid]);
    const lockedRes = await app.inject({
      method: 'GET',
      url: '/api/v1/mobile/wallet',
      headers: { authorization: `Bearer ${sidToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(lockedRes.statusCode, 423);

    await db.pool.query(`UPDATE user_sessions SET locked_at = NULL, revoked_at = NOW() WHERE id = $1`, [sid]);
    const revokedRes = await app.inject({
      method: 'GET',
      url: '/api/v1/mobile/wallet',
      headers: { authorization: `Bearer ${sidToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(revokedRes.statusCode, 401);

    // 2. Malformed UUID parameter checks return 400 across domain routes
    for (const badUrl of [
      '/api/v1/bookings/not-a-uuid',
      '/api/v1/crm/customers/not-a-uuid',
      '/api/v1/support/tickets/not-a-uuid',
    ]) {
      const r = await app.inject({
        method: 'GET',
        url: badUrl,
        headers: { authorization: `Bearer ${adminToken}`, 'x-tenant-id': w.tenantId },
      });
      assert.equal(r.statusCode, 400, `${badUrl} should reject malformed UUID with 400, got ${r.statusCode}`);
    }

    // 3. FIN-04: Bonus idempotency replay & payload mismatch + reconciliation escrow check
    const idemKey = `bonus-idem-${crypto.randomUUID()}`;
    const firstBonus = await app.inject({
      method: 'POST',
      url: '/api/v1/finances/bonuses',
      headers: {
        authorization: `Bearer ${adminToken}`,
        'x-tenant-id': w.tenantId,
        'idempotency-key': idemKey,
      },
      payload: { providerId: w.techId, amountCents: 2000, reason: 'Weekend rush bonus' },
    });
    assert.equal(firstBonus.statusCode, 201, firstBonus.body);

    const replayBonus = await app.inject({
      method: 'POST',
      url: '/api/v1/finances/bonuses',
      headers: {
        authorization: `Bearer ${adminToken}`,
        'x-tenant-id': w.tenantId,
        'idempotency-key': idemKey,
      },
      payload: { providerId: w.techId, amountCents: 2000, reason: 'Weekend rush bonus' },
    });
    assert.equal(replayBonus.statusCode, 200, replayBonus.body);
    assert.equal(replayBonus.json().data.idempotent, true);

    const mismatchBonus = await app.inject({
      method: 'POST',
      url: '/api/v1/finances/bonuses',
      headers: {
        authorization: `Bearer ${adminToken}`,
        'x-tenant-id': w.tenantId,
        'idempotency-key': idemKey,
      },
      payload: { providerId: w.techId, amountCents: 9999, reason: 'Weekend rush bonus' },
    });
    assert.equal(mismatchBonus.statusCode, 409, mismatchBonus.body);

    const reconRes = await app.inject({
      method: 'GET',
      url: '/api/v1/finances/reconciliation-report',
      headers: { authorization: `Bearer ${adminToken}`, 'x-tenant-id': w.tenantId },
    });
    assert.equal(reconRes.statusCode, 200, reconRes.body);
    assert.equal(typeof reconRes.json().data.escrowImbalancesCount, 'number');
  });
});
