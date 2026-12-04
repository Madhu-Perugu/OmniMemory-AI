# OmniMemory AI — MCP Server Adapter Architecture & Design

> **Status:** Architecture & Design Proposal (Pending Approval — No MCP Code Implemented Yet)  
> **Target Stack:** Java 25, Spring Boot 3.5.7, Maven, SQLite, Spring Data JPA  
> **Baseline Commit:** `3aace5a` (`main`)

---

## 1. Executive Summary

This document defines the architecture for a **Model Context Protocol (MCP) Server Adapter** inside **OmniMemory AI**. The adapter will allow MCP-compatible AI clients (such as Claude Desktop, Cursor, and coding agents) to search, save, list, update, and deactivate memories and retrieve ranked context without duplicating any domain logic.

The design keeps the existing modular monolith intact by adding a thin `com.omnimemory.mcp` adapter package that delegates directly to `MemoryService` and `ContextService`, reuses `ApiKeyAuthFilter` + `ApiKeyRepository` for user authentication and strict tenant isolation, and recommends **Streamable HTTP** as the primary transport for multi-user networked clients (with **STDIO** optional for local single-user desktop setups).

---

## 2. Existing Architecture Assessment

### Inspected Components
- **Services:**
  - `MemoryService` (`src/main/java/com/omnimemory/memory/MemoryService.java`):
    - `create(String userId, CreateMemoryRequest request)` → `MemoryResponse` (supports `GLOBAL`/`PROJECT`/`SESSION` scopes, SHA-256 `contentHash` deduplication, same-title conflict detection & versioning, `expiresAt` validation, `sourceConversationId`/`sourceMessageId` provenance)
    - `search(String userId, MemoryScope scope, String projectId, String sessionId, MemoryCategory category, String query, Boolean active)` → `List<MemoryResponse>`
    - `get(String userId, String memoryId)` → `MemoryResponse`
    - `update(String userId, String memoryId, UpdateMemoryRequest request)` → `MemoryResponse` (creates a new version when `title` or `content` changes; updates metadata in place otherwise)
    - `deactivate(String userId, String memoryId)` → `void` (soft-deletes by setting `active = false`)
  - `ContextService` (`src/main/java/com/omnimemory/memory/ContextService.java`):
    - `assembleContext(String userId, String projectId, String sessionId, String query, int memoryLimit, int messageLimit, Integer maxChars)` → `ContextResponse` (ranks active, non-expired, non-superseded memories via `KeywordSqlMemoryRetriever`, loads recent conversation messages, enforces `maxChars` budget, returns `ProjectSummary`, `sourceIds`, `scopesIncluded`, `ContextMetadata`, and `formattedContext`)
- **Authentication & Rate Limiting:**
  - `ApiKeyAuthFilter` (`src/main/java/com/omnimemory/auth/ApiKeyAuthFilter.java`): Validates `X-API-Key` or `Authorization: Bearer <key>` against `ApiKeyRepository.findActiveByKeyHash(hash)` (checking `!isExpired(now)` and `User.active`), updates `lastUsedAt`, and sets `UserPrincipal` on `HttpServletRequest`.
  - `RateLimitFilter` (`src/main/java/com/omnimemory/auth/RateLimitFilter.java`): Protects `POST /api/v1/users` and `/api/v1/auth/keys/**`.
- **Error Handling:** `GlobalExceptionHandler` maps `ResourceNotFoundException` (`404`), `BadRequestException` (`400`), `ConflictException` (`409`), and `UnauthorizedException` (`401`) to RFC 7807 `ProblemDetail`.

### Limitations Affecting MCP Integration
1. **Path Scope of `ApiKeyAuthFilter`:** `shouldNotFilter` currently skips any URI not starting with `/api/v1/`. An MCP endpoint at `/mcp` would bypass authentication unless explicitly included in `ApiKeyAuthFilter` (or mounted under `/api/v1/mcp`).
2. **Principal Propagation Beyond `@RestController`:** `CurrentUserArgumentResolver` only binds `@CurrentUser UserPrincipal` on Spring MVC controller methods. MCP tool callbacks execute inside the MCP SDK dispatch layer, so a request-scoped `McpAuthContext` (e.g., `ThreadLocal<UserPrincipal>` or Java 25 `ScopedValue`) populated by `ApiKeyAuthFilter` and cleared in a `finally` block is required.
3. **No Pagination on `MemoryService.search(...)`:** Currently returns `List<MemoryResponse>` without `limit`/`page`/`size`. The MCP adapter (or a non-breaking helper) must apply `limit`/`page`/`size` bounds.
4. **Required Fields on `CreateMemoryRequest`:** `MemoryService.create` requires non-blank `title` and non-null `category` (`PREFERENCE`, `DECISION`, `FACT`, `TASK`). The `save_memory` MCP tool must either accept them or provide safe defaults when omitted.

