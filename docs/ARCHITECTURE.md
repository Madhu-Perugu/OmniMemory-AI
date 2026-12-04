# OmniMemory AI — System Architecture (`v1.0.0`)

> **Status:** Implemented & Verified (`v1.0.0`)
>
> **Architecture Style:** Modular Monolith
>
> **Interfaces:** Versioned REST API (`/api/v1/**`) & MCP Streamable HTTP Server (`/api/v1/mcp`)

---

## 1. Project Overview

**OmniMemory AI** ("One memory. Every AI. Zero repeated explanations.") is a centralized, persistent, user-owned memory and conversation backend built with **Java 25**, **Spring Boot 3.5.7**, **Spring AI 1.1.8**, **Spring Data JPA / Hibernate**, and **SQLite**.

It allows AI platforms and coding agents (Claude Desktop, Cursor, custom agents, REST clients) to store, search, update, and retrieve user-isolated context across projects and sessions without repeating background, preferences, or architectural decisions.

---

## 2. Implemented Capabilities

1. **User Management & Multi-Key Authentication (`auth`, `user`)**
   - User registration (`POST /api/v1/users`) and profile lookup (`GET /api/v1/users/me`).
   - Multi-key lifecycle (`POST/GET/DELETE /api/v1/auth/keys`, `POST /api/v1/auth/keys/{keyId}/rotate`) with SHA-256 hashing (`ApiKeyHasher`), expiration, revocation, and `lastUsedAt` tracking.
   - Sliding-window per-user rate limiting (`RateLimitFilter` with `MAX_TRACKED_BUCKETS = 10_000` stale-bucket eviction).
2. **Project & Session Management (`project`, `session`)**
   - User-owned projects (`Project`) and working sessions (`Session`) with `clientPlatform` tracking and active/closed lifecycle.
3. **Conversation & Message Logging (`conversation`)**
   - Ordered conversations (`Conversation`) and messages (`Message`) with role (`USER`, `ASSISTANT`, `SYSTEM`, `TOOL`) and sequence numbers.
4. **Memory Lifecycle & Scopes (`memory`)**
   - `GLOBAL`, `PROJECT`, and `SESSION` scopes.
   - SHA-256 `contentHash` deduplication, same-title conflict detection and superseding (`previousVersionId` / `supersededById`), `expiresAt` expiration, message provenance, and soft deactivation (`active = false`).
5. **Ranked Context Assembly (`memory`)**
   - `KeywordSqlMemoryRetriever` & `ContextService` rank active memories (`SESSION > PROJECT > GLOBAL`, importance, confidence, recency, keyword match) within a configurable `maxChars` budget (default `8000`).
6. **MCP Streamable HTTP Server (`mcp`)**
   - Spring AI MCP Server (`STREAMABLE` / `SYNC`) mounted at `/api/v1/mcp`.
   - Exposes six user-isolated tools via `OmniMemoryMcpTools`: `search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, and `delete_memory`.
   - Propagates the authenticated `UserPrincipal` safely through `McpTransportContext` (no `userId` tool parameter exposed to callers).

---

## 3. High-Level Architecture

```mermaid
flowchart TD
    RESTClients["REST Clients / OpenAPI Consumers"]
    MCPClients["MCP Clients (Cursor / Claude Desktop via mcp-remote / HTTP)"]

    AuthFilter["ApiKeyAuthFilter (X-API-Key / Bearer -> UserPrincipal)"]
    RateFilter["RateLimitFilter (Per-User RPM + Bucket Eviction)"]

    REST["REST Controllers (/api/v1/**)"]
    MCP["Spring AI MCP Streamable HTTP (/api/v1/mcp + McpTransportContext)"]
    MCPTools["OmniMemoryMcpTools (6 @Tool methods)"]

    subgraph Core["OmniMemory AI Modular Monolith"]
        direction TB
        UserMod["User & Auth Services (UserService, ApiKeyService)"]
        ProjMod["Project & Session Services"]
        ConvMod["Conversation Service"]
        MemMod["MemoryService, ContextService, KeywordSqlMemoryRetriever"]
        ErrMod["GlobalExceptionHandler (RFC 9457 ProblemDetail)"]
    end

    JPA["Spring Data JPA / Hibernate 6.6"]
    DB[("SQLite (WAL Mode, Hikari Pool Size 1)")]

    RESTClients -->|"HTTP/JSON + API Key"| AuthFilter
    MCPClients -->|"Streamable HTTP + API Key"| AuthFilter
    AuthFilter --> RateFilter
    RateFilter --> REST
    RateFilter --> MCP
    MCP --> MCPTools
    REST --> UserMod
    REST --> ProjMod
    REST --> ConvMod
    REST --> MemMod
    MCPTools --> MemMod
    Core --> JPA --> DB
