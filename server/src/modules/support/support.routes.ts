import crypto from 'node:crypto';
import { FastifyInstance } from 'fastify';
import { z } from 'zod';
import { tenantQuery, withTenantTransaction } from '../../database/pool.js';
import { successResponse, errorResponse } from '../../types/envelope.js';
import { authenticate, requirePermission } from '../../middleware/rbac.js';
import { AuthService } from '../auth/auth.service.js';
import { blockInDemoMode } from '../../middleware/demoGuard.js';
import { env } from '../../config/env.js';
import { resolveTenantIntegrationSecrets } from '../../services/paymentGateway.js';
import { safeMediaUrlSchema } from '../../utils/urlValidator.js';
import { normalizeStoredMediaUrls, signStoredMediaUrls } from '../../utils/mediaSigning.js';

const ticketQuerySchema = z.object({
  page: z.coerce.number().min(1).default(1),
  limit: z.coerce.number().min(1).max(100).default(20),
  status: z.enum(['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED']).optional(),
  priority: z.enum(['LOW', 'NORMAL', 'HIGH', 'URGENT']).optional(),
});

const createTicketSchema = z.object({
  subject: z.string().min(3).max(255),
  category: z.string().trim().min(1).max(100).default('General Support'),
  priority: z.enum(['LOW', 'NORMAL', 'HIGH', 'URGENT']).default('NORMAL'),
  bookingId: z.string().uuid().optional(),
  customerId: z.string().uuid().optional(),
  initialMessage: z.string().min(5).max(4000),
});

const postMessageSchema = z.object({
  messageBody: z.string().min(1).max(4000),
  attachmentsUrls: z.array(safeMediaUrlSchema).max(10).default([]),
});

const updateTicketStatusSchema = z.object({
  status: z.enum(['OPEN', 'IN_PROGRESS', 'RESOLVED', 'CLOSED']).optional(),
  assignedStaffId: z.string().uuid().nullable().optional(),
});

const createReviewSchema = z.object({
  bookingId: z.string().uuid(),
  rating: z.number().int().min(1).max(5),
  comment: z.string().max(2000).optional(),
});

const moderateReviewSchema = z.object({
  isPublic: z.boolean(),
  moderationFlagged: z.boolean(),
});

const cmsConfigSchema = z.object({
  heroHeading: z.string().min(3).max(255),
  heroSubheading: z.string().min(5),
  searchPlaceholder: z.string().min(3).max(255),
  promoCouponCode: z.string().optional(),
  promoDiscountPercent: z.number().int().min(0).max(100).optional(),
});