---

## 3. MCP Protocol Overview

The **Model Context Protocol (MCP)** is an open JSON-RPC 2.0 protocol standardizing how AI host applications (clients) discover and invoke external capabilities from servers:
- **Lifecycle & Capability Negotiation:** Client sends `initialize` (protocol version + client capabilities); server responds with server info and capabilities (`tools`, `resources`, `prompts`). Client sends `notifications/initialized`.
- **Tool Discovery:** Client calls `tools/list`; server returns each tool's `name`, `description`, and JSON Schema `inputSchema`.
- **Tool Invocation:** Client calls `tools/call` with `{ "name": "...", "arguments": { ... } }`; server executes the tool and returns `CallToolResult` (`content` array + `isError` boolean).
- **Transports:** Official spec defines **STDIO** (local subprocess `stdin`/`stdout`) and **Streamable HTTP** (HTTP `POST`/`GET` with optional SSE streaming, superseding legacy HTTP+SSE).
- **Security:** MCP does not prescribe application-level multi-tenant authorization; the server must authenticate the transport/connection and enforce authorization per user.

---

## 4. Official SDK & Dependency Evaluation

| Option | Compatibility with Java 25 & Spring Boot 3.5.7 | Pros | Cons |
| :--- | :--- | :--- | :--- |
| **Spring AI MCP Server Boot Starter** (`org.springframework.ai:spring-ai-starter-mcp-server-webmvc` via `spring-ai-bom:1.1.x`) | **Compatible.** Spring AI `1.1.x` aligns with Spring Boot `3.5.x` and wraps `io.modelcontextprotocol.sdk`. *(Note: Spring AI `2.0.x` targets Spring Boot 4.x.)* | Auto-configures Streamable HTTP (`spring.ai.mcp.server.protocol=STREAMABLE`) on Tomcat, supports `STDIO` toggle, `@Tool` / `ToolCallbackProvider` registration, and Jackson 2.x. | Adds Spring AI BOM & starter transitive dependencies. |
| **Standalone Official MCP Java SDK** (`io.modelcontextprotocol.sdk:mcp-core` + `mcp-json-jackson2`) | **Compatible.** Official `modelcontextprotocol/java-sdk` supports Jackson 2.x (`mcp-json-jackson2`) and Servlet transport. | Minimal dependency footprint; no Spring AI BOM needed. | Requires manual Servlet/bean wiring for `McpSyncServer`, Streamable HTTP transport, and JSON Schema generation. |

**Recommendation:** Use **`spring-ai-starter-mcp-server-webmvc` (Spring AI `1.1.x` BOM)** for clean Spring Boot `3.5.7` integration, native `STREAMABLE` HTTP support on the existing WebMVC Tomcat server, and optional `STDIO` support without reimplementing JSON-RPC transport plumbing.

---

## 5. Recommended Architecture

Keep OmniMemory AI as a **single modular monolith** (`com.omnimemory.mcp` package inside the existing Spring Boot application). Do **not** split into a separate Maven module or microservice.

```mermaid
flowchart LR
    Clients["External MCP Clients (Claude Desktop / Cursor / Coding Agents)"]
    Auth["ApiKeyAuthFilter + RateLimitFilter (X-API-Key / Bearer -> UserPrincipal)"]
    McpEndpoint["Streamable HTTP Endpoint (/api/v1/mcp)"]
    McpTools["OmniMemoryMcpTools (com.omnimemory.mcp)"]
    Services["MemoryService & ContextService (Existing Business Logic & Isolation)"]
    Repos["Spring Data JPA Repositories"]
    DB[("SQLite (WAL + FK)")]

    Clients -->|"JSON-RPC 2.0 over HTTPS + X-API-Key"| Auth
    Auth -->|"Sets McpAuthContext (UserPrincipal)"| McpEndpoint
    McpEndpoint --> McpTools
    McpTools -->|"Reads userId from McpAuthContext"| Services
    Services --> Repos
    Repos --> DB
```

---

## 6. Transport Decision