```

---

## 4. Technology Stack

| Component | Technology & Version |
| :--- | :--- |
| **Runtime** | Java `25` (Temurin `25.0.4.1`) |
| **Framework** | Spring Boot `3.5.7` |
| **MCP Integration** | Spring AI `1.1.8` (`spring-ai-starter-mcp-server-webmvc`), MCP SDK `0.18.3` |
| **Persistence** | Spring Data JPA, Hibernate `6.6.33.Final`, SQLite JDBC `3.49.1.0` |
| **API Docs** | `springdoc-openapi-starter-webmvc-ui` (enabled in dev, disabled by default in `prod`) |
| **Build & Test** | Apache Maven `3.9.9`, JUnit 5, Mockito, `MockMvc` |

---

## 5. Authentication & User Isolation Flow

1. `ApiKeyAuthFilter` intercepts `/api/v1/**` (exempting only `GET /api/v1/health` and `POST /api/v1/users`).
2. Extracts the key from `X-API-Key` or `Authorization: Bearer <key>`, hashes it with SHA-256 (`ApiKeyHasher`), and validates active status and `expiresAt`.
3. Attaches `UserPrincipal` to the servlet request attribute (`omnimemory.authenticatedUser`).
4. `RateLimitFilter` enforces per-user sliding-window limits (`omnimemory.rate-limit.requests-per-minute`, default `60`).
5. **REST controllers** inject `UserPrincipal` via `@CurrentUser` (`CurrentUserArgumentResolver`).
6. **MCP requests** copy `UserPrincipal` into `McpTransportContext` (`McpContextConfig`), and `OmniMemoryMcpTools` resolves `userId` exclusively from `McpTransportContext`—never from tool arguments.

---

## 6. Database & Production Configuration

- **SQLite Configuration (`application.yml`):** WAL journal mode, `busy_timeout=5000`, `foreign_keys=ON`, Hikari `maximum-pool-size: 1` to serialize writes cleanly.
- **Production Profile (`application-prod.yml`):**
  - Environment variables: `OMNIMEMORY_DB_PATH`, `PORT`, `RATE_LIMIT_RPM`, `CONTEXT_MAX_CHARS`, `SWAGGER_ENABLED` (`false`), `OPENAPI_ENABLED` (`false`).
  - Graceful shutdown (`server.shutdown: graceful`) and suppressed error stack traces/messages (`server.error.include-stacktrace: never`, `include-message: never`).
- **Deployment:** Executable fat JAR (`target/omnimemory-ai-0.1.0-SNAPSHOT.jar`), multi-stage `Dockerfile` (non-root `omnimemory` user, `/data` volume), and `docker-compose.yml`.

---

## 7. Implementation Status Boundaries

### Implemented (`v1.0.0`)
- REST API (`/api/v1/**`) for users, API keys, projects, sessions, conversations, messages, memories, and context assembly.
- MCP Streamable HTTP server (`/api/v1/mcp`) with six tools (`save_memory`, `search_memories`, `get_context`, `list_memories`, `update_memory`, `delete_memory`).
- SHA-256 API-key authentication, key rotation/revocation/expiration, sliding-window rate limiting, and `McpTransportContext` user isolation.
- SQLite persistence (WAL mode, single-writer Hikari pool) and `prod` profile configuration (`application-prod.yml`, `Dockerfile`, `docker-compose.yml`).

### Deferred
- **Direct STDIO MCP Transport (`mcp-stdio`):** Deferred; STDIO-only clients such as Claude Desktop currently connect via `npx mcp-remote`.
- **Database-Level Pagination (`Pageable`):** `list_memories` currently slices active user memories in memory using overflow-safe `long` offset arithmetic.

### Future Possibilities
- Semantic/vector retrieval behind the `MemoryRetriever` interface.
- Multi-node database and distributed rate-limiting backend beyond single-node SQLite.

---

## 8. Related Documentation

- [MCP Server Architecture](MCP_SERVER_ARCHITECTURE.md)
- [API Reference](API_REFERENCE.md)
- [Security](SECURITY.md) & [Database](DATABASE.md)
- [Deployment](DEPLOYMENT.md) & [Operations](OPERATIONS.md)
- [Client Integration Guides](integrations/MCP_CLIENT_COMPATIBILITY.md)
