import { z } from 'zod';
import net from 'node:net';

const SIGNED_UPLOAD_PATH_REGEX =
  /^\/api\/v1\/uploads\/([0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12})\/[a-zA-Z0-9][a-zA-Z0-9._-]{0,127}(\?[a-zA-Z0-9=&_%-]+)?$/i;

function isPrivateOrRestrictedHost(rawHostname: string): boolean {
  const host = rawHostname.trim().toLowerCase().replace(/^\[|\]$/g, '');
  if (!host) return true;
  if (host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.local') || host.endsWith('.internal')) {
    return true;
  }

  const ipVersion = net.isIP(host);
  if (ipVersion === 4) {
    const parts = host.split('.').map(Number);
    if (parts.length !== 4 || parts.some((p) => Number.isNaN(p))) return true;
    const [a, b] = parts;
    if (a === 0 || a === 10 || a === 127) return true;
    if (a === 169 && b === 254) return true; // link-local / cloud metadata
    if (a === 172 && b >= 16 && b <= 31) return true;
    if (a === 192 && b === 168) return true;
    if (a === 100 && b >= 64 && b <= 127) return true; // CGNAT
  } else if (ipVersion === 6) {
    if (host === '::' || host === '::1') return true;
    if (host.startsWith('fe80:') || host.startsWith('fc') || host.startsWith('fd')) return true;
    if (host.startsWith('::ffff:')) {
      return isPrivateOrRestrictedHost(host.slice('::ffff:'.length));
    }
  }
  return false;
}

/**
 * Validates that a supplied media URL is either a strict public `https://` URL
 * (blocking loopback/private/metadata IPs) or a signed internal `/api/v1/uploads/:tenantId/:filename?...` path.
 * Rejects `javascript:`, `data:`, `http://`, `file:`, relative paths, and `..`.
 */
export function isSafeMediaUrl(value: string, expectedTenantId?: string): boolean {
  if (!value || typeof value !== 'string') return false;
  if (value.length > 2048) return false;
  if (/[\s\x00-\x1f\x7f]/.test(value)) return false;
  if (value.includes('..')) return false;

  const uploadMatch = SIGNED_UPLOAD_PATH_REGEX.exec(value);
  if (uploadMatch) {
    if (expectedTenantId && uploadMatch[1].toLowerCase() !== expectedTenantId.toLowerCase()) {
      return false;
    }
    return true;
  }

  try {
    const parsed = new URL(value);
    if (parsed.protocol !== 'https:' || !parsed.hostname) return false;
    return !isPrivateOrRestrictedHost(parsed.hostname);
  } catch {
    return false;
  }
}

export const safeMediaUrlSchema = z
  .string()
  .trim()
  .refine((v) => isSafeMediaUrl(v), {
    message: 'URL must be a valid public https:// URL or signed /api/v1/uploads/... path.',
  });
