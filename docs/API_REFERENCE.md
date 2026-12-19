# OmniMemory AI — REST API Reference (`/api/v1`)

All endpoints accept and return `application/json`. Errors follow RFC 7807 `ProblemDetail` (`application/problem+json`).  
Interactive Swagger UI is available at `/swagger-ui/index.html` (OpenAPI 3.1 JSON at `/v3/api-docs`).

---

## Authentication
All `/api/v1/**` endpoints **except** `GET /api/v1/health` and `POST /api/v1/users` require:
- `X-API-Key: <apiKey>` **or**
- `Authorization: Bearer <apiKey>`

---

## 1. Health
- `GET /api/v1/health` — Public liveness check → `200 OK` `{ "status": "UP", "service": "omnimemory-ai", "timestamp": "..." }`.
- `GET /api/v1/health/ready` — Public database readiness check (`SELECT 1`) → `200 OK` `{ "status": "UP", "database": "UP", "timestamp": "..." }` or `503 Service Unavailable`.

## 2. Users
- `POST /api/v1/users` — Public registration (rate-limited: `60 req/min` default; requires `X-Registration-Token` if `omnimemory.auth.registration-token` / `OMNIMEMORY_REGISTRATION_TOKEN` is configured).
  - Body: `{ "username": "alice", "email": "alice@example.com" }`
  - Returns `201 Created`: `{ "id", "username", "email", "apiKey", "createdAt" }` (`apiKey` shown once).
- `GET /api/v1/users/me` — Authenticated user profile → `200 OK` `{ "id", "username", "email", "active", "createdAt" }`.

## 3. API Keys (`/api/v1/auth/keys`, rate-limited)
- `POST /api/v1/auth/keys` — Issue a new key `{ "label": "claude", "expiresAt": "2027-01-01T00:00:00Z" }` (optional `expiresAt`) → `201 Created`.
- `GET /api/v1/auth/keys` — List user's keys (masked `keyPrefix` only) → `200 OK`.
- `POST /api/v1/auth/keys/{keyId}/rotate` — Revoke old key and issue replacement → `200 OK`.
- `DELETE /api/v1/auth/keys/{keyId}` — Revoke key → `204 No Content`.

## 4. Projects (`/api/v1/projects`)
- `POST /api/v1/projects` — `{ "name", "description" }` → `201 Created`.
- `GET /api/v1/projects?archived=false` — List user's projects → `200 OK`.
- `GET /api/v1/projects/{projectId}` — Get owned project → `200 OK` (`404` if not owned).
- `PATCH /api/v1/projects/{projectId}` — `{ "name", "description", "archived" }` → `200 OK`.

## 5. Sessions (`/api/v1/sessions`)
- `POST /api/v1/sessions` — `{ "projectId" (optional), "clientPlatform" }` → `201 Created` (`ACTIVE`).
- `GET /api/v1/sessions?projectId=...&status=ACTIVE|CLOSED` — List user's sessions → `200 OK`.
- `GET /api/v1/sessions/{sessionId}` — Get owned session → `200 OK`.
- `POST /api/v1/sessions/{sessionId}/close` — Mark `CLOSED` and set `endedAt` (idempotent) → `200 OK`.

## 6. Conversations & Messages (`/api/v1/conversations`)
- `POST /api/v1/conversations` — `{ "projectId", "sessionId", "title", "externalThreadId" }` → `201 Created`.
- `GET /api/v1/conversations?projectId=...&sessionId=...` — List user's conversations → `200 OK`.
- `GET /api/v1/conversations/{conversationId}` — Get owned conversation → `200 OK`.
- `POST /api/v1/conversations/{conversationId}/messages` — `{ "role": "USER|ASSISTANT|SYSTEM|TOOL", "content" }` → `201 Created` (auto-increments `sequenceNumber`).
- `GET /api/v1/conversations/{conversationId}/messages?page=0&size=50` — Ordered paginated messages (`size` clamped `1..200`) → `200 OK`.

## 7. Memories (`/api/v1/memories`)
- `POST /api/v1/memories` — `{ "scope": "GLOBAL|PROJECT|SESSION", "projectId", "sessionId", "sourceConversationId", "sourceMessageId", "supersedesMemoryId", "category": "PREFERENCE|DECISION|FACT|TASK", "title", "content", "tags", "importance": 1..5, "confidence": 0.0..1.0, "expiresAt" }` → `201 Created` (returns `deduplicated` & `conflictDetected` flags).
- `GET /api/v1/memories?scope=...&projectId=...&sessionId=...&category=...&query=...&active=true` → `200 OK`.
- `GET /api/v1/memories/{memoryId}` → `200 OK`.
- `GET /api/v1/memories/{memoryId}/history` — Chronological version history (oldest → newest) → `200 OK`.
- `GET /api/v1/memories/page?scope=...&projectId=...&sessionId=...&active=true&page=0&size=20` — DB-level paginated memories → `200 OK` (`Page<MemoryResponse>`).
- `PATCH /api/v1/memories/{memoryId}` — Updating `title`/`content` creates a new version and supersedes the prior record → `200 OK`.
- `DELETE /api/v1/memories/expired` — Deactivate all expired active memories owned by the user → `200 OK` `{ "deactivatedCount": ... }`.
- `DELETE /api/v1/memories/{memoryId}` — Soft-deactivates (`active=false`) → `204 No Content`.
- `GET /api/v1/memories/export?includeInactive=false` — Export owned memories as `{ "exportedAt", "count", "memories" }` → `200 OK`.
- `POST /api/v1/memories/import` — Batch import `{ "memories": [ ... ] }` (up to 500 items per request) with deduplication → `201 Created` `{ "totalSubmitted", "imported", "deduplicated", "memories" }`.

## 8. Context Assembly (`/api/v1/context`)
- `GET /api/v1/context?projectId=...&sessionId=...&query=...&memoryLimit=20&messageLimit=10&maxChars=8000` → `200 OK` (`ContextResponse` with ranked `memories`, `recentMessages`, `project`, `sourceIds`, `scopesIncluded`, `metadata`, `formattedContext`).

## 9. MCP Streamable HTTP (`/api/v1/mcp`)
- `POST /api/v1/mcp` (requires `Accept: application/json, text/event-stream`, `X-API-Key`, and `Mcp-Session-Id` after `initialize`). Exposes `search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, `delete_memory`.