export async function supportRoutes(fastify: FastifyInstance) {
  // Public Pre-Login Tenant CMS & Branding Config (no auth required; scoped by tenantResolver)
  fastify.get('/settings/cms', {
    schema: {
      tags: ['Tenant CMS & Config'],
      summary: 'Get white-label CMS header and promotional banner config',
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;

    const res = await tenantQuery(
      `SELECT 
        hero_heading as "heroHeading",
        hero_subheading as "heroSubheading",
        search_placeholder as "searchPlaceholder",
        promo_coupon_code as "promoCouponCode",
        promo_discount_percent as "promoDiscountPercent"
       FROM tenant_cms_configs
       WHERE tenant_id = $1`,
      [tenantId],
      tenantId
    );

    const config = res.rows[0] || {
      heroHeading: 'Your Service, Our Priority',
      heroSubheading: 'Book top-rated verified home service professionals on demand with upfront pricing and escrow guarantee.',
      searchPlaceholder: 'Search 340+ certified home services...',
      promoCouponCode: null,
      promoDiscountPercent: null
    };

    return reply.status(200).send(
      successResponse(config, requestId)
    );
  });

  fastify.register(async (fastify) => {
    fastify.addHook('preHandler', authenticate);

  // ============================================================================
  // SUPPORT TICKETS & MESSAGING
  // ============================================================================

  // 1. List Support Tickets
  fastify.get('/tickets', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'List support tickets with filtering and pagination',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const userRole = request.user!.role;
    const userId = request.user!.id;

    const parsed = ticketQuerySchema.safeParse(request.query);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid ticket query parameters', requestId)
      );
    }

    const { page, limit, status, priority } = parsed.data;
    const offset = (page - 1) * limit;

    let countQuery = `SELECT COUNT(id)::int as total FROM support_tickets WHERE tenant_id = $1`;
    let dataQuery = `
      SELECT 
        t.id,
        t.ticket_number as "ticketNumber",
        t.subject,
        t.category,
        t.priority,
        t.status,
        t.created_at as "createdAt",
        t.updated_at as "updatedAt",
        cp.full_name as "customerName",
        u.email as "customerEmail",
        sp.full_name as "assignedStaffName"
      FROM support_tickets t
      LEFT JOIN customer_profiles cp ON cp.user_id = t.customer_id
      LEFT JOIN users u ON u.id = t.customer_id
      LEFT JOIN staff_profiles sp ON sp.user_id = t.assigned_staff_id
      WHERE t.tenant_id = $1
    `;

    const params: any[] = [tenantId];

    // Role-based filtering and access gating
    if (userRole === 'CUSTOMER') {
      params.push(userId);
      countQuery += ` AND customer_id = $${params.length}`;
      dataQuery += ` AND t.customer_id = $${params.length}`;
    } else if (userRole === 'ADMIN') {
      // Admin has tenant-wide ticket access
    } else if (userRole === 'STAFF') {
      const perms = await AuthService.getUserPermissions(userRole);
      if (!perms.includes('support:manage')) {
        return reply.status(403).send(
          errorResponse('FORBIDDEN', 'Staff user lacks support:manage permission', requestId)
        );
      }
    } else {
      // Other roles (e.g. TECHNICIAN) cannot access customer tickets
      return reply.status(403).send(
        errorResponse('FORBIDDEN', 'Technicians do not have access to customer support desk', requestId)
      );
    }

    if (status) {
      params.push(status);
      countQuery += ` AND status = $${params.length}`;
      dataQuery += ` AND t.status = $${params.length}`;
    }

    if (priority) {
      params.push(priority);
      countQuery += ` AND priority = $${params.length}`;
      dataQuery += ` AND t.priority = $${params.length}`;
    }

    dataQuery += ` ORDER BY t.updated_at DESC LIMIT $${params.length + 1} OFFSET $${params.length + 2}`;

    const [countRes, dataRes] = await Promise.all([
      tenantQuery(countQuery, params, tenantId),
      tenantQuery(dataQuery, [...params, limit, offset], tenantId)
    ]);

    const total = countRes.rows[0]?.total || 0;

    return reply.status(200).send(
      successResponse(dataRes.rows, requestId, {
        page,
        limit,
        totalRecords: total,
        totalPages: Math.ceil(total / limit)
      })
    );
  });

  // 2. Create Support Ticket
  fastify.post('/tickets', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Open a new support ticket with initial message',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const userId = request.user!.id;

    // Technicians cannot open customer support tickets (BUG-BE-004)
    if (request.user!.role === 'TECHNICIAN') {
      return reply.status(403).send(
        errorResponse('FORBIDDEN', 'Technicians cannot open customer support tickets via this endpoint.', requestId)
      );
    }

    const parsed = createTicketSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid ticket payload', requestId)
      );
    }

    const { subject, category, priority, bookingId, customerId: parsedCustomerId, initialMessage } = parsed.data;
    let bookingCustomerId: string | undefined;

    // Validate customer ownership of linked booking
    if (bookingId) {
      const bRes = await tenantQuery(
        'SELECT id, customer_id FROM bookings WHERE id = $1 AND tenant_id = $2',
        [bookingId, tenantId],
        tenantId
      );
      if (bRes.rows.length === 0) {
        return reply.status(404).send(
          errorResponse('BOOKING_NOT_FOUND', 'Specified booking does not exist in this organization.', requestId)
        );
      }
      if (!['ADMIN', 'STAFF'].includes(request.user!.role) && bRes.rows[0].customer_id !== userId) {
        return reply.status(403).send(
          errorResponse('FORBIDDEN', 'You can only link support tickets to your own bookings.', requestId)
        );
      }
      bookingCustomerId = bRes.rows[0].customer_id;
    }

    const ticketNumber = `TICK-${Date.now().toString(36).toUpperCase()}-${crypto.randomInt(100, 1000)}`;

    const targetCustomerId = ['ADMIN', 'STAFF'].includes(request.user!.role)
      ? (parsedCustomerId || bookingCustomerId || userId)
      : userId;

    const txOutcome = await withTenantTransaction<
      | { ok: true; ticket: any }
      | { ok: false }
    >(tenantId, async (client) => {
      const userCheck = await client.query(
        'SELECT id, email FROM users WHERE id = $1 AND tenant_id = $2',
        [targetCustomerId, tenantId]
      );
      if (userCheck.rows.length === 0) {
        return { ok: false };
      }

      await client.query(
        `INSERT INTO customer_profiles (user_id, tenant_id, full_name)
         VALUES ($1, $2, $3)
         ON CONFLICT (user_id) DO NOTHING`,
        [targetCustomerId, tenantId, String(userCheck.rows[0].email).split('@')[0]]
      );

      const ticketRes = await client.query(
        `INSERT INTO support_tickets (
          tenant_id, ticket_number, customer_id, booking_id, subject, category, priority, status
        ) VALUES ($1, $2, $3, $4, $5, $6, $7, 'OPEN')
        RETURNING id, ticket_number, subject, category, priority, status, created_at`,
        [tenantId, ticketNumber, targetCustomerId, bookingId || null, subject, category, priority]
      );

      const ticket = ticketRes.rows[0];

      // Add initial message
      await client.query(
        `INSERT INTO ticket_messages (ticket_id, sender_id, message_body, attachments_urls)
         VALUES ($1, $2, $3, '[]'::jsonb)`,
        [ticket.id, userId, initialMessage]
      );

      return { ok: true, ticket };
    });

    if (!txOutcome.ok) {
      return reply.status(404).send(
        errorResponse('CUSTOMER_NOT_FOUND', 'Target customer not found in this organization.', requestId)
      );
    }

    const ticket = txOutcome.ticket;
    return reply.status(201).send(
      successResponse({
        ...ticket,
        ticketNumber: ticket.ticket_number,
        createdAt: ticket.created_at,
        message: 'Support ticket opened successfully'
      }, requestId)
    );
  });

  // 3. Get Support Ticket Thread
  fastify.get('/tickets/:id', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Get ticket details and conversation thread',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { id: ticketId } = request.params as { id: string };
    if (!z.string().uuid().safeParse(ticketId).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid ticket ID format.', requestId)
      );
    }

    const ticketRes = await tenantQuery(
      `SELECT 
        t.id,
        t.ticket_number as "ticketNumber",
        t.customer_id as "customerId",
        cp.full_name as "customerName",
        u.email as "customerEmail",
        t.booking_id as "bookingId",
        b.booking_reference as "bookingReference",
        t.subject,
        t.category,
        t.priority,
        t.status,
        t.assigned_staff_id as "assignedStaffId",
        sp.full_name as "assignedStaffName",
        t.created_at as "createdAt",
        t.updated_at as "updatedAt"
      FROM support_tickets t
      LEFT JOIN customer_profiles cp ON cp.user_id = t.customer_id
      LEFT JOIN users u ON u.id = t.customer_id
      LEFT JOIN bookings b ON b.id = t.booking_id
      LEFT JOIN staff_profiles sp ON sp.user_id = t.assigned_staff_id
      WHERE t.id = $1 AND t.tenant_id = $2`,
      [ticketId, tenantId],
      tenantId
    );

    if (ticketRes.rowCount === 0) {
      return reply.status(404).send(
        errorResponse('NOT_FOUND', 'Support ticket not found', requestId)
      );
    }

    // Enforce role-based ticket access
    const userRole = request.user!.role;
    const userId = request.user!.id;
    const isCustomerOwner = userRole === 'CUSTOMER' && ticketRes.rows[0].customerId === userId;
    const isAdmin = userRole === 'ADMIN';
    const isSupportStaff = userRole === 'STAFF' && (await AuthService.getUserPermissions(userRole)).includes('support:manage');

    if (!isCustomerOwner && !isAdmin && !isSupportStaff) {
      return reply.status(403).send(
        errorResponse('FORBIDDEN', 'You do not have authorization to view this support ticket.', requestId)
      );
    }

    const messagesRes = await tenantQuery(
      `SELECT 
        tm.id,
        tm.sender_id as "senderId",
        u.email as "senderEmail",
        u.role as "senderRole",
        tm.message_body as "messageBody",
        tm.attachments_urls as "attachmentsUrls",
        tm.created_at as "createdAt"
      FROM ticket_messages tm
      JOIN users u ON u.id = tm.sender_id
      WHERE tm.ticket_id = $1
      ORDER BY tm.created_at ASC`,
      [ticketId],
      tenantId
    );

    return reply.status(200).send(
      successResponse({
        ...ticketRes.rows[0],
        messages: messagesRes.rows.map((m: any) => ({
          ...m,
          attachmentsUrls: signStoredMediaUrls(m.attachmentsUrls, tenantId),
        })),
      }, requestId)
    );
  });

  // 4. Post Reply Message to Ticket
  fastify.post('/tickets/:id/messages', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Post reply message to support ticket thread',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const userId = request.user!.id;
    const { id: ticketId } = request.params as { id: string };
    if (!z.string().uuid().safeParse(ticketId).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid ticket ID format.', requestId)
      );
    }

    const parsed = postMessageSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Message body cannot be empty', requestId)
      );
    }

    // Verify ticket exists and belongs to tenant
    const tCheck = await tenantQuery(
      `SELECT id, customer_id FROM support_tickets WHERE id = $1 AND tenant_id = $2`,
      [ticketId, tenantId],
      tenantId
    );

    if (tCheck.rowCount === 0) {
      return reply.status(404).send(
        errorResponse('NOT_FOUND', 'Support ticket not found', requestId)
      );
    }

    // Enforce role-based reply access
    const userRole = request.user!.role;
    const isCustomerOwner = userRole === 'CUSTOMER' && tCheck.rows[0].customer_id === userId;
    const isAdmin = userRole === 'ADMIN';
    const isSupportStaff = userRole === 'STAFF' && (await AuthService.getUserPermissions(userRole)).includes('support:manage');

    if (!isCustomerOwner && !isAdmin && !isSupportStaff) {
      return reply.status(403).send(
        errorResponse('FORBIDDEN', 'You do not have authorization to post to this support ticket.', requestId)
      );
    }

    const normalizedAttachments = normalizeStoredMediaUrls(parsed.data.attachmentsUrls);
    const msgRow = await withTenantTransaction(tenantId, async (client) => {
      const msgRes = await client.query(
        `INSERT INTO ticket_messages (ticket_id, sender_id, message_body, attachments_urls)
         VALUES ($1, $2, $3, $4)
         RETURNING id, sender_id, message_body, attachments_urls, created_at`,
        [ticketId, userId, parsed.data.messageBody, JSON.stringify(normalizedAttachments)]
      );
      await client.query(`UPDATE support_tickets SET updated_at = NOW() WHERE id = $1`, [ticketId]);
      return msgRes.rows[0];
    });

    return reply.status(201).send(
      successResponse({
        id: msgRow.id,
        senderId: msgRow.sender_id,
        messageBody: msgRow.message_body,
        attachmentsUrls: signStoredMediaUrls(msgRow.attachments_urls, tenantId),
        createdAt: msgRow.created_at
      }, requestId)
    );
  });

  // 5. Update Ticket Status & Assignment (Admin/Staff)
  fastify.patch('/tickets/:id/status', {
    preHandler: [requirePermission('support:manage')],
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Update ticket resolution status or assigned agent',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { id: ticketId } = request.params as { id: string };
    if (!z.string().uuid().safeParse(ticketId).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid ticket ID format.', requestId)
      );
    }

    const parsed = updateTicketStatusSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid status update parameters', requestId)
      );
    }

    const { status, assignedStaffId } = parsed.data;

    let updateQuery = `UPDATE support_tickets SET updated_at = NOW()`;
    const params: any[] = [ticketId, tenantId];

    if (status) {
      params.push(status);
      updateQuery += `, status = $${params.length}`;
    }
    if (assignedStaffId !== undefined) {
      if (assignedStaffId !== null) {
        const staffCheck = await tenantQuery(
          `SELECT user_id FROM staff_profiles WHERE user_id = $1 AND tenant_id = $2`,
          [assignedStaffId, tenantId],
          tenantId
        );
        if (staffCheck.rows.length === 0) {
          return reply.status(400).send(
            errorResponse('INVALID_STAFF_ASSIGNMENT', 'Assigned staff member does not belong to this organization.', requestId)
          );
        }
      }
      params.push(assignedStaffId);
      updateQuery += `, assigned_staff_id = $${params.length}`;
    }

    updateQuery += ` WHERE id = $1 AND tenant_id = $2 RETURNING id, ticket_number, status, assigned_staff_id, updated_at`;

    const res = await tenantQuery(updateQuery, params, tenantId);
    if (res.rowCount === 0) {
      return reply.status(404).send(
        errorResponse('NOT_FOUND', 'Ticket not found', requestId)
      );
    }

    return reply.status(200).send(
      successResponse(res.rows[0], requestId)
    );
  });

  // ============================================================================
  // CUSTOMER REVIEWS & RATINGS
  // ============================================================================

  // 6. List Reviews
  fastify.get('/reviews', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'List verified customer reviews with provider filters',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { providerId } = request.query as { providerId?: string };
    if (providerId && !z.string().uuid().safeParse(providerId).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'providerId must be a valid UUID.', requestId)
      );
    }

    let query = `
      SELECT 
        r.id,
        r.booking_id as "bookingId",
        r.rating,
        r.comment,
        r.is_public as "isPublic",
        r.moderation_flagged as "moderationFlagged",
        r.provider_response as "providerResponse",
        r.created_at as "createdAt",
        cp.full_name as "customerName",
        pp.full_name as "providerName",
        s.name as "serviceName"
      FROM customer_reviews r
      JOIN bookings b ON b.id = r.booking_id
      JOIN services s ON s.id = b.service_id
      JOIN customer_profiles cp ON cp.user_id = r.customer_id
      JOIN provider_profiles pp ON pp.user_id = r.provider_id
      WHERE r.tenant_id = $1
    `;
    const params: any[] = [tenantId];

    if (providerId) {
      params.push(providerId);
      query += ` AND r.provider_id = $${params.length}`;
    }

    // Unless admin, only show public and unflagged reviews
    if (request.user?.role !== 'ADMIN' && request.user?.role !== 'STAFF') {
      query += ` AND r.is_public = TRUE AND r.moderation_flagged = FALSE`;
    }

    query += ` ORDER BY r.created_at DESC LIMIT 50`;

    const result = await tenantQuery(query, params, tenantId);

    return reply.status(200).send(
      successResponse(result.rows, requestId)
    );
  });

  // 7. Post Customer Review for Completed Booking
  fastify.post('/reviews', {
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Post rating and review for completed booking (Customer role)',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const userId = request.user!.id;

    const parsed = createReviewSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Rating must be between 1 and 5', requestId)
      );
    }

    const { bookingId, rating, comment } = parsed.data;

    // Verify booking is completed and belongs to user
    const bookRes = await tenantQuery(
      `SELECT id, customer_id, assigned_provider_id, status
       FROM bookings WHERE id = $1 AND tenant_id = $2`,
      [bookingId, tenantId],
      tenantId
    );

    if (bookRes.rowCount === 0) {
      return reply.status(404).send(
        errorResponse('NOT_FOUND', 'Booking not found', requestId)
      );
    }

    const booking = bookRes.rows[0];
    if (booking.customer_id !== userId) {
      return reply.status(403).send(
        errorResponse('FORBIDDEN', 'Only the booking customer can submit a review', requestId)
      );
    }

    if (booking.status !== 'COMPLETED' || !booking.assigned_provider_id) {
      return reply.status(400).send(
        errorResponse('INVALID_STATE', 'Reviews can only be submitted for completed bookings with an assigned provider', requestId)
      );
    }

    const reviewRes = await tenantQuery(
      `INSERT INTO customer_reviews (
        tenant_id, booking_id, customer_id, provider_id, rating, comment
      ) VALUES ($1, $2, $3, $4, $5, $6)
      ON CONFLICT (booking_id) DO UPDATE SET
        rating = $5, comment = $6, updated_at = NOW()
      RETURNING id, rating, comment, created_at`,
      [tenantId, bookingId, userId, booking.assigned_provider_id, rating, comment || null],
      tenantId
    );

    return reply.status(201).send(
      successResponse(reviewRes.rows[0], requestId)
    );
  });

  // 8. Moderate Review (Admin)
  fastify.patch('/reviews/:id/moderate', {
    preHandler: [requirePermission('support:manage'), blockInDemoMode('Moderating customer reviews')],
    schema: {
      tags: ['Support Desk & CRM'],
      summary: 'Admin review moderation toggle',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { id: reviewId } = request.params as { id: string };
    if (!z.string().uuid().safeParse(reviewId).success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid review ID format.', requestId)
      );
    }

    const parsed = moderateReviewSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid moderation parameters', requestId)
      );
    }

    const { isPublic, moderationFlagged } = parsed.data;

    const res = await tenantQuery(
      `UPDATE customer_reviews
       SET is_public = $1, moderation_flagged = $2, updated_at = NOW()
       WHERE id = $3 AND tenant_id = $4
       RETURNING id, is_public as "isPublic", moderation_flagged as "moderationFlagged"`,
      [isPublic, moderationFlagged, reviewId, tenantId],
      tenantId
    );

    if (res.rowCount === 0) {
      return reply.status(404).send(
        errorResponse('NOT_FOUND', 'Review not found', requestId)
      );
    }

    return reply.status(200).send(
      successResponse(res.rows[0], requestId)
    );
  });

  // ============================================================================
  // TENANT CMS & BRANDING CONFIGS (Protected Admin Update)
  // ============================================================================

  // 10. Update Tenant CMS Configs (Admin)
  fastify.put('/settings/cms', {
    preHandler: [requirePermission('system:settings:update'), blockInDemoMode('Updating tenant CMS configuration')],
    schema: {
      tags: ['Tenant CMS & Config'],
      summary: 'Update tenant white-label CMS marketing text and promos',
      security: [{ bearerAuth: [] }]
    }
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;

    const parsed = cmsConfigSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', 'Invalid CMS parameters', requestId)
      );
    }

    const { heroHeading, heroSubheading, searchPlaceholder, promoCouponCode, promoDiscountPercent } = parsed.data;

    await tenantQuery(
      `INSERT INTO tenant_cms_configs (
        tenant_id, hero_heading, hero_subheading, search_placeholder, promo_coupon_code, promo_discount_percent
      ) VALUES ($1, $2, $3, $4, $5, $6)
      ON CONFLICT (tenant_id) DO UPDATE SET
        hero_heading = $2,
        hero_subheading = $3,
        search_placeholder = $4,
        promo_coupon_code = $5,
        promo_discount_percent = $6,
        updated_at = NOW()`,
      [tenantId, heroHeading, heroSubheading, searchPlaceholder, promoCouponCode || null, promoDiscountPercent ?? null],
      tenantId
    );

    return reply.status(200).send(
      successResponse({ updated: true, heroHeading, heroSubheading }, requestId)
    );
  });

  // ============================================================================
  // DIRECT SMS DISPATCH & SAFETY INCIDENTS
  // ============================================================================

  const sendSmsSchema = z.object({
    recipientPhone: z.string().trim().min(5).max(32),
    recipientName: z.string().trim().max(120).optional(),
    message: z.string().trim().min(1).max(1000),
    bookingId: z.string().uuid().optional(),
  });

  fastify.post('/sms/send', {
    preHandler: [requirePermission('support:manage')],
    config: { rateLimit: { max: 20, timeWindow: '1 minute' } },
    schema: {
      tags: ['Support & Communications'],
      summary: 'Send or queue a direct SMS message to a customer or technician',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const parsed = sendSmsSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid SMS payload.', requestId)
      );
    }

    const { recipientPhone, recipientName, message, bookingId } = parsed.data;
    const secrets = await resolveTenantIntegrationSecrets(tenantId);
    const isDemoMode = env.APP_DEMO_MODE === 'true';

    let status: 'SENT' | 'PENDING' | 'FAILED' = 'PENDING';
    let delivered = false;
    let providerConfigured = false;
    let providerMessageId: string | null = null;
    let errorMessage: string | null = null;

    if (isDemoMode) {
      status = 'SENT';
      delivered = true;
      providerConfigured = true;
      providerMessageId = `sms_demo_${Date.now()}`;
    } else if (
      secrets.twilioEnabled &&
      secrets.twilioAccountSid &&
      secrets.twilioAuthToken &&
      secrets.twilioFromNumber
    ) {
      providerConfigured = true;
      try {
        const authHeader = Buffer.from(`${secrets.twilioAccountSid}:${secrets.twilioAuthToken}`).toString('base64');
        const formBody = new URLSearchParams({
          To: recipientPhone,
          From: secrets.twilioFromNumber,
          Body: message,
        });
        const twilioRes = await fetch(
          `https://api.twilio.com/2010-04-01/Accounts/${encodeURIComponent(secrets.twilioAccountSid)}/Messages.json`,
          {
            method: 'POST',
            headers: {
              Authorization: `Basic ${authHeader}`,
              'Content-Type': 'application/x-www-form-urlencoded',
            },
            body: formBody.toString(),
            signal: AbortSignal.timeout(10000),
          }
        );
        const twilioData: any = await twilioRes.json().catch(() => ({}));
        if (twilioRes.ok && twilioData?.sid) {
          status = 'SENT';
          delivered = true;
          providerMessageId = String(twilioData.sid);
        } else {
          status = 'FAILED';
          errorMessage = twilioData?.message || `Twilio API returned status ${twilioRes.status}`;
        }
      } catch (err: any) {
        status = 'FAILED';
        errorMessage = err?.message || 'Twilio network dispatch error';
      }
    } else {
      errorMessage = 'Twilio SMS gateway is not configured; notification queued as PENDING.';
    }

    const logRes = await withTenantTransaction<{ id: string; created_at: string }>(tenantId, async (client) => {
      const inserted = await client.query<{ id: string; created_at: string }>(
        `INSERT INTO notification_logs (
          tenant_id, recipient_user_id, channel, template_type, destination,
          status, provider_response_id, error_message
        ) VALUES ($1, $2, 'SMS', 'DIRECT_SMS', $3, $4, $5, $6)
        RETURNING id, created_at`,
        [tenantId, null, recipientPhone, status, providerMessageId, errorMessage]
      );

      await client.query(
        `INSERT INTO audit_logs (
          tenant_id, actor_id, actor_role, action, resource_type, resource_id, diff_payload
        ) VALUES ($1, $2, $3, 'SMS_DISPATCHED', 'notification_logs', $4, $5)`,
        [
          tenantId,
          request.user?.id || null,
          request.user?.role || null,
          inserted.rows[0].id,
          JSON.stringify({
            recipientPhone,
            recipientName: recipientName || null,
            bookingId: bookingId || null,
            messagePreview: message.slice(0, 160),
            status,
            providerConfigured,
          }),
        ]
      );

      return inserted.rows[0];
    });

    return reply.status(201).send(
      successResponse(
        {
          id: logRes.id,
          status,
          delivered,
          providerConfigured,
          recipientPhone,
          recipientName: recipientName || null,
          message,
          providerMessageId,
          errorMessage,
          createdAt: logRes.created_at,
        },
        requestId
      )
    );
  });

  fastify.get('/incidents', {
    preHandler: [requirePermission('support:manage')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'List tenant safety and operational incidents backed by support_tickets',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;

    const res = await tenantQuery(
      `SELECT st.id,
              st.ticket_number AS "ticketNumber",
              st.subject,
              st.incident_category AS "incidentCategory",
              st.priority,
              st.status,
              st.booking_id AS "bookingId",
              st.customer_id AS "customerId",
              st.created_at AS "createdAt",
              st.updated_at AS "updatedAt",
              b.booking_reference AS "bookingReference",
              cp.full_name AS "customerName",
              COALESCE(
                (SELECT tm.message_body FROM ticket_messages tm WHERE tm.ticket_id = st.id ORDER BY tm.created_at ASC LIMIT 1),
                st.subject
              ) AS description
       FROM support_tickets st
       LEFT JOIN bookings b ON b.id = st.booking_id AND b.tenant_id = st.tenant_id
       LEFT JOIN customer_profiles cp ON cp.user_id = st.customer_id AND cp.tenant_id = st.tenant_id
       WHERE st.tenant_id = $1 AND st.category = 'INCIDENT'
       ORDER BY st.created_at DESC
       LIMIT 100`,
      [tenantId],
      tenantId
    );

    const mapped = res.rows.map((r: any) => ({
      ...r,
      title: r.subject,
      severity: r.priority === 'URGENT' ? 'CRITICAL' : r.priority === 'NORMAL' ? 'MEDIUM' : r.priority,
    }));

    return reply.status(200).send(successResponse(mapped, requestId));
  });

  const createIncidentSchema = z.object({
    subject: z.string().trim().min(3).max(255),
    description: z.string().trim().min(3).max(2000),
    severity: z.enum(['LOW', 'MEDIUM', 'NORMAL', 'HIGH', 'URGENT', 'CRITICAL']).default('HIGH'),
    incidentCategory: z.string().trim().max(100).optional(),
    bookingId: z.string().uuid().optional(),
    customerId: z.string().uuid().optional(),
  });

  fastify.post('/incidents', {
    preHandler: [requirePermission('support:manage'), blockInDemoMode('Create safety incident')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'Create a safety or escalation incident',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const parsed = createIncidentSchema.safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid incident payload.', requestId)
      );
    }

    const { subject, description, severity, bookingId, customerId } = parsed.data;
    const dbPriority = severity === 'CRITICAL' ? 'URGENT' : severity === 'MEDIUM' ? 'NORMAL' : severity;
    const ticketNumber = `INC-${Date.now().toString().slice(-6)}-${Math.floor(Math.random() * 900 + 100)}`;

    const created = await withTenantTransaction<{ ok: true; row: any } | { ok: false; status: number; code: string; message: string }>(
      tenantId,
      async (client) => {
        let targetCustomerId = customerId || null;
        if (bookingId) {
          const bRes = await client.query<{ customer_id: string }>(
            'SELECT customer_id FROM bookings WHERE id = $1 AND tenant_id = $2',
            [bookingId, tenantId]
          );
          if (bRes.rowCount === 0) {
            return { ok: false, status: 404, code: 'BOOKING_NOT_FOUND', message: 'Referenced booking not found.' };
          }
          targetCustomerId = bRes.rows[0].customer_id;
        } else if (targetCustomerId) {
          const cRes = await client.query(
            'SELECT user_id FROM customer_profiles WHERE user_id = $1 AND tenant_id = $2',
            [targetCustomerId, tenantId]
          );
          if (cRes.rowCount === 0) {
            return { ok: false, status: 404, code: 'CUSTOMER_NOT_FOUND', message: 'Referenced customer profile not found.' };
          }
        }

        const incidentCategory = String((parsed.data as any).incidentCategory || 'Safety').slice(0, 30);
        const tRes = await client.query(
          `INSERT INTO support_tickets (
            tenant_id, ticket_number, customer_id, booking_id, subject, category, incident_category, priority, status
          ) VALUES ($1, $2, $3, $4, $5, 'INCIDENT', $6, $7, 'OPEN')
          RETURNING id, ticket_number AS "ticketNumber", subject, incident_category AS "incidentCategory", priority, status, booking_id AS "bookingId", customer_id AS "customerId", created_at AS "createdAt"`,
          [tenantId, ticketNumber, targetCustomerId, bookingId || null, subject, incidentCategory, dbPriority]
        );
        const ticket = tRes.rows[0];

        if (request.user?.id) {
          await client.query(
            `INSERT INTO ticket_messages (ticket_id, sender_id, message_body) VALUES ($1, $2, $3)`,
            [ticket.id, request.user.id, description]
          );
        }

        await client.query(
          `INSERT INTO audit_logs (
            tenant_id, actor_id, actor_role, action, resource_type, resource_id, diff_payload
          ) VALUES ($1, $2, $3, 'INCIDENT_CREATED', 'support_tickets', $4, $5)`,
          [tenantId, request.user?.id || null, request.user?.role || null, ticket.id, JSON.stringify({ subject, severity, dbPriority })]
        );

        return { ok: true, row: ticket };
      }
    );

    if (!created.ok) {
      return reply.status(created.status).send(errorResponse(created.code, created.message, requestId));
    }

    return reply.status(201).send(
      successResponse(
        {
          ...created.row,
          title: created.row.subject,
          description,
          severity,
        },
        requestId
      )
    );
  });

  fastify.patch('/incidents/:id/resolve', {
    preHandler: [requirePermission('support:manage'), blockInDemoMode('Resolve safety incident')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'Resolve a safety or escalation incident',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { id } = request.params as any;
    if (!z.string().uuid().safeParse(id).success) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Valid incident UUID is required.', requestId));
    }

    const resolveSchema = z.object({
      resolutionNotes: z.string().trim().max(2000).optional(),
    });
    const parsed = resolveSchema.safeParse(request.body || {});
    const resolutionNotes = parsed.success ? parsed.data.resolutionNotes : undefined;

    const updated = await withTenantTransaction(tenantId, async (client) => {
      const res = await client.query(
        `UPDATE support_tickets
         SET status = 'RESOLVED', updated_at = NOW()
         WHERE id = $1 AND tenant_id = $2 AND category = 'INCIDENT'
         RETURNING id, ticket_number AS "ticketNumber", subject, priority, status, updated_at AS "updatedAt"`,
        [id, tenantId]
      );
      if (res.rowCount === 0) return null;

      if (resolutionNotes && request.user?.id) {
        await client.query(
          `INSERT INTO ticket_messages (ticket_id, sender_id, message_body) VALUES ($1, $2, $3)`,
          [id, request.user.id, `[RESOLVED] ${resolutionNotes}`]
        );
      }

      await client.query(
        `INSERT INTO audit_logs (
          tenant_id, actor_id, actor_role, action, resource_type, resource_id, diff_payload
        ) VALUES ($1, $2, $3, 'INCIDENT_RESOLVED', 'support_tickets', $4, $5)`,
        [tenantId, request.user?.id || null, request.user?.role || null, id, JSON.stringify({ resolutionNotes: resolutionNotes || null })]
      );

      return res.rows[0];
    });

    if (!updated) {
      return reply.status(404).send(errorResponse('NOT_FOUND', 'Incident not found.', requestId));
    }

    return reply.status(200).send(successResponse({ resolved: true, ...updated }, requestId));
  });

  // 13. SMS Gateway Status & Recent Deliveries
  fastify.get('/sms/status', {
    preHandler: [requirePermission('support:manage')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'Get Twilio SMS configuration status and recent SMS delivery logs',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const secrets = await resolveTenantIntegrationSecrets(tenantId);
    const configured = Boolean(
      secrets.twilioEnabled &&
      secrets.twilioAccountSid &&
      secrets.twilioAuthToken &&
      secrets.twilioFromNumber
    );
    const logsRes = await tenantQuery(
      `SELECT id, destination, status, provider_response_id AS "providerMessageId",
              error_message AS "errorMessage", created_at AS "createdAt"
       FROM notification_logs
       WHERE tenant_id = $1 AND channel = 'SMS'
       ORDER BY created_at DESC
       LIMIT 30`,
      [tenantId],
      tenantId
    );
    const maskedFrom = secrets.twilioFromNumber
      ? `•••${secrets.twilioFromNumber.slice(-4)}`
      : null;
    return reply.status(200).send(
      successResponse({
        provider: 'twilio',
        configured,
        demoMode: env.APP_DEMO_MODE === 'true',
        fromNumberMasked: maskedFrom,
        recentLogs: logsRes.rows,
      }, requestId)
    );
  });

  // 14. Customer Communications History (SMS + Tickets + Booking Chat)
  fastify.get('/communications/:customerId', {
    preHandler: [requirePermission('support:manage')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'Get unified customer communication timeline across SMS logs, tickets, and booking chat',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const { customerId } = request.params as { customerId: string };
    if (!z.string().uuid().safeParse(customerId).success) {
      return reply.status(400).send(errorResponse('VALIDATION_ERROR', 'Valid customer UUID is required.', requestId));
    }

    const custRes = await tenantQuery<{ full_name: string; email: string; phone: string | null }>(
      `SELECT cp.full_name, u.email, u.phone
       FROM customer_profiles cp
       JOIN users u ON u.id = cp.user_id
       WHERE cp.user_id = $1 AND cp.tenant_id = $2`,
      [customerId, tenantId],
      tenantId
    );
    if (custRes.rows.length === 0) {
      return reply.status(404).send(errorResponse('CUSTOMER_NOT_FOUND', 'Customer not found.', requestId));
    }
    const cust = custRes.rows[0];

    const [smsRes, ticketsRes, messagesRes] = await Promise.all([
      tenantQuery(
        `SELECT id, channel, template_type AS "templateType", destination, status, error_message AS "errorMessage", created_at AS "createdAt"
         FROM notification_logs
         WHERE tenant_id = $1 AND (recipient_user_id = $2 OR ($3::text IS NOT NULL AND destination = $3))
         ORDER BY created_at DESC LIMIT 30`,
        [tenantId, customerId, cust.phone || null],
        tenantId
      ),
      tenantQuery(
        `SELECT id, ticket_number AS "ticketNumber", subject, category, priority, status, created_at AS "createdAt"
         FROM support_tickets
         WHERE tenant_id = $1 AND customer_id = $2
         ORDER BY created_at DESC LIMIT 20`,
        [tenantId, customerId],
        tenantId
      ),
      tenantQuery(
        `SELECT m.id, m.booking_id AS "bookingId", b.booking_reference AS "bookingReference",
                m.sender_role AS "senderRole", m.message_body AS "messageText", m.created_at AS "createdAt"
         FROM booking_messages m
         JOIN bookings b ON b.id = m.booking_id
         WHERE m.tenant_id = $1 AND b.customer_id = $2
         ORDER BY m.created_at DESC LIMIT 50`,
        [tenantId, customerId],
        tenantId
      ),
    ]);

    return reply.status(200).send(
      successResponse({
        customerId,
        customerName: cust.full_name,
        email: cust.email,
        phone: cust.phone,
        notifications: smsRes.rows,
        tickets: ticketsRes.rows,
        bookingMessages: messagesRes.rows,
      }, requestId)
    );
  });

  // 15. Staff Daily Operations Handover Reports
  fastify.get('/daily-reports', {
    preHandler: [requirePermission('support:manage')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'List staff daily shift handover reports',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const res = await tenantQuery(
      `SELECT r.id, r.staff_user_id AS "staffUserId", r.report_date AS "reportDate",
              r.reference_code AS "referenceCode",
              r.shift_label AS "shiftWindow", r.bookings_handled_count AS "jobsCompleted",
              r.tickets_resolved_count AS "ticketsResolved", r.incidents_escalated_count AS "escalationsCount",
              r.summary_notes AS "highlights", r.handover_notes AS "blockers", r.status,
              r.created_at AS "createdAt",
              COALESCE(sp.full_name, ap.full_name, u.email) AS "authorName"
       FROM staff_daily_reports r
       JOIN users u ON u.id = r.staff_user_id
       LEFT JOIN staff_profiles sp ON sp.user_id = r.staff_user_id AND sp.tenant_id = r.tenant_id
       LEFT JOIN admin_profiles ap ON ap.user_id = r.staff_user_id AND ap.tenant_id = r.tenant_id
       WHERE r.tenant_id = $1
       ORDER BY r.report_date DESC, r.created_at DESC
       LIMIT 60`,
      [tenantId],
      tenantId
    );
    return reply.status(200).send(successResponse(res.rows, requestId));
  });

  fastify.post('/daily-reports', {
    preHandler: [requirePermission('support:manage'), blockInDemoMode('Submit daily staff handover report')],
    schema: {
      tags: ['Support & Communications'],
      summary: 'Submit a daily operations shift handover report',
      security: [{ bearerAuth: [] }],
    },
  }, async (request, reply) => {
    const requestId = request.id || `req_${Date.now()}`;
    const tenantId = request.tenantId;
    const parsed = z.object({
      reportDate: z.string().regex(/^\d{4}-\d{2}-\d{2}$/).optional(),
      shiftWindow: z.string().trim().min(1).max(40).default('FULL_DAY'),
      jobsCompleted: z.number().int().min(0).default(0),
      ticketsResolved: z.number().int().min(0).default(0),
      escalationsCount: z.number().int().min(0).default(0),
      highlights: z.string().trim().min(3).max(4000),
      blockers: z.string().trim().max(2000).nullable().optional(),
    }).safeParse(request.body);
    if (!parsed.success) {
      return reply.status(400).send(
        errorResponse('VALIDATION_ERROR', parsed.error.issues[0]?.message || 'Invalid daily report payload.', requestId)
      );
    }

    const d = parsed.data;
    const reportDate = d.reportDate || new Date().toISOString().slice(0, 10);
    const refCode = `DR-${reportDate.replace(/-/g, '')}-${String(request.user!.id).slice(0, 6).toUpperCase()}`;
    const created = await withTenantTransaction(tenantId, async (client) => {
      const ins = await client.query(
        `INSERT INTO staff_daily_reports (
          tenant_id, staff_user_id, report_date, reference_code, shift_label,
          bookings_handled_count, tickets_resolved_count, incidents_escalated_count, summary_notes, handover_notes
        ) VALUES ($1, $2, $3::date, $4, $5, $6, $7, $8, $9, $10)
        ON CONFLICT (tenant_id, staff_user_id, report_date) DO UPDATE SET
          shift_label = EXCLUDED.shift_label,
          bookings_handled_count = EXCLUDED.bookings_handled_count,
          tickets_resolved_count = EXCLUDED.tickets_resolved_count,
          incidents_escalated_count = EXCLUDED.incidents_escalated_count,
          summary_notes = EXCLUDED.summary_notes,
          handover_notes = EXCLUDED.handover_notes,
          updated_at = NOW()
        RETURNING id, report_date AS "reportDate", reference_code AS "referenceCode", shift_label AS "shiftWindow",
                  bookings_handled_count AS "jobsCompleted", tickets_resolved_count AS "ticketsResolved",
                  incidents_escalated_count AS "escalationsCount", summary_notes AS "highlights",
                  handover_notes AS "blockers", created_at AS "createdAt"`,
        [tenantId, request.user!.id, reportDate, refCode, d.shiftWindow, d.jobsCompleted, d.ticketsResolved, d.escalationsCount, d.highlights, d.blockers ?? null]
      );
      return ins.rows[0];
    });

    return reply.status(201).send(successResponse(created, requestId));
  });
  });
}
