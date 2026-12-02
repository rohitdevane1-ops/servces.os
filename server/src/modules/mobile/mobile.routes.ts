import { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { tenantQuery, withTenantTransaction } from '../../database/pool.js';
import { successResponse, errorResponse } from '../../types/envelope.js';
import { authenticate, requireRole } from '../../middleware/rbac.js';
import { verifyCaptcha } from '../../middleware/captcha.js';
import { safeMediaUrlSchema } from '../../utils/urlValidator.js';
import {
  normalizeStoredMediaUrl,
  normalizeStoredMediaUrls,
  signStoredMediaUrl,
  signStoredMediaUrls,
} from '../../utils/mediaSigning.js';
import { computeTaxAndCommissionSplit } from '../finances/ledgerMath.js';

const UUID_REGEX = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const addressSchema = z.object({
  label: z.string().trim().min(1).max(40).default('Home'),
  addressLine1: z.string().trim().min(3).max(255),
  addressLine2: z.string().trim().max(255).optional().nullable(),
  landmark: z.string().trim().max(255).optional().nullable(),
  city: z.string().trim().min(1).max(100),
  stateProvince: z.string().trim().min(1).max(100),
  postalCode: z.string().trim().min(2).max(20),
  latitude: z.number().min(-90).max(90).optional().default(0),
  longitude: z.number().min(-180).max(180).optional().default(0),
  isDefault: z.boolean().optional().default(false),
});

const familyMemberSchema = z.object({
  fullName: z.string().trim().min(2).max(255),
  relationship: z.string().trim().min(1).max(60),
  phone: z.string().trim().min(5).max(40),
  email: z.string().trim().email().optional().nullable().or(z.literal('')),
  addressId: z.string().uuid().optional().nullable(),
  isDefault: z.boolean().optional().default(false),
});

const emergencyContactSchema = z.object({
  contactName: z.string().trim().min(2).max(255),
  relationship: z.string().trim().min(1).max(60),
  phone: z.string().trim().min(5).max(40),
  altPhone: z.string().trim().max(40).optional().nullable(),
  prefs: z.record(z.string(), z.boolean()).optional(),
});

const reviewTipSchema = z.object({
  overallRating: z.number().int().min(1).max(5),
  qualityRating: z.number().int().min(1).max(5).optional(),
  professionalismRating: z.number().int().min(1).max(5).optional(),
  punctualityRating: z.number().int().min(1).max(5).optional(),
  communicationRating: z.number().int().min(1).max(5).optional(),
  reviewText: z.string().max(2000).optional().nullable(),
  tipCents: z.number().int().min(0).max(500000).optional().default(0),
});

const leaveSchema = z.object({
  leaveType: z.enum(['FULL_DAY', 'MULTIPLE_DAYS', 'TEMPORARY_BREAK']),
  startDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  endDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/),
  reason: z.string().trim().min(2).max(120),
});

const gallerySchema = z.object({
  title: z.string().trim().min(2).max(200),
  category: z.string().trim().min(2).max(100),
  locationLabel: z.string().trim().max(180).optional().nullable(),
  description: z.string().max(2000).optional().nullable(),
  photoUrls: z.array(safeMediaUrlSchema).max(10).default([]),
  isPublic: z.boolean().optional().default(true),
});

const techDocSchema = z.object({
  docGroup: z.string().trim().min(2).max(60),
  docType: z.string().trim().min(2).max(120),
  fileUrl: safeMediaUrlSchema.optional().nullable(),
  expiresAt: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional().nullable(),
});

const warrantyClaimSchema = z.object({
  bookingId: z.string().uuid().optional().nullable(),
  issueSummary: z.string().trim().min(3).max(255),
  description: z.string().trim().min(5).max(3000),
  evidenceUrls: z.array(safeMediaUrlSchema).max(10).default([]),
});

const submissionSchema = z.object({
  submissionType: z.enum(['CONTACT', 'CAREER_APPLY', 'TECHNICIAN_APPLY']),
  fullName: z.string().trim().min(2).max(255),
  email: z.string().trim().email().optional().nullable().or(z.literal('')),
  phone: z.string().trim().max(40).optional().nullable(),
  location: z.string().trim().max(255).optional().nullable(),
  subjectOrRole: z.string().trim().max(255).optional().nullable(),
  message: z.string().trim().max(4000).optional().nullable(),
  payload: z.record(z.string().max(64), z.union([z.string().max(500), z.number(), z.boolean(), z.null()])).optional().default({}),
});

const offerValidateSchema = z.object({
  code: z.string().trim().min(1).max(40),
  orderCents: z.number().int().min(0).max(100_000_000).default(0),
});

const amcSubscriptionCreateSchema = z.object({
  planId: z.string().uuid(),
  addressId: z.string().uuid().optional().nullable(),
});

const techProfileUpdateSchema = z.object({
  fullName: z.string().trim().min(2).max(150).optional(),
  bio: z.string().trim().max(1000).optional().nullable(),
  experienceYears: z.number().int().min(0).max(80).optional(),
  skillLevel: z.string().trim().min(1).max(40).optional(),
  skills: z.array(z.string().trim().min(1).max(80)).max(30).optional(),
  serviceAreas: z.array(z.string().trim().min(1).max(80)).max(30).optional(),
  languages: z.array(z.string().trim().min(1).max(40)).max(20).optional(),
  preferredRadiusKm: z.number().int().min(1).max(500).optional(),
  emergencyAlertsEnabled: z.boolean().optional(),
});