| Criterion | Streamable HTTP | STDIO |
| :--- | :--- | :--- |
| **Connection Model** | HTTP `POST`/`GET` (+ optional SSE) to running server. | Client spawns `java -jar` subprocess; communicates over `stdin`/`stdout`. |
| **Multi-User & Auth** | Native per-request `X-API-Key` / `Authorization: Bearer` headers. | Single-user local process; must read `OMNIMEMORY_API_KEY` from env var at startup. |
| **SQLite Concurrency** | Single server JVM owns HikariPool + WAL connection. | Spawning multiple desktop clients creates multiple JVMs writing to the same SQLite file (higher `SQLITE_BUSY` risk). |
| **Deployment** | Works both locally (`localhost:8080`) and remotely behind HTTPS. | Local machine only. |

**Decision:** Implement **Streamable HTTP first** (mounted at `/api/v1/mcp` so it inherits `ApiKeyAuthFilter` and rate-limiting protection). Add **STDIO** in a later phase as a local-only profile (`--spring.profiles.active=mcp-stdio` with `spring.main.web-application-type=none` and `OMNIMEMORY_API_KEY`) for clients that do not yet support remote Streamable HTTP with custom headers.

---

## 7. Authentication & Security Design

1. **Reuse Existing API Keys:** Every Streamable HTTP request to `/api/v1/mcp` must pass `X-API-Key` or `Authorization: Bearer <key>`, validated by `ApiKeyAuthFilter` against `ApiKeyRepository` (checking `!revoked`, `!isExpired`, `User.active`, and updating `lastUsedAt`).
2. **No `userId` in Tool Inputs:** None of the MCP tools accept a `userId` parameter. `OmniMemoryMcpTools` resolves `userId` exclusively from `McpAuthContext.requireUserId()` (populated by `ApiKeyAuthFilter` from the authenticated `UserPrincipal` and cleared in `finally`).
3. **Key Rotation & Revocation:** Because authentication happens per HTTP request on Streamable HTTP, revoking or rotating an API key via `/api/v1/auth/keys` takes effect immediately on the next MCP tool call.
4. **Rate Limiting:** Extend `RateLimitFilter` to optionally guard `/api/v1/mcp` with a configurable tool-call rate limit.
5. **Secret Hygiene:** Never log raw API keys or `McpAuthContext` credentials; STDIO mode (when added) must read `OMNIMEMORY_API_KEY` from environment variables, never command-line arguments.

---

## 8. Tool Definitions & Schemas

*(All tools require an authenticated `UserPrincipal`; unauthorized requests fail at `ApiKeyAuthFilter` with HTTP `401`.)*

### Tool 1: `search_memories`
- **Description:** Search active, non-expired memories for the authenticated user across allowed scopes.
- **Input Schema:**
  ```json
  {
    "type": "object",
    "properties": {
      "query": { "type": "string", "description": "Keyword filter across title, content, and tags" },
      "scope": { "type": "string", "enum": ["GLOBAL", "PROJECT", "SESSION"] },
      "projectId": { "type": "string" },
      "sessionId": { "type": "string" },
      "category": { "type": "string", "enum": ["PREFERENCE", "DECISION", "FACT", "TASK"] },
      "limit": { "type": "integer", "minimum": 1, "maximum": 100, "default": 20 }
    }
  }
  ```
- **Output:** `{ "memories": [MemoryResponse...], "totalReturned": int }`.
- **Validation & Errors:** Rejects `limit < 1` or invalid enum values (`400` / MCP tool error).

### Tool 2: `save_memory`
- **Description:** Save a reusable memory with deduplication, conflict detection, and optional expiration.
- **Input Schema:**
  ```json
  {
    "type": "object",
    "required": ["content", "scope"],
    "properties": {
      "title": { "type": "string", "maxLength": 200, "description": "Short summary title; derived from content if omitted" },
      "content": { "type": "string", "minLength": 1 },
      "scope": { "type": "string", "enum": ["GLOBAL", "PROJECT", "SESSION"] },
      "category": { "type": "string", "enum": ["PREFERENCE", "DECISION", "FACT", "TASK"], "default": "FACT" },
      "projectId": { "type": "string" },
      "sessionId": { "type": "string" },
      "importance": { "type": "integer", "minimum": 1, "maximum": 5, "default": 3 },
      "confidence": { "type": "number", "minimum": 0.0, "maximum": 1.0, "default": 1.0 },
      "tags": { "type": "string", "maxLength": 500 },
      "expiresAt": { "type": "string", "format": "date-time" },
      "sourceConversationId": { "type": "string" },
      "sourceMessageId": { "type": "string" }
    }
  }
  ```
