# ==============================================================================
# ServicePro OS — Fastify Backend Production Dockerfile
# Multi-stage minimal Alpine Node.js 22 LTS container
# ==============================================================================

# Stage 1: Build & Compile TypeScript
FROM node:22-alpine AS builder

WORKDIR /app

# Copy package manifests
COPY package*.json ./

# Install all dependencies (including devDependencies for build)
RUN npm ci

# Copy TypeScript source and migration files
COPY tsconfig.json ./
COPY src/ ./src/

# Compile TypeScript to dist/
RUN npm run build

# Stage 2: Production Runtime
FROM node:22-alpine AS runner

WORKDIR /app

ENV NODE_ENV=production
ENV PORT=3000

# Install production dependencies only
COPY package*.json ./
RUN npm ci --omit=dev && npm cache clean --force

# Copy compiled JavaScript output, migration SQL scripts, and container startup runner
COPY --from=builder /app/dist ./dist
COPY --from=builder /app/src/database/migrations ./dist/database/migrations
COPY scripts/start-railway.mjs ./scripts/start-railway.mjs

# Create writable upload directory for non-root node user
RUN mkdir -p /app/uploads && chown -R node:node /app/uploads

# Expose API port
EXPOSE 3000

# Non-root user for security
USER node

HEALTHCHECK --interval=30s --timeout=5s --start-period=15s --retries=3 \
  CMD node -e "fetch('http://127.0.0.1:' + (process.env.PORT || 3000) + '/health').then(r=>r.ok?process.exit(0):process.exit(1)).catch(()=>process.exit(1))"

# Auto-run pending migrations (+ optional idempotent seed) then start Fastify server
CMD ["node", "scripts/start-railway.mjs"]
