# OmniMemory AI v1.0.0 — Release Notes

**Release Date:** 2026-12-04  
**Recommended Tag:** `v1.0.0`  
**Stack:** Java 25, Spring Boot 3.5.7, Spring AI 1.1.8, MCP SDK 0.18.3, Spring Data JPA / Hibernate 6.6.33, SQLite JDBC 3.49.1.0

---

## Highlights

**"One memory. Every AI. Zero repeated explanations."**

OmniMemory AI `v1.0.0` delivers a centralized, persistent, user-isolated memory and context backend accessible over both REST (`/api/v1/**`) and MCP Streamable HTTP (`/api/v1/mcp`).

## Main Capabilities

- **REST API (`/api/v1/**`)**: User registration (`POST /api/v1/users`), profile lookup (`GET /api/v1/users/me`), multi-key management (`POST/GET/DELETE /api/v1/auth/keys`, `/rotate`), projects, sessions, conversations, messages, memory CRUD, and ranked context assembly (`GET /api/v1/context`).
- **MCP Streamable HTTP Server (`/api/v1/mcp`)**: Spring AI MCP Server (`STREAMABLE` / `SYNC`) exposing six user-isolated tools:
  - `save_memory`
  - `search_memories`
  - `get_context`
  - `list_memories`
  - `update_memory`
  - `delete_memory`
- **Authentication & Security**:
  - `X-API-Key` and `Authorization: Bearer <key>` authentication via `ApiKeyAuthFilter`
  - SHA-256 hashed API key storage (`ApiKeyHasher`), key rotation, revocation, and expiration
  - `McpTransportContext` principal propagation (no `userId` parameter exposed in MCP tool schemas)
  - Per-user RPM rate limiting (`RateLimitFilter` with `MAX_TRACKED_BUCKETS = 10_000` stale-bucket eviction)
  - Hardened `GlobalExceptionHandler` (`400` malformed JSON / type mismatch, `404` `NoResourceFoundException`, `500` safe fallback without stack traces)
- **Memory & Context Ranking**:
  - `GLOBAL`, `PROJECT`, and `SESSION` memory scopes
  - Deterministic ranking (`SESSION > PROJECT > GLOBAL`) with filtering of expired, superseded, inactive, and duplicate memories
- **Deployment**:
  - Production Spring profile (`application-prod.yml`) with graceful shutdown, disabled Swagger/OpenAPI by default, and environment-variable configuration (`OMNIMEMORY_DB_PATH`, `PORT`, `RATE_LIMIT_RPM`, `CONTEXT_MAX_CHARS`)
  - Multi-stage Java 25 `Dockerfile` (non-root `omnimemory` user, `/data` volume)

## Verification Summary

- **Automated Tests:** `mvn clean test` / `mvn clean package` → `55` tests passing (`0` failures, `0` errors, `0` skipped)
- **Packaged JAR (`prod` profile):** Live verification of health, disabled Swagger/OpenAPI (`404`), `401` auth rejection, 3-scope memory lifecycle, `SESSION > PROJECT > GLOBAL` context ranking, update/delete, cross-user isolation, and persistence across server restart on an isolated SQLite database.

## Known Limitations

- **Live GUI Clients Not Verified:** Claude Desktop and Cursor were not installed in the release build environment; GUI smoke tests remain pending manual verification using [docs/integrations/CLAUDE.md](integrations/CLAUDE.md) and [docs/integrations/CURSOR.md](integrations/CURSOR.md).
- **Docker Build/Run Not Verified:** Docker was not installed in the release build environment; packaged JAR deployment is the verified runtime path.
- **Database Pagination:** `list_memories` currently slices results in memory after loading matching active records for the user (safe `long` offset arithmetic prevents overflow); `Pageable` DB-level pagination is recommended for high-volume multi-thousand-memory users.
- **In-Memory Rate Limiter:** `RateLimitFilter` buckets are local to a single JVM instance (expected for the single-node SQLite modular monolith).