- **Output:** `MemoryResponse` (includes `deduplicated`, `conflictDetected`, `previousVersionId`).
- **Validation & Errors:** Enforces `PROJECT` requires `projectId`, `SESSION` requires `sessionId`, `GLOBAL` forbids both, `expiresAt` in future (`BadRequestException`), and ownership of referenced IDs (`ResourceNotFoundException`).

### Tool 3: `get_context`
- **Description:** Retrieve ranked memories (`SESSION` > `PROJECT` > `GLOBAL`), recent conversation messages, and formatted context within a character budget.
- **Input Schema:**
  ```json
  {
    "type": "object",
    "properties": {
      "query": { "type": "string" },
      "projectId": { "type": "string" },
      "sessionId": { "type": "string" },
      "memoryLimit": { "type": "integer", "minimum": 1, "maximum": 100, "default": 20 },
      "messageLimit": { "type": "integer", "minimum": 0, "maximum": 100, "default": 10 },
      "maxChars": { "type": "integer", "minimum": 200, "maximum": 100000, "default": 8000 }
    }
  }
  ```
- **Output:** `ContextResponse` (`project`, `memories`, `recentMessages`, `sourceIds`, `scopesIncluded`, `metadata`, `formattedContext`).
- **Validation & Errors:** Verifies `projectId` and `sessionId` ownership (`ResourceNotFoundException`) and consistency (`BadRequestException`).

### Tool 4: `list_memories`
- **Description:** List memories for the authenticated user with optional scope/project/session filters and pagination.
- **Input Schema:**
  ```json
  {
    "type": "object",
    "properties": {
      "scope": { "type": "string", "enum": ["GLOBAL", "PROJECT", "SESSION"] },
      "projectId": { "type": "string" },
      "sessionId": { "type": "string" },
      "active": { "type": "boolean", "default": true },
      "page": { "type": "integer", "minimum": 0, "default": 0 },
      "size": { "type": "integer", "minimum": 1, "maximum": 100, "default": 20 }
    }
  }
  ```
- **Output:** `{ "memories": [MemoryResponse...], "page": int, "size": int, "total": int }`.

### Tool 5: `update_memory`
- **Description:** Update an existing user-owned memory (creates a new version when `title` or `content` changes).
- **Input Schema:**
  ```json
  {
    "type": "object",
    "required": ["memoryId"],
    "properties": {
      "memoryId": { "type": "string" },
      "title": { "type": "string", "maxLength": 200 },
      "content": { "type": "string" },
      "category": { "type": "string", "enum": ["PREFERENCE", "DECISION", "FACT", "TASK"] },
      "tags": { "type": "string", "maxLength": 500 },
      "importance": { "type": "integer", "minimum": 1, "maximum": 5 },
      "confidence": { "type": "number", "minimum": 0.0, "maximum": 1.0 },
      "expiresAt": { "type": "string", "format": "date-time" },
      "active": { "type": "boolean" }
    }
  }
  ```
- **Output:** Updated `MemoryResponse`.
- **Validation & Errors:** Ownership verified via `findOwnedMemory` (`404` if missing/other user).

### Tool 6: `delete_memory`
- **Description:** Safely soft-deactivate an existing user-owned memory (`active = false`, preserving audit history).
- **Input Schema:**
  ```json
  {
    "type": "object",
    "required": ["memoryId"],
    "properties": {
      "memoryId": { "type": "string" }
    }
  }
  ```
- **Output:** `{ "memoryId": "...", "deactivated": true }`.
- **Authorization:** Ownership verified via `MemoryService.deactivate(userId, memoryId)`.

---

## 9. Existing Service-to-Tool Mapping

| MCP Tool | Existing Service Method Called |
| :--- | :--- |
| `search_memories` | `MemoryService.search(userId, scope, projectId, sessionId, category, query, true)` *(sliced to `limit` in adapter)* |
| `save_memory` | `MemoryService.create(userId, CreateMemoryRequest)` |
| `get_context` | `ContextService.assembleContext(userId, projectId, sessionId, query, memoryLimit, messageLimit, maxChars)` |
| `list_memories` | `MemoryService.search(userId, scope, projectId, sessionId, null, null, active)` *(paginated by `page`, `size` in adapter)* |
| `update_memory` | `MemoryService.update(userId, memoryId, UpdateMemoryRequest)` |
| `delete_memory` | `MemoryService.deactivate(userId, memoryId)` |

---

## 10. Proposed Package Structure

```text
src/main/java/com/omnimemory/mcp/
├── McpAuthContext.java         (ThreadLocal/ScopedValue holder for authenticated UserPrincipal)
├── McpServerConfig.java        (Spring AI MCP server configuration / ToolCallbackProvider)
├── McpExceptionMapper.java     (Translates domain exceptions into clean MCP tool error responses)
└── OmniMemoryMcpTools.java     (@Tool methods delegating to MemoryService & ContextService)
```

