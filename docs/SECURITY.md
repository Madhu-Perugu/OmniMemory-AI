# OmniMemory AI — Security Architecture & Threat Model

*(Note: This document describes implemented controls and known limitations based on code review and automated/runtime tests. No external third-party penetration test or formal certification has been performed.)*

---

## 1. Authentication Design
- **API Keys (`ApiKey` + `ApiKeyHasher`):**
  - 256-bit random keys (`SecureRandom`, `omni_` prefix) are generated on registration (`POST /api/v1/users`) and key creation/rotation (`/api/v1/auth/keys`).
  - Only the **SHA-256 hex hash** (`keyHash`) and a 12-char masked prefix (`keyPrefix`) are stored in SQLite (`api_keys`). Raw keys are returned once and never logged.
- **Filter Enforcement (`ApiKeyAuthFilter`):**
  - All `/api/v1/**` endpoints (including `/api/v1/mcp`) require `X-API-Key` or `Authorization: Bearer <key>`, except `GET /api/v1/health` and `POST /api/v1/users`.
  - Rejects missing, unknown, revoked (`revoked=true`), expired (`expiresAt <= now`), and inactive-user keys with `401 Unauthorized`.
  - Updates `lastUsedAt` on valid authentication.

## 2. Authorization & Data Isolation
- **Tenant Isolation:** Every protected REST controller injects `@CurrentUser UserPrincipal`, and every MCP tool extracts `UserPrincipal` from `McpTransportContext` (via `McpTransportContextExtractor<ServerRequest>`).
- **No Caller-Supplied `userId`:** Neither REST DTOs nor MCP tool schemas accept `userId`.
- **Ownership Checks:** All repository queries (`findByIdAndUserId`, `findAllByUserId...`) and cross-entity links (`projectId`, `sessionId`, `sourceConversationId`, `sourceMessageId`) verify ownership, returning `404 Not Found` on unauthorized IDs to avoid resource enumeration.

## 3. Input Validation, SQL Injection & Error Handling
- Jakarta Bean Validation (`@NotBlank`, `@Email`, `@Size`, `@Min`, `@Max`, `@DecimalMin`, `@DecimalMax`) on DTOs; parameterized JPA/JPQL queries only (no string-concatenated SQL).
- `GlobalExceptionHandler` maps exceptions to RFC 7807 `ProblemDetail` and suppresses stack traces/DB details (`server.error.include-stacktrace: never`).

## 4. Rate Limiting & Proxy Considerations
- `RateLimitFilter` enforces a sliding-window limit (`omnimemory.rate-limit.requests-per-minute`, default `60/min`) on `POST /api/v1/users`, `/api/v1/auth/keys/**`, and `/api/v1/mcp`, returning `429 Too Many Requests` and evicting stale buckets when `> 10,000` keys are tracked.
- Keys buckets by `request.getRemoteAddr()` + URI; `X-Forwarded-For` is intentionally **not** trusted by default to prevent spoofing.

## 5. Deployment Security Requirements & Known Limitations
- **TLS:** Run behind a reverse proxy (Nginx/Caddy/ALB) with HTTPS when exposed beyond `localhost`.
- **Public Registration:** `POST /api/v1/users` is open (rate-limited at `60/min`) for MVP self-service; restrict or require an admin/bootstrap token for private deployments.
- **SQLite File Permissions:** Restrict OS file permissions (`chmod 600` / owner-only ACL) on `omnimemory.db`, `-wal`, and `-shm`.
- **CORS:** Default same-origin (no wildcard CORS configured).