export async function mobileRoutes(fastify: FastifyInstance) {
  // ============================================================================
  // PUBLIC / TENANT-SCOPED CMS CONTENT & APPLICATION SUBMISSIONS
  // ============================================================================
  fastify.get('/content/:type', async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const rawType = String((request.params as any).type || '').toUpperCase();
    const allowed = ['FAQ', 'BLOG', 'CAREER', 'TESTIMONIAL', 'LEGAL_TERMS', 'LEGAL_PRIVACY'];
    if (!allowed.includes(rawType)) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Unsupported content type.', requestId));
    }

    const res = await tenantQuery(
      `SELECT id, content_type AS "contentType", slug, category, title, subtitle, body, metadata, sort_order AS "sortOrder", created_at AS "createdAt"
       FROM cms_content_items
       WHERE tenant_id = $1 AND content_type = $2 AND is_active = TRUE
       ORDER BY sort_order ASC, created_at DESC`,
      [tenantId, rawType],
      tenantId
    );
    return reply.status(200).send(successResponse({ items: res.rows }, requestId));
  });

  fastify.post('/submissions', {
    config: { rateLimit: { max: 5, timeWindow: '15 minutes' } },
    preHandler: [verifyCaptcha],
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const parsed = submissionSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Please complete all required form fields.', requestId));
    }
    const d = parsed.data;
    const serializedPayload = JSON.stringify(d.payload || {});
    if (serializedPayload.length > 4096) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Submission payload exceeds 4KB limit.', requestId));
    }
    const res = await tenantQuery(
      `INSERT INTO contact_and_applications (
        tenant_id, submission_type, full_name, email, phone, location, subject_or_role, message, payload
      ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9::jsonb)
      RETURNING id, submission_type AS "submissionType", status, created_at AS "createdAt"`,
      [
        tenantId,
        d.submissionType,
        d.fullName,
        d.email || null,
        d.phone || null,
        d.location || null,
        d.subjectOrRole || null,
        d.message || null,
        serializedPayload,
      ],
      tenantId
    );
    return reply.status(201).send(successResponse(res.rows[0], requestId));
  });

  // ============================================================================
  // PUBLIC / DISCOVERY: PROMO OFFERS, AMC PLANS & VERIFIED TECHNICIAN PROFILES
  // ============================================================================
  fastify.get('/offers', async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const res = await tenantQuery(
      `SELECT id, code, title, subtitle, discount_type AS "discountType", discount_value AS "discountValue",
              max_discount_cents AS "maxDiscountCents", min_order_cents AS "minOrderCents",
              valid_until AS "validUntil", applicable_categories AS "applicableCategories", terms
       FROM promo_offers
       WHERE tenant_id = $1 AND is_active = TRUE AND (valid_until IS NULL OR valid_until > NOW())
       ORDER BY created_at DESC`,
      [tenantId],
      tenantId
    );
    return reply.status(200).send(successResponse({ offers: res.rows }, requestId));
  });

  fastify.post('/offers/validate', async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const parsed = offerValidateSchema.safeParse(request.body || {});
    if (!parsed.success) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Valid promo code and non-negative integer orderCents are required.', requestId));
    }
    const code = parsed.data.code.toUpperCase();
    const orderCents = parsed.data.orderCents;
    const res = await tenantQuery(
      `SELECT id, code, title, discount_type AS "discountType", discount_value AS "discountValue",
              max_discount_cents AS "maxDiscountCents", min_order_cents AS "minOrderCents"
       FROM promo_offers
       WHERE tenant_id = $1 AND UPPER(code) = $2 AND is_active = TRUE AND (valid_until IS NULL OR valid_until > NOW())`,
      [tenantId, code],
      tenantId
    );
    if (res.rows.length === 0) {
      return reply.status(404).send(errorResponse('INVALID_PROMO', 'Promo code not found or expired.', requestId));
    }
    const offer = res.rows[0];
    if (orderCents < Number(offer.minOrderCents)) {
      return reply.status(422).send(errorResponse('MIN_ORDER_NOT_MET', 'Order amount does not meet minimum requirement for this offer.', requestId));
    }
    let discountCents =
      offer.discountType === 'PERCENT'
        ? Math.round((orderCents * Number(offer.discountValue)) / 100)
        : Number(offer.discountValue);
    if (Number(offer.maxDiscountCents) > 0) {
      discountCents = Math.min(discountCents, Number(offer.maxDiscountCents));
    }
    discountCents = Math.max(0, Math.min(discountCents, orderCents));
    return reply.status(200).send(successResponse({ offer, discountCents }, requestId));
  });

  fastify.get('/amc-plans', async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const res = await tenantQuery(
      `SELECT id, slug, name, category, price_cents AS "priceCents", original_price_cents AS "originalPriceCents",
              duration_months AS "durationMonths", total_visits AS "totalVisits",
              inclusions, benefits, exclusions, is_popular AS "isPopular"
       FROM amc_plans
       WHERE tenant_id = $1 AND is_active = TRUE
       ORDER BY is_popular DESC, price_cents ASC`,
      [tenantId],
      tenantId
    );
    return reply.status(200).send(successResponse({ plans: res.rows }, requestId));
  });

  fastify.get('/technicians', async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const q = (request.query || {}) as { search?: string; category?: string; sort?: string; minRating?: string };
    const params: any[] = [tenantId];
    const filters: string[] = ['pp.tenant_id = $1', 'pp.is_active = TRUE'];

    if (q.search && q.search.trim()) {
      params.push(`%${q.search.trim().toLowerCase()}%`);
      filters.push(`(LOWER(pp.full_name) LIKE $${params.length} OR LOWER(pp.trade_category) LIKE $${params.length})`);
    }
    if (q.category && q.category.trim() && q.category !== 'All') {
      params.push(`%${q.category.trim().toLowerCase()}%`);
      filters.push(`LOWER(pp.trade_category) LIKE $${params.length}`);
    }

    const orderBy =
      q.sort === 'price_asc'
        ? 'pp.hourly_rate_cents ASC'
        : '"avgRating" DESC, "jobsCompleted" DESC';

    const res = await tenantQuery(
      `SELECT pp.user_id AS id, pp.full_name AS "fullName", pp.trade_category AS "tradeCategory",
              pp.is_verified AS "isVerified", pp.hourly_rate_cents AS "hourlyRateCents",
              pp.bio, pp.skills_json AS skills, pp.service_areas_json AS "serviceAreas",
              pp.experience_years AS "experienceYears", pp.avatar_url AS "avatarUrl",
              COALESCE(pl.duty_status, 'OFFLINE') AS "dutyStatus",
              COALESCE(ROUND(AVG(cr.rating)::numeric, 1), 4.8)::float AS "avgRating",
              COUNT(DISTINCT b.id)::int AS "jobsCompleted"
       FROM provider_profiles pp
       LEFT JOIN provider_locations pl ON pl.provider_id = pp.user_id AND pl.tenant_id = pp.tenant_id
       LEFT JOIN bookings b ON b.assigned_provider_id = pp.user_id AND b.tenant_id = pp.tenant_id AND b.status = 'COMPLETED'
       LEFT JOIN customer_reviews cr ON cr.provider_id = pp.user_id AND cr.tenant_id = pp.tenant_id
         AND cr.is_public = TRUE AND cr.moderation_flagged = FALSE
       WHERE ${filters.join(' AND ')}
       GROUP BY pp.user_id, pl.duty_status
       ORDER BY ${orderBy}
       LIMIT 50`,
      params,
      tenantId
    );

    const minRating = Number(q.minRating || 0);
    const rows = res.rows.map((r: any) => ({
      ...r,
      avatarUrl: signStoredMediaUrl(r.avatarUrl, tenantId),
    }));
    const filtered = minRating > 0 ? rows.filter((r: any) => Number(r.avgRating) >= minRating) : rows;
    return reply.status(200).send(successResponse({ technicians: filtered }, requestId));
  });

  // ============================================================================
  // AUTHENTICATED MOBILE ROUTES
  // ============================================================================
  fastify.register(async (authed) => {
    authed.addHook('preHandler', authenticate);

    // --------------------------------------------------------------------------
    // CUSTOMER-ONLY ROUTES
    // --------------------------------------------------------------------------
    authed.register(async (cust) => {
      cust.addHook('preHandler', requireRole('CUSTOMER'));

      cust.get('/addresses', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, label, address_line1 AS "addressLine1", address_line2 AS "addressLine2", landmark,
                  city, state_province AS "stateProvince", postal_code AS "postalCode",
                  is_default AS "isDefault", ST_Y(location::geometry) AS latitude, ST_X(location::geometry) AS longitude
           FROM customer_addresses
           WHERE tenant_id = $1 AND customer_id = $2
           ORDER BY is_default DESC, created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ addresses: res.rows }, requestId));
      });

      cust.post('/addresses', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = addressSchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid address fields.', requestId));
        }
        const d = parsed.data;
        const tenantId = request.tenantId;
        const userId = request.user!.id;

        const row = await withTenantTransaction(tenantId, async (client) => {
          await client.query(
            `INSERT INTO customer_profiles (user_id, tenant_id, full_name)
             VALUES ($1, $2, $3) ON CONFLICT (user_id) DO NOTHING`,
            [userId, tenantId, request.user!.email.split('@')[0]]
          );
          if (d.isDefault) {
            await client.query(
              `UPDATE customer_addresses SET is_default = FALSE WHERE tenant_id = $1 AND customer_id = $2`,
              [tenantId, userId]
            );
          }
          const ins = await client.query(
            `INSERT INTO customer_addresses (
              customer_id, tenant_id, label, address_line1, address_line2, landmark,
              city, state_province, postal_code, location, is_default
            ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, ST_SetSRID(ST_MakePoint($10, $11), 4326)::geography, $12)
            RETURNING id, label, address_line1 AS "addressLine1", address_line2 AS "addressLine2", landmark,
                      city, state_province AS "stateProvince", postal_code AS "postalCode", is_default AS "isDefault"`,
            [userId, tenantId, d.label, d.addressLine1, d.addressLine2 || null, d.landmark || null, d.city, d.stateProvince, d.postalCode, d.longitude, d.latitude, d.isDefault]
          );
          return ins.rows[0];
        });
        return reply.status(201).send(successResponse(row, requestId));
      });

      cust.put('/addresses/:id/default', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { id } = request.params as { id: string };
        if (!UUID_REGEX.test(id)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid address id.', requestId));
        }
        const found = await withTenantTransaction(request.tenantId, async (client) => {
          const check = await client.query(
            `SELECT id FROM customer_addresses WHERE id = $1 AND tenant_id = $2 AND customer_id = $3 FOR UPDATE`,
            [id, request.tenantId, request.user!.id]
          );
          if (check.rows.length === 0) {
            return false;
          }
          await client.query(
            `UPDATE customer_addresses SET is_default = FALSE WHERE tenant_id = $1 AND customer_id = $2`,
            [request.tenantId, request.user!.id]
          );
          await client.query(
            `UPDATE customer_addresses SET is_default = TRUE WHERE id = $1 AND tenant_id = $2 AND customer_id = $3`,
            [id, request.tenantId, request.user!.id]
          );
          return true;
        });
        if (!found) {
          return reply.status(404).send(errorResponse('ADDRESS_NOT_FOUND', 'Address not found for this customer.', requestId));
        }
        return reply.status(200).send(successResponse({ id, isDefault: true }, requestId));
      });

      cust.delete('/addresses/:id', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { id } = request.params as { id: string };
        if (!UUID_REGEX.test(id)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid address id.', requestId));
        }
        try {
          await tenantQuery(
            `DELETE FROM customer_addresses WHERE id = $1 AND tenant_id = $2 AND customer_id = $3`,
            [id, request.tenantId, request.user!.id],
            request.tenantId
          );
        } catch {
          return reply.status(409).send(errorResponse('ADDRESS_IN_USE', 'This address is linked to an existing booking and cannot be deleted.', requestId));
        }
        return reply.status(200).send(successResponse({ deleted: true }, requestId));
      });

      // Family Members
      cust.get('/family-members', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, full_name AS "fullName", relationship, phone, email, address_id AS "addressId", is_default AS "isDefault"
           FROM customer_family_members WHERE tenant_id = $1 AND user_id = $2 ORDER BY created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ members: res.rows }, requestId));
      });

      cust.post('/family-members', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = familyMemberSchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid family member fields.', requestId));
        }
        const d = parsed.data;
        if (d.addressId) {
          const addrRes = await tenantQuery(
            `SELECT id FROM customer_addresses WHERE id = $1 AND tenant_id = $2 AND customer_id = $3`,
            [d.addressId, request.tenantId, request.user!.id],
            request.tenantId
          );
          if (addrRes.rows.length === 0) {
            return reply.status(403).send(errorResponse('FORBIDDEN_ADDRESS', 'Target address does not belong to your account.', requestId));
          }
        }
        const res = await tenantQuery(
          `INSERT INTO customer_family_members (tenant_id, user_id, full_name, relationship, phone, email, address_id, is_default)
           VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
           RETURNING id, full_name AS "fullName", relationship, phone, email, address_id AS "addressId", is_default AS "isDefault"`,
          [request.tenantId, request.user!.id, d.fullName, d.relationship, d.phone, d.email || null, d.addressId || null, d.isDefault],
          request.tenantId
        );
        return reply.status(201).send(successResponse(res.rows[0], requestId));
      });

      cust.delete('/family-members/:id', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { id } = request.params as { id: string };
        if (!UUID_REGEX.test(id)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid family member id.', requestId));
        }
        await tenantQuery(
          `DELETE FROM customer_family_members WHERE id = $1 AND tenant_id = $2 AND user_id = $3`,
          [id, request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ deleted: true }, requestId));
      });

      // Emergency Contacts
      cust.get('/emergency-contacts', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, contact_name AS "contactName", relationship, phone, alt_phone AS "altPhone", prefs_json AS prefs
           FROM customer_emergency_contacts WHERE tenant_id = $1 AND user_id = $2 ORDER BY created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ contacts: res.rows }, requestId));
      });

      cust.post('/emergency-contacts', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = emergencyContactSchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid emergency contact.', requestId));
        }
        const d = parsed.data;
        const res = await tenantQuery(
          `INSERT INTO customer_emergency_contacts (tenant_id, user_id, contact_name, relationship, phone, alt_phone, prefs_json)
           VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb)
           RETURNING id, contact_name AS "contactName", relationship, phone, alt_phone AS "altPhone", prefs_json AS prefs`,
          [request.tenantId, request.user!.id, d.contactName, d.relationship, d.phone, d.altPhone || null, JSON.stringify(d.prefs || {})],
          request.tenantId
        );
        return reply.status(201).send(successResponse(res.rows[0], requestId));
      });

      // Favourite Technicians
      cust.get('/favourites', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT pp.user_id AS id, pp.full_name AS "fullName", pp.trade_category AS "tradeCategory",
                  pp.is_verified AS "isVerified", pp.hourly_rate_cents AS "hourlyRateCents",
                  pp.avatar_url AS "avatarUrl",
                  COALESCE(pl.duty_status, 'OFFLINE') AS "dutyStatus"
           FROM customer_favourite_technicians cft
           JOIN provider_profiles pp ON pp.user_id = cft.technician_user_id AND pp.tenant_id = cft.tenant_id
           LEFT JOIN provider_locations pl ON pl.provider_id = pp.user_id AND pl.tenant_id = pp.tenant_id
           WHERE cft.tenant_id = $1 AND cft.customer_user_id = $2
           ORDER BY cft.created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const favourites = res.rows.map((r: any) => ({
          ...r,
          avatarUrl: signStoredMediaUrl(r.avatarUrl, request.tenantId),
        }));
        return reply.status(200).send(successResponse({ favourites }, requestId));
      });

      cust.post('/favourites/:techId', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { techId } = request.params as { techId: string };
        if (!UUID_REGEX.test(techId)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid technician ID.', requestId));
        }
        const techCheck = await tenantQuery(
          `SELECT user_id FROM provider_profiles WHERE user_id = $1 AND tenant_id = $2 AND is_active = TRUE`,
          [techId, request.tenantId],
          request.tenantId
        );
        if (techCheck.rows.length === 0) {
          return reply.status(404).send(errorResponse('TECHNICIAN_NOT_FOUND', 'Technician not found in this organization.', requestId));
        }
        await tenantQuery(
          `INSERT INTO customer_favourite_technicians (tenant_id, customer_user_id, technician_user_id)
           VALUES ($1, $2, $3) ON CONFLICT (tenant_id, customer_user_id, technician_user_id) DO NOTHING`,
          [request.tenantId, request.user!.id, techId],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ saved: true }, requestId));
      });

      cust.delete('/favourites/:techId', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { techId } = request.params as { techId: string };
        if (!UUID_REGEX.test(techId)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid technician ID.', requestId));
        }
        await tenantQuery(
          `DELETE FROM customer_favourite_technicians WHERE tenant_id = $1 AND customer_user_id = $2 AND technician_user_id = $3`,
          [request.tenantId, request.user!.id, techId],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ removed: true }, requestId));
      });

      // AMC Subscriptions
      cust.get('/amc-subscriptions', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT s.id, s.status, s.started_at AS "startedAt", s.expires_at AS "expiresAt",
                  s.remaining_visits AS "remainingVisits", p.name AS "planName", p.category, p.price_cents AS "priceCents"
           FROM customer_amc_subscriptions s
           JOIN amc_plans p ON p.id = s.plan_id
           WHERE s.tenant_id = $1 AND s.user_id = $2
           ORDER BY s.created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ subscriptions: res.rows }, requestId));
      });

      cust.post('/amc-subscriptions', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = amcSubscriptionCreateSchema.safeParse(request.body || {});
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Valid planId (and optional addressId UUID) is required.', requestId));
        }
        const { planId, addressId } = parsed.data;
        if (addressId) {
          const addrRes = await tenantQuery(
            `SELECT id FROM customer_addresses WHERE id = $1 AND tenant_id = $2 AND customer_id = $3`,
            [addressId, request.tenantId, request.user!.id],
            request.tenantId
          );
          if (addrRes.rows.length === 0) {
            return reply.status(403).send(errorResponse('FORBIDDEN_ADDRESS', 'Target address does not belong to your account.', requestId));
          }
        }
        const planRes = await tenantQuery(
          `SELECT id, price_cents, duration_months, total_visits FROM amc_plans WHERE id = $1 AND tenant_id = $2 AND is_active = TRUE`,
          [planId, request.tenantId],
          request.tenantId
        );
        if (planRes.rows.length === 0) {
          return reply.status(404).send(errorResponse('PLAN_NOT_FOUND', 'AMC plan not found.', requestId));
        }
        const plan = planRes.rows[0];
        const priceCents = Number(plan.price_cents ?? 0);
        const expiresAt = new Date(Date.now() + Number(plan.duration_months) * 30 * 86400_000);
        // Zero-price promotion plans activate directly; paid plans remain PENDING_PAYMENT until gateway settlement
        const initialStatus = priceCents === 0 ? 'ACTIVE' : 'PENDING_PAYMENT';
        const initialVisits = priceCents === 0 ? Number(plan.total_visits) : 0;

        const subRes = await tenantQuery(
          `INSERT INTO customer_amc_subscriptions (tenant_id, user_id, plan_id, address_id, status, expires_at, remaining_visits)
           VALUES ($1, $2, $3, $4, $5, $6, $7)
           RETURNING id, status, started_at AS "startedAt", expires_at AS "expiresAt", remaining_visits AS "remainingVisits"`,
          [request.tenantId, request.user!.id, plan.id, addressId || null, initialStatus, expiresAt, initialVisits],
          request.tenantId
        );
        return reply.status(201).send(
          successResponse(
            {
              ...subRes.rows[0],
              paymentRequired: priceCents > 0,
              priceCents,
              pendingVisits: Number(plan.total_visits),
            },
            requestId
          )
        );
      });

      // Review & Tip for a Completed Booking
      cust.post('/bookings/:id/review-tip', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const { id } = request.params as { id: string };
        const parsed = reviewTipSchema.safeParse(request.body);
        if (!parsed.success || !UUID_REGEX.test(id)) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid rating or booking ID.', requestId));
        }
        const d = parsed.data;
        if (d.tipCents > 0) {
          return reply.status(422).send(
            errorResponse(
              'TIP_PAYMENT_REQUIRED',
              'Tips must be authorized via a verified payment transaction before recording.',
              requestId
            )
          );
        }

        const outcome = await withTenantTransaction<
          | { ok: true; data: any }
          | { ok: false; status: number; code: string; message: string }
        >(request.tenantId, async (client) => {
          const bRes = await client.query<{
            id: string;
            customer_id: string;
            assigned_provider_id: string | null;
            status: string;
          }>(
            `SELECT id, customer_id, assigned_provider_id, status FROM bookings WHERE id = $1 AND tenant_id = $2`,
            [id, request.tenantId]
          );
          if (bRes.rows.length === 0 || bRes.rows[0].customer_id !== request.user!.id) {
            return { ok: false, status: 404, code: 'BOOKING_NOT_FOUND', message: 'Booking not found for this user.' };
          }
          const bk = bRes.rows[0];
          if (bk.status !== 'COMPLETED' || !bk.assigned_provider_id) {
            return {
              ok: false,
              status: 409,
              code: 'INVALID_BOOKING_STATE',
              message: 'Reviews can only be submitted after work order completion with an assigned technician.',
            };
          }

          const ins = await client.query(
            `INSERT INTO booking_reviews_and_tips (
              tenant_id, booking_id, customer_user_id, technician_user_id, overall_rating,
              quality_rating, professionalism_rating, punctuality_rating, communication_rating, review_text, tip_cents
            ) VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, 0)
            ON CONFLICT (tenant_id, booking_id) DO UPDATE SET
              overall_rating = EXCLUDED.overall_rating,
              quality_rating = COALESCE(EXCLUDED.quality_rating, booking_reviews_and_tips.quality_rating),
              professionalism_rating = COALESCE(EXCLUDED.professionalism_rating, booking_reviews_and_tips.professionalism_rating),
              punctuality_rating = COALESCE(EXCLUDED.punctuality_rating, booking_reviews_and_tips.punctuality_rating),
              communication_rating = COALESCE(EXCLUDED.communication_rating, booking_reviews_and_tips.communication_rating),
              review_text = COALESCE(EXCLUDED.review_text, booking_reviews_and_tips.review_text)
            RETURNING id, overall_rating AS "overallRating", tip_cents AS "tipCents", created_at AS "createdAt"`,
            [
              request.tenantId,
              id,
              request.user!.id,
              bk.assigned_provider_id,
              d.overallRating,
              d.qualityRating ?? null,
              d.professionalismRating ?? null,
              d.punctualityRating ?? null,
              d.communicationRating ?? null,
              d.reviewText ?? null,
            ]
          );

          await client.query(
            `INSERT INTO customer_reviews (tenant_id, booking_id, customer_id, provider_id, rating, comment, is_public, moderation_flagged)
             VALUES ($1, $2, $3, $4, $5, $6, TRUE, FALSE)
             ON CONFLICT (booking_id) DO UPDATE SET
               rating = EXCLUDED.rating,
               comment = COALESCE(EXCLUDED.comment, customer_reviews.comment)`,
            [request.tenantId, id, request.user!.id, bk.assigned_provider_id, d.overallRating, d.reviewText ?? null]
          );

          return { ok: true, data: ins.rows[0] };
        });

        if (!outcome.ok) {
          return reply.status(outcome.status).send(errorResponse(outcome.code, outcome.message, requestId));
        }
        return reply.status(200).send(successResponse(outcome.data, requestId));
      });

      // Customer Wallet & Transaction History
      cust.get('/wallet', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const profRes = await tenantQuery(
          `SELECT COALESCE(courtesy_credit_cents, 0)::bigint AS balance_cents FROM customer_profiles WHERE tenant_id = $1 AND user_id = $2`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const txRes = await tenantQuery(
          `SELECT pt.id, pt.transaction_type AS type, pt.status, pt.authorized_amount_cents AS "amountCents",
                  pt.refunded_amount_cents AS "refundedCents", pt.created_at AS "createdAt",
                  b.booking_reference AS "bookingReference", s.name AS "serviceName"
           FROM payment_transactions pt
           JOIN invoices i ON i.id = pt.invoice_id
           JOIN bookings b ON b.id = i.booking_id
           JOIN services s ON s.id = b.service_id
           WHERE pt.tenant_id = $1 AND b.customer_id = $2
           ORDER BY pt.created_at DESC LIMIT 30`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const refRes = await tenantQuery(
          `SELECT COALESCE(SUM(CASE WHEN status = 'CREDITED' THEN reward_cents ELSE 0 END), 0)::bigint AS credited_cents
           FROM referral_records WHERE tenant_id = $1 AND referrer_user_id = $2`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const balanceCents = Number(profRes.rows[0]?.balance_cents ?? 0) + Number(refRes.rows[0]?.credited_cents ?? 0);
        return reply.status(200).send(successResponse({ balanceCents, transactions: txRes.rows }, requestId));
      });
    });

    // Referrals (Customer or Technician)
    authed.get('/referrals', async (request, reply) => {
      const requestId = request.id || `req_${Date.now()}`;
      const res = await tenantQuery(
        `SELECT id, referral_code AS "referralCode", referred_name AS "referredName", status,
                reward_cents AS "rewardCents", created_at AS "createdAt"
         FROM referral_records WHERE tenant_id = $1 AND referrer_user_id = $2 ORDER BY created_at DESC`,
        [request.tenantId, request.user!.id],
        request.tenantId
      );
      const code = res.rows[0]?.referralCode || `PRO-${request.user!.id.slice(0, 6).toUpperCase()}`;
      return reply.status(200).send(successResponse({ referralCode: code, records: res.rows }, requestId));
    });

    // Notifications (Customer or Technician)
    authed.get('/notifications', async (request, reply) => {
      const requestId = request.id || `req_${Date.now()}`;
      const res = await tenantQuery(
        `SELECT id, category, title, body, is_urgent AS "isUrgent", is_read AS "isRead",
                reference_id AS "referenceId", created_at AS "createdAt"
         FROM app_notifications
         WHERE tenant_id = $1 AND user_id = $2
         ORDER BY created_at DESC LIMIT 50`,
        [request.tenantId, request.user!.id],
        request.tenantId
      );
      return reply.status(200).send(successResponse({ notifications: res.rows }, requestId));
    });

    authed.post('/notifications/mark-read', async (request, reply) => {
      const requestId = request.id || `req_${Date.now()}`;
      const body = (request.body || {}) as { id?: string };
      if (body.id && UUID_REGEX.test(body.id)) {
        await tenantQuery(
          `UPDATE app_notifications SET is_read = TRUE WHERE id = $1 AND tenant_id = $2 AND user_id = $3`,
          [body.id, request.tenantId, request.user!.id],
          request.tenantId
        );
      } else {
        await tenantQuery(
          `UPDATE app_notifications SET is_read = TRUE WHERE tenant_id = $1 AND user_id = $2`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
      }
      return reply.status(200).send(successResponse({ updated: true }, requestId));
    });

    // --------------------------------------------------------------------------
    // TECHNICIAN-ONLY ROUTES
    // --------------------------------------------------------------------------
    authed.register(async (tech) => {
      tech.addHook('preHandler', requireRole('TECHNICIAN'));

      tech.get('/tech/gallery', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, title, category, location_label AS "locationLabel", description,
                  photo_urls AS "photoUrls", is_public AS "isPublic", views_count AS "viewsCount",
                  likes_count AS "likesCount", created_at AS "createdAt"
           FROM technician_work_gallery
           WHERE tenant_id = $1 AND technician_user_id = $2 ORDER BY created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const projects = res.rows.map((p: any) => ({
          ...p,
          photoUrls: signStoredMediaUrls(p.photoUrls, request.tenantId),
        }));
        return reply.status(200).send(successResponse({ projects }, requestId));
      });

      tech.post('/tech/gallery', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = gallerySchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid gallery project payload.', requestId));
        }
        const d = parsed.data;
        const normalizedPhotos = normalizeStoredMediaUrls(d.photoUrls);
        const res = await tenantQuery(
          `INSERT INTO technician_work_gallery (tenant_id, technician_user_id, title, category, location_label, description, photo_urls, is_public)
           VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb, $8)
           RETURNING id, title, category, location_label AS "locationLabel", is_public AS "isPublic", created_at AS "createdAt"`,
          [request.tenantId, request.user!.id, d.title, d.category, d.locationLabel || null, d.description || null, JSON.stringify(normalizedPhotos), d.isPublic],
          request.tenantId
        );
        return reply.status(201).send(successResponse(res.rows[0], requestId));
      });

      tech.get('/tech/documents', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, doc_group AS "docGroup", doc_type AS "docType", status, file_url AS "fileUrl",
                  expires_at AS "expiresAt", rejection_reason AS "rejectionReason", updated_at AS "updatedAt"
           FROM technician_documents
           WHERE tenant_id = $1 AND technician_user_id = $2 ORDER BY doc_group ASC, doc_type ASC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const documents = res.rows.map((doc: any) => ({
          ...doc,
          fileUrl: signStoredMediaUrl(doc.fileUrl, request.tenantId),
        }));
        return reply.status(200).send(successResponse({ documents }, requestId));
      });

      tech.post('/tech/documents', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = techDocSchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid document payload.', requestId));
        }
        const d = parsed.data;
        const normalizedFileUrl = normalizeStoredMediaUrl(d.fileUrl);
        const res = await tenantQuery(
          `INSERT INTO technician_documents (tenant_id, technician_user_id, doc_group, doc_type, status, file_url, expires_at)
           VALUES ($1, $2, $3, $4, 'UNDER_REVIEW', $5, $6)
           ON CONFLICT (tenant_id, technician_user_id, doc_type) DO UPDATE SET
             status = 'UNDER_REVIEW',
             file_url = COALESCE(EXCLUDED.file_url, technician_documents.file_url),
             expires_at = COALESCE(EXCLUDED.expires_at, technician_documents.expires_at),
             updated_at = NOW()
           RETURNING id, doc_group AS "docGroup", doc_type AS "docType", status, expires_at AS "expiresAt"`,
          [request.tenantId, request.user!.id, d.docGroup, d.docType, normalizedFileUrl, d.expiresAt || null],
          request.tenantId
        );
        return reply.status(200).send(successResponse(res.rows[0], requestId));
      });

      tech.get('/tech/leave', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, leave_type AS "leaveType", start_date AS "startDate", end_date AS "endDate",
                  reason, status, created_at AS "createdAt"
           FROM technician_leave_requests
           WHERE tenant_id = $1 AND technician_user_id = $2 ORDER BY start_date DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ requests: res.rows }, requestId));
      });

      tech.post('/tech/leave', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = leaveSchema.safeParse(request.body);
        if (!parsed.success || parsed.data.endDate < parsed.data.startDate) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Valid leave date range and reason required.', requestId));
        }
        const d = parsed.data;
        const res = await tenantQuery(
          `INSERT INTO technician_leave_requests (tenant_id, technician_user_id, leave_type, start_date, end_date, reason, status)
           VALUES ($1, $2, $3, $4::date, $5::date, $6, 'PENDING')
           RETURNING id, leave_type AS "leaveType", start_date AS "startDate", end_date AS "endDate", reason, status`,
          [request.tenantId, request.user!.id, d.leaveType, d.startDate, d.endDate, d.reason],
          request.tenantId
        );
        return reply.status(201).send(successResponse(res.rows[0], requestId));
      });

      tech.get('/tech/warranty-claims', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT id, booking_id AS "bookingId", issue_summary AS "issueSummary", description,
                  status, warranty_days AS "warrantyDays", evidence_urls AS "evidenceUrls", created_at AS "createdAt"
           FROM technician_warranty_claims
           WHERE tenant_id = $1 AND technician_user_id = $2 ORDER BY created_at DESC`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        const claims = res.rows.map((c: any) => ({
          ...c,
          evidenceUrls: signStoredMediaUrls(c.evidenceUrls, request.tenantId),
        }));
        return reply.status(200).send(successResponse({ claims }, requestId));
      });

      tech.post('/tech/warranty-claims', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = warrantyClaimSchema.safeParse(request.body);
        if (!parsed.success) {
          return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Invalid warranty claim payload.', requestId));
        }
        const d = parsed.data;
        let customerUserId: string | null = null;
        if (d.bookingId) {
          const bkCheck = await tenantQuery<{ assigned_provider_id: string | null; customer_id: string }>(
            `SELECT assigned_provider_id, customer_id FROM bookings WHERE id = $1 AND tenant_id = $2`,
            [d.bookingId, request.tenantId],
            request.tenantId
          );
          if (bkCheck.rows.length === 0) {
            return reply.status(404).send(errorResponse('BOOKING_NOT_FOUND', 'Booking not found in this organization.', requestId));
          }
          if (bkCheck.rows[0].assigned_provider_id !== request.user!.id) {
            return reply.status(403).send(errorResponse('FORBIDDEN', 'You can only attach warranty claims to bookings assigned to you.', requestId));
          }
          customerUserId = bkCheck.rows[0].customer_id;
        }
        const normalizedEvidence = normalizeStoredMediaUrls(d.evidenceUrls);
        const res = await tenantQuery(
          `INSERT INTO technician_warranty_claims (tenant_id, booking_id, technician_user_id, customer_user_id, issue_summary, description, evidence_urls)
           VALUES ($1, $2, $3, $4, $5, $6, $7::jsonb)
           RETURNING id, issue_summary AS "issueSummary", status, warranty_days AS "warrantyDays", created_at AS "createdAt"`,
          [request.tenantId, d.bookingId || null, request.user!.id, customerUserId, d.issueSummary, d.description, JSON.stringify(normalizedEvidence)],
          request.tenantId
        );
        return reply.status(201).send(successResponse(res.rows[0], requestId));
      });

      tech.get('/tech/leaderboard', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT pp.user_id AS id, pp.full_name AS "fullName", pp.trade_category AS "tradeCategory",
                  COUNT(DISTINCT b.id)::int AS "jobsCompleted",
                  COALESCE(ROUND(AVG(cr.rating)::numeric, 1), 4.8)::float AS "avgRating"
           FROM provider_profiles pp
           LEFT JOIN bookings b ON b.assigned_provider_id = pp.user_id AND b.tenant_id = pp.tenant_id AND b.status = 'COMPLETED'
           LEFT JOIN customer_reviews cr ON cr.provider_id = pp.user_id AND cr.tenant_id = pp.tenant_id
             AND cr.is_public = TRUE AND cr.moderation_flagged = FALSE
           WHERE pp.tenant_id = $1 AND pp.is_active = TRUE
           GROUP BY pp.user_id
           ORDER BY "jobsCompleted" DESC, "avgRating" DESC
           LIMIT 25`,
          [request.tenantId],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ rankings: res.rows, currentUserId: request.user!.id }, requestId));
      });

      tech.get('/tech/incentives', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const [incRes, bonusRes, jobsRes] = await Promise.all([
          tenantQuery(
            `SELECT id, slug, title, target_jobs AS "targetJobs", bonus_cents AS "bonusCents",
                    min_rating::float AS "minRating", period_label AS "periodLabel"
             FROM technician_incentives WHERE tenant_id = $1 AND is_active = TRUE ORDER BY target_jobs ASC`,
            [request.tenantId],
            request.tenantId
          ),
          tenantQuery(
            `SELECT id, amount_cents AS "amountCents", category, reason, status, created_at AS "createdAt"
             FROM provider_bonuses WHERE tenant_id = $1 AND provider_id = $2 ORDER BY created_at DESC`,
            [request.tenantId, request.user!.id],
            request.tenantId
          ),
          tenantQuery(
            `SELECT COUNT(*)::int AS completed_count FROM bookings
             WHERE tenant_id = $1 AND assigned_provider_id = $2 AND status = 'COMPLETED'`,
            [request.tenantId, request.user!.id],
            request.tenantId
          ),
        ]);
        return reply.status(200).send(
          successResponse(
            {
              campaigns: incRes.rows,
              bonuses: bonusRes.rows,
              completedJobsCount: jobsRes.rows[0]?.completed_count ?? 0,
            },
            requestId
          )
        );
      });

      tech.get('/tech/weekly-report', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const rawDays = Number((request.query as any)?.days ?? 7);
        const days = Number.isFinite(rawDays) ? Math.min(90, Math.max(1, Math.round(rawDays))) : 7;

        const [countsRes, earningsRes] = await Promise.all([
          tenantQuery<{ jobsCompleted: number; jobsCancelled: number; jobsTotal: number }>(
            `SELECT COUNT(*) FILTER (WHERE status = 'COMPLETED')::int AS "jobsCompleted",
                    COUNT(*) FILTER (WHERE status = 'CANCELLED')::int AS "jobsCancelled",
                    COUNT(*)::int AS "jobsTotal"
             FROM bookings
             WHERE tenant_id = $1
               AND assigned_provider_id = $2
               AND created_at >= NOW() - make_interval(days => $3)`,
            [request.tenantId, request.user!.id, days],
            request.tenantId
          ),
          tenantQuery<{
            total_amount_cents: string;
            tax_total_cents: string;
            refunded_amount_cents: string;
            commission_bps: number;
          }>(
            `SELECT i.total_amount_cents,
                    COALESCE(i.tax_total_cents, 0) AS tax_total_cents,
                    COALESCE(i.refunded_amount_cents, 0) AS refunded_amount_cents,
                    COALESCE(i.commission_bps_snapshot, t.default_platform_commission_bps, 1500)::int AS commission_bps
             FROM bookings b
             JOIN tenants t ON t.id = b.tenant_id
             JOIN invoices i ON i.booking_id = b.id AND i.tenant_id = b.tenant_id
             WHERE b.tenant_id = $1
               AND b.assigned_provider_id = $2
               AND b.status = 'COMPLETED'
               AND i.status NOT IN ('VOID', 'REFUNDED')
               AND b.created_at >= NOW() - make_interval(days => $3)`,
            [request.tenantId, request.user!.id, days],
            request.tenantId
          ),
        ]);

        let grossCents = 0;
        let netEarningsCents = 0;
        for (const r of earningsRes.rows) {
          const total = Math.max(0, Number(r.total_amount_cents ?? 0));
          const tax = Math.max(0, Number(r.tax_total_cents ?? 0));
          const refunded = Math.max(0, Number(r.refunded_amount_cents ?? 0));
          const netCollected = Math.max(0, total - refunded);
          grossCents += netCollected;
          if (netCollected > 0 && total > 0) {
            const proportionalTax = Math.min(netCollected, Math.round((tax * netCollected) / total));
            const preTaxNet = Math.max(0, netCollected - proportionalTax);
            const split = computeTaxAndCommissionSplit(preTaxNet, 0, Number(r.commission_bps ?? 1500));
            netEarningsCents += split.techPayoutCents;
          }
        }

        const c = countsRes.rows[0] || { jobsCompleted: 0, jobsCancelled: 0, jobsTotal: 0 };
        return reply.status(200).send(
          successResponse(
            {
              days,
              jobsCompleted: c.jobsCompleted,
              jobsCancelled: c.jobsCancelled,
              jobsTotal: c.jobsTotal,
              grossCents,
              netEarningsCents,
            },
            requestId
          )
        );
      });

      tech.get('/tech/profile', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const res = await tenantQuery(
          `SELECT pp.user_id AS id, pp.full_name AS "fullName", u.email, pp.trade_category AS "tradeCategory",
                  pp.is_verified AS "isVerified", pp.hourly_rate_cents AS "hourlyRateCents",
                  pp.avatar_url AS "avatarUrl",
                  pp.bio, pp.skills_json AS skills, pp.service_areas_json AS "serviceAreas",
                  pp.languages_json AS languages, pp.experience_years AS "experienceYears",
                  pp.skill_level AS "skillLevel", pp.preferred_radius_km AS "preferredRadiusKm",
                  pp.emergency_alerts_enabled AS "emergencyAlertsEnabled",
                  COALESCE(pl.duty_status, 'OFFLINE') AS "dutyStatus"
           FROM provider_profiles pp
           JOIN users u ON u.id = pp.user_id
           LEFT JOIN provider_locations pl ON pl.provider_id = pp.user_id AND pl.tenant_id = pp.tenant_id
           WHERE pp.tenant_id = $1 AND pp.user_id = $2`,
          [request.tenantId, request.user!.id],
          request.tenantId
        );
        if (res.rows.length === 0) {
          return reply.status(404).send(errorResponse('PROFILE_NOT_FOUND', 'Technician profile not found.', requestId));
        }
        const row = res.rows[0];
        return reply.status(200).send(
          successResponse({ ...row, avatarUrl: signStoredMediaUrl(row.avatarUrl, request.tenantId) }, requestId)
        );
      });

      tech.put('/tech/profile', async (request, reply) => {
        const requestId = request.id || `req_${Date.now()}`;
        const parsed = techProfileUpdateSchema.safeParse(request.body || {});
        if (!parsed.success) {
          return reply.status(400).send(
            errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid profile update payload.', requestId)
          );
        }
        const d = parsed.data;
        await tenantQuery(
          `UPDATE provider_profiles SET
             full_name = COALESCE($3, full_name),
             bio = CASE WHEN $4::boolean THEN $5 ELSE bio END,
             experience_years = COALESCE($6, experience_years),
             skill_level = COALESCE($7, skill_level),
             skills_json = COALESCE($8::jsonb, skills_json),
             service_areas_json = COALESCE($9::jsonb, service_areas_json),
             languages_json = COALESCE($10::jsonb, languages_json),
             preferred_radius_km = COALESCE($11, preferred_radius_km),
             emergency_alerts_enabled = COALESCE($12, emergency_alerts_enabled),
             updated_at = NOW()
           WHERE tenant_id = $1 AND user_id = $2`,
          [
            request.tenantId,
            request.user!.id,
            d.fullName ?? null,
            d.bio !== undefined,
            d.bio ?? null,
            d.experienceYears ?? null,
            d.skillLevel ?? null,
            d.skills ? JSON.stringify(d.skills) : null,
            d.serviceAreas ? JSON.stringify(d.serviceAreas) : null,
            d.languages ? JSON.stringify(d.languages) : null,
            d.preferredRadiusKm ?? null,
            d.emergencyAlertsEnabled ?? null,
          ],
          request.tenantId
        );
        return reply.status(200).send(successResponse({ updated: true }, requestId));
      });
    });
  });
}