---

## 11. External Client Integration Examples

*(Use placeholders for secrets; these configurations are examples for after implementation and have not been tested against live clients yet.)*

### Streamable HTTP Client (e.g., Cursor / HTTP MCP Client)
```json
{
  "mcpServers": {
    "omnimemory-ai": {
      "url": "http://localhost:8080/api/v1/mcp",
      "headers": {
        "X-API-Key": "<YOUR_OMNIMEMORY_API_KEY>"
      }
    }
  }
}
```

### Claude Desktop (Future Phase 2 STDIO Profile)
```json
{
  "mcpServers": {
    "omnimemory-ai": {
      "command": "java",
      "args": [
        "-jar",
        "/path/to/omnimemory-ai-0.1.0-SNAPSHOT.jar",
        "--spring.profiles.active=mcp-stdio"
      ],
      "env": {
        "OMNIMEMORY_API_KEY": "<YOUR_OMNIMEMORY_API_KEY>"
      }
    }
  }
}
```

---

## 12. Testing Strategy

- **Unit Tests (`OmniMemoryMcpToolsTest`):** JUnit 5 + Mockito mocking `MemoryService`, `ContextService`, and `McpAuthContext` to verify schema mapping, `save_memory` defaults (`title`/`category`), pagination slicing, and error mapping.
- **Integration Tests (`McpServerIntegrationTest`):** `@SpringBootTest` + `MockMvc` against `application-test.yml` verifying:
  - `initialize` & `tools/list` discovery.
  - `tools/call` for all 6 tools (`save_memory`, `search_memories`, `list_memories`, `get_context`, `update_memory`, `delete_memory`).
  - `401` for missing/invalid/revoked API keys on `/api/v1/mcp`.
  - Cross-user isolation (User B calling `update_memory`/`delete_memory`/`get_context` on User A's IDs fails safely).
  - Rate limiting (`429`) when enabled.

---

## 13. Security Risks & Mitigations

| Risk | Mitigation |
| :--- | :--- |
| Cross-user data access via tool arguments | Never accept `userId` in tool schemas; bind `userId` solely from `ApiKeyAuthFilter` → `McpAuthContext`. |
| `ThreadLocal` principal leakage across pooled Tomcat threads | Clear `McpAuthContext` in a `try { ... } finally { McpAuthContext.clear(); }` block in `ApiKeyAuthFilter`. |
| Unauthenticated `/mcp` endpoint | Mount MCP Streamable HTTP at `/api/v1/mcp` so `ApiKeyAuthFilter` enforces authentication automatically. |
| Large payload / prompt-injection flooding | Enforce `@Size`/`@Max` bounds on tool inputs and `maxChars` budget on `ContextService`. |

---

## 14. Implementation Phases

1. **Phase 1 — Dependencies & Auth Bridge:** Add `spring-ai-bom` (`1.1.x`) + `spring-ai-starter-mcp-server-webmvc`, mount at `/api/v1/mcp` (`STREAMABLE`), and add `McpAuthContext` in `ApiKeyAuthFilter`.
2. **Phase 2 — MCP Tools & Error Mapping:** Implement `OmniMemoryMcpTools` + `McpExceptionMapper` delegating to `MemoryService` and `ContextService`.
3. **Phase 3 — Automated & Live Verification:** Add `OmniMemoryMcpToolsTest` and `McpServerIntegrationTest`, run `mvn clean test`, and verify live `initialize` + `tools/list` + `tools/call` over HTTP.
4. **Phase 4 (Optional) — STDIO Profile:** Add `mcp-stdio` profile with `OMNIMEMORY_API_KEY` env-var auth for local-only desktop clients.

---

## 15. Open Questions & Trade-Offs

1. **Spring AI Starter vs. Raw `mcp-core` SDK:** `spring-ai-starter-mcp-server-webmvc` (`1.1.x`) reduces boilerplate significantly at the cost of adding Spring AI's BOM; if minimal JAR size is preferred, `io.modelcontextprotocol.sdk:mcp-core` + `mcp-json-jackson2` can be used instead.
2. **STDIO Timing:** Deferring STDIO to Phase 4 avoids SQLite multi-JVM write contention during initial rollout.
3. **`save_memory` Title Defaulting:** Deriving `title` from the first ~60 characters of `content` when omitted makes `save_memory` ergonomic for LLMs while preserving `MemoryService` validation.
