# OmniMemory AI — MCP Server Adapter Architecture & Design

> **Status:** Phases 1–3 Implemented & Verified (Streamable HTTP at `/api/v1/mcp`; Phase 4 STDIO Deferred)  
> **Target Stack:** Java 25, Spring Boot 3.5.7, Maven, SQLite, Spring Data JPA  
> **Baseline Commit:** `b165996` (`main`)

---

## 1. Executive Summary

This document defines the architecture for a **Model Context Protocol (MCP) Server Adapter** inside **OmniMemory AI**. The adapter exposes OmniMemory's existing memory lifecycle and ranked context assembly capabilities to external MCP-compatible AI clients (Claude Desktop, Cursor, coding agents) without duplicating domain logic.

The design adds a thin `com.omnimemory.mcp` package inside the existing Spring Boot modular monolith, delegates directly to `MemoryService` and `ContextService`, reuses `ApiKeyAuthFilter` + `ApiKeyRepository` for authentication and strict tenant isolation, propagates the authenticated `UserPrincipal` via Spring AI's **`McpTransportContext`** (rather than a raw `ThreadLocal`), and recommends **Streamable HTTP** at `/api/v1/mcp` as the initial transport.

---

## 2. Existing Architecture Assessment

### Inspected Components
- **`MemoryService`** (`src/main/java/com/omnimemory/memory/MemoryService.java`):
  - `create(String userId, CreateMemoryRequest request)` → `MemoryResponse` (enforces `GLOBAL`/`PROJECT`/`SESSION` rules, SHA-256 `contentHash` deduplication, same-title conflict detection & versioning, `expiresAt` future validation, `sourceConversationId`/`sourceMessageId`/`supersedesMemoryId` ownership checks)
  - `search(String userId, MemoryScope scope, String projectId, String sessionId, MemoryCategory category, String query, Boolean active)` → `List<MemoryResponse>` (filters active & non-expired memories, ordered by `importance DESC, updatedAt DESC`)
  - `get(String userId, String memoryId)` → `MemoryResponse`
  - `update(String userId, String memoryId, UpdateMemoryRequest request)` → `MemoryResponse` (creates a new version when `title` or `content` changes; updates metadata in place otherwise)
  - `deactivate(String userId, String memoryId)` → `void` (soft-deactivates by setting `active = false`)
- **`ContextService`** (`src/main/java/com/omnimemory/memory/ContextService.java`):
  - `assembleContext(String userId, String projectId, String sessionId, String query, int memoryLimit, int messageLimit, Integer maxChars)` → `ContextResponse` (ranks active, non-expired, non-superseded memories via `KeywordSqlMemoryRetriever`, loads recent conversation messages, enforces `maxChars` budget, returns `ProjectSummary`, `sourceIds`, `scopesIncluded`, `ContextMetadata`, and `formattedContext`)
- **Authentication & Rate Limiting:**
  - `ApiKeyAuthFilter` (`src/main/java/com/omnimemory/auth/ApiKeyAuthFilter.java`): Validates `X-API-Key` or `Authorization: Bearer <key>` against `ApiKeyRepository.findActiveByKeyHash(hash)` (checking `!isExpired(now)` and `User.active`), updates `lastUsedAt`, and sets `UserPrincipal` on `HttpServletRequest` (`AUTHENTICATED_USER_ATTR`). Protects all `/api/v1/**` paths except `GET /api/v1/health` and `POST /api/v1/users`.
  - `RateLimitFilter` (`src/main/java/com/omnimemory/auth/RateLimitFilter.java`): Sliding-window rate limiter protecting `POST /api/v1/users`, `/api/v1/auth/keys/**`, and `/api/v1/mcp`.

### Limitations Affecting MCP Integration
1. **Endpoint Coverage:** `ApiKeyAuthFilter.shouldNotFilter` skips any URI not starting with `/api/v1/`. Mounting MCP at `/api/v1/mcp` ensures it is automatically protected by `ApiKeyAuthFilter` without weakening or bypassing filter rules.
2. **Principal Propagation Beyond `@RestController`:** `CurrentUserArgumentResolver` only binds `@CurrentUser UserPrincipal` on Spring MVC `@RestController` methods. MCP tool callbacks are dispatched by the MCP SDK, so a framework-supported context carrier (`McpTransportContext`) is required.
3. **In-Memory Search Filtering:** `MemoryService.search(...)` returns `List<MemoryResponse>` without repository-level `Pageable` (see Section 9 for pagination evaluation).
4. **Schema Alignment:** `CreateMemoryRequest` requires `title` (`@NotBlank`) and `category` (`@NotNull`), and `Memory` has no generic `metadata` map column—it uses explicit fields (`tags`, `importance`, `confidence`, `expiresAt`, `sourceConversationId`, `sourceMessageId`).

---

## 3. MCP Protocol Overview

The **Model Context Protocol (MCP)** is a JSON-RPC 2.0 protocol for AI hosts/clients to discover and invoke server capabilities:
- **Initialization:** Client sends `initialize` (protocol version + capabilities); server returns `serverInfo` and capabilities (`tools`, etc.). Client sends `notifications/initialized`.
- **Tool Discovery:** `tools/list` returns each tool's `name`, `description`, and JSON Schema `inputSchema`.
- **Tool Invocation:** `tools/call` invokes a named tool with `arguments` and returns `CallToolResult` (`content` + `isError`).
- **Transports:** **Streamable HTTP** (HTTP `POST`/`GET` with optional SSE, superseding legacy SSE) and **STDIO** (local `stdin`/`stdout` subprocess).

---

## 4. Official SDK & Dependency Evaluation

### Verified Compatibility Matrix
- **Selected Dependency:** `org.springframework.ai:spring-ai-bom:1.1.8` (released June 2026) + `org.springframework.ai:spring-ai-starter-mcp-server-webmvc`.
  - **Spring Boot 3.5.7 Compatibility:** Spring AI `1.1.x` is the official release train aligned with Spring Boot `3.5.x` (`1.1.8` upgraded baseline alignment to `3.5.15`, compatible with `3.5.7`). *(Spring AI `2.0.x` targets Spring Boot 4.x and is incompatible.)*
  - **Bundled MCP Java SDK:** Spring AI `1.1.8` bundles the official `io.modelcontextprotocol.sdk` **`0.18.3`**.
  - **Java 25 Compatibility:** Compatible with Java 17+ / 21+ / 25 and Jackson 2.x used by Spring Boot `3.5.7`.
- **Transitive Implications:** Adds `spring-ai-starter-mcp-server-webmvc`, `spring-ai-autoconfigure-mcp-server-webmvc`, `spring-ai-model`, and `io.modelcontextprotocol.sdk:mcp` (`0.18.3`). Does not pull WebFlux/Netty.

### Comparison: Spring AI Starter vs. Standalone MCP Java SDK (`io.modelcontextprotocol.sdk`)
| Criterion | Spring AI `1.1.8` WebMVC Starter | Standalone `mcp-core` + `mcp-json-jackson2` |
| :--- | :--- | :--- |
| **Spring Boot 3.5.7 Integration** | Native auto-configuration (`McpWebMvcServerAutoConfiguration`), `application.yml` properties, `MethodToolCallbackProvider` / `@McpTool`. | Manual Servlet/RouterFunction wiring, manual `McpSyncServer` lifecycle, manual JSON Schema generation. |
| **Context Propagation** | Built-in `McpTransportContextExtractor<ServerRequest>` + `McpTransportContext`. | Manual transport context wiring. |
| **Dependency Footprint** | Larger (includes Spring AI core/model abstractions). | Smaller (only MCP core + Jackson 2). |

**Decision:** Use **`spring-ai-starter-mcp-server-webmvc` (`1.1.8`)** because it integrates cleanly with Spring Boot `3.5.7` WebMVC, provides `McpTransportContextExtractor<ServerRequest>` out of the box, and avoids maintaining custom JSON-RPC/SSE servlet plumbing.

### Verified Streamable HTTP Configuration Properties
```yaml
spring:
  ai:
    mcp:
      server:
        name: omnimemory-ai
        version: 0.1.0
        type: SYNC
        protocol: STREAMABLE
        streamable-http:
          mcp-endpoint: /api/v1/mcp
```

---

## 5. Recommended Architecture

Keep OmniMemory AI as a **single modular monolith** with a new `com.omnimemory.mcp` adapter package.

```mermaid
flowchart LR
    Clients["External MCP Clients (Cursor / Claude / Coding Agents)"]
    Auth["ApiKeyAuthFilter + RateLimitFilter (/api/v1/mcp)"]
    Extractor["McpTransportContextExtractor<ServerRequest>"]
    McpEndpoint["Spring AI Streamable HTTP (/api/v1/mcp)"]
    McpTools["OmniMemoryMcpTools (com.omnimemory.mcp)"]
    Services["MemoryService & ContextService"]
    Repos["Spring Data JPA Repositories"]
    DB[("SQLite (WAL + FK)")]

    Clients -->|"JSON-RPC 2.0 + X-API-Key / Bearer"| Auth
    Auth -->|"Sets HttpServletRequest attribute (UserPrincipal)"| Extractor
    Extractor -->|"Binds UserPrincipal into McpTransportContext"| McpEndpoint
    McpEndpoint --> McpTools
    McpTools -->|"Reads UserPrincipal from McpTransportContext"| Services
    Services --> Repos
    Repos --> DB
```

---

## 6. Transport Decision

- **Streamable HTTP (Recommended First):** Runs inside the existing Tomcat server at `/api/v1/mcp`, supports multi-user per-request `X-API-Key` / `Authorization: Bearer` headers, keeps a single JVM owning SQLite's HikariPool + WAL connection, and works both locally and remotely over HTTPS.
- **STDIO (Deferred to Phase 4):** Single-user local subprocess (`stdin`/`stdout`). Deferred because multiple desktop clients spawning separate JVMs against the same SQLite file increases `SQLITE_BUSY` contention, and STDIO lacks per-request HTTP headers (requiring `OMNIMEMORY_API_KEY` via environment variable).

---

## 7. Authentication & Concurrency-Safe Context Propagation

### Execution Model (`SYNC` vs `ASYNC`)
- In `spring-ai-starter-mcp-server-webmvc`, `spring.ai.mcp.server.type=SYNC` (default) executes tool callbacks synchronously on the Tomcat servlet thread, whereas `type=ASYNC` dispatches callbacks across reactive/async worker threads.
- **Why a raw `ThreadLocal` is unsafe:** If `type=ASYNC` is ever enabled or an async executor/virtual thread handoff occurs, a raw `ThreadLocal` either fails to propagate (`NullPointerException` / `UnauthorizedException`) or—if not cleared on every exit path—leaks a previous user's `UserPrincipal` to another user's request on a pooled thread.

### Recommended Concurrency-Safe Design: `McpTransportContext`
1. **Filter Authentication (`/api/v1/mcp`):** `ApiKeyAuthFilter` already filters all `/api/v1/**` paths. It validates `X-API-Key` / `Bearer <key>` against `ApiKeyRepository.findActiveByKeyHash(hash)` (rejecting missing, invalid, expired, and revoked keys with `401 Unauthorized` before the MCP endpoint is reached), updates `lastUsedAt`, and sets `UserPrincipal` on `HttpServletRequest.setAttribute(AUTHENTICATED_USER_ATTR, principal)`.
2. **Framework Transport Context Extraction:** Register a `McpTransportContextExtractor<ServerRequest>` bean that reads `request.attribute(ApiKeyAuthFilter.AUTHENTICATED_USER_ATTR)` directly from the immutable `ServerRequest` and stores `UserPrincipal` in `McpTransportContext` (keyed by `"userPrincipal"`).
3. **Per-Invocation Consumption:** Tool methods receive `McpTransportContext` directly (injected by Spring AI and excluded from the client-visible JSON Schema) and extract `UserPrincipal` per invocation—**no custom `ThreadLocal` is needed**, and context cannot leak across pooled threads or concurrent requests even in `ASYNC` mode.
4. **No `userId` in Tool Arguments:** No tool schema accepts `userId`. User identity comes exclusively from the authenticated API key.
5. **Rate Limiting:** Extend `RateLimitFilter` to guard `/api/v1/mcp` alongside `POST /api/v1/users` and `/api/v1/auth/keys/**`.

---

## 8. Tool Definitions, Validation & Schema Audit

*(All tools require authentication via `ApiKeyAuthFilter`. Every referenced ID—`projectId`, `sessionId`, `memoryId`, `sourceConversationId`, `sourceMessageId`—is ownership-checked by `MemoryService` / `ContextService`, throwing `ResourceNotFoundException` if missing or owned by another user.)*

### Tool 1: `search_memories`
- **Service Mapping:** `MemoryService.search(userId, scope, projectId, sessionId, category, query, true)` (sliced to `limit` in adapter).
- **Schema Audit Note:** `MemoryService.search` returns `MemoryResponse` ordered by `importance DESC, updatedAt DESC` (no numeric relevance score field exists on `MemoryResponse`).
- **Input Schema:**
  ```json
  {
    "type": "object",
    "properties": {
      "query": { "type": "string" },
      "scope": { "type": "string", "enum": ["GLOBAL", "PROJECT", "SESSION"] },
      "projectId": { "type": "string" },
      "sessionId": { "type": "string" },
      "category": { "type": "string", "enum": ["PREFERENCE", "DECISION", "FACT", "TASK"] },
      "limit": { "type": "integer", "minimum": 1, "maximum": 100, "default": 20 }
    }
  }
  ```
- **Output:** `{ "memories": [MemoryResponse...], "totalReturned": int }`.

### Tool 2: `save_memory`
- **Service Mapping:** `MemoryService.create(userId, CreateMemoryRequest)`.
- **Schema Audit Note:** `CreateMemoryRequest` requires `@NotBlank title` (max 200) and `@NotNull category`, and does **not** have a generic `metadata` map. Instead, it supports `tags` (max 500), `importance` (1–5), `confidence` (0.0–1.0), `expiresAt` (future ISO-8601), `sourceConversationId`, and `sourceMessageId`. If `title` is omitted by an LLM client, the adapter derives it from the first 60 chars of `content`; `category` defaults to `FACT`.
- **Input Schema:**
  ```json
  {
    "type": "object",
    "required": ["content", "scope"],
    "properties": {
      "title": { "type": "string", "maxLength": 200 },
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
- **Output:** `MemoryResponse` (`deduplicated`, `conflictDetected`, `previousVersionId`).

### Tool 3: `get_context`
- **Service Mapping:** `ContextService.assembleContext(userId, projectId, sessionId, query, memoryLimit, messageLimit, maxChars)`.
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

### Tool 4: `list_memories`
- **Service Mapping:** `MemoryService.search(userId, scope, projectId, sessionId, null, null, active)` (paginated in adapter by `page`, `size`).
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
- **Service Mapping:** `MemoryService.update(userId, memoryId, UpdateMemoryRequest)`.
- **Validation:** Changing `title` or `content` creates a new version and supersedes the prior record; `expiresAt` must be in the future; `importance` 1–5; `confidence` 0.0–1.0.
- **Input Schema:** Same fields as `UpdateMemoryRequest` + required `memoryId`.
- **Output:** Updated `MemoryResponse`.

### Tool 6: `delete_memory`
- **Service Mapping:** `MemoryService.deactivate(userId, memoryId)`.
- **Behavior:** **Soft deactivation (`active = false`)**, never permanent row deletion, preserving version and audit history.
- **Input Schema:** `{ "type": "object", "required": ["memoryId"], "properties": { "memoryId": { "type": "string" } } }`.
- **Output:** `{ "memoryId": "...", "deactivated": true }`.

---

## 9. Memory Pagination Evaluation

- **Adapter-Level Slicing (Safe Initial Implementation):** `MemoryService.search(...)` currently fetches a user's active memories and filters in memory. For typical MVP workloads (tens to hundreds of memories per user), slicing `[page * size, (page + 1) * size)` in `OmniMemoryMcpTools` is fast (`<5ms`), requires zero changes to `MemoryService` or `MemoryRepository`, and preserves existing REST contracts.
- **When Repository-Level Pagination Becomes Necessary:** Once a user/project accumulates **~1,000+ active memories** or experiences high-frequency `list_memories` polling, loading all rows into JVM heap increases memory and GC overhead. At that point, add a `Page<Memory> findBy...(..., Pageable pageable)` method (or JPA `Specification`) in `MemoryRepository` without altering the existing `List<MemoryResponse>` REST behavior.

---

## 10. Proposed Package Structure

```text
src/main/java/com/omnimemory/mcp/
├── McpServerConfig.java        (McpTransportContextExtractor<ServerRequest> + ToolCallbackProvider)
└── OmniMemoryMcpTools.java     (@McpTool methods reading UserPrincipal from McpTransportContext)
```

---

## 11. External Client Integration Examples

*(Not yet verified against live external Claude Desktop or Cursor clients; tested via `MockMvc` in `McpServerIntegrationTest` only. Secrets shown as placeholders.)*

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

---

## 12. Testing Strategy

1. **Unit Tests (`OmniMemoryMcpToolsTest`):** JUnit 5 + Mockito testing `McpTransportContext` principal extraction, missing principal rejection, `save_memory` title/category defaults, `list_memories` pagination, `delete_memory` soft deactivation, and validation errors.
2. **Integration Tests (`McpServerIntegrationTest`):** `@SpringBootTest` + `MockMvc` against `application-test.yml`:
   - Auth failures: `401` on missing, invalid, expired, and revoked API keys.
   - Protocol lifecycle: `initialize`, `tools/list` (all 6 tools present), `tools/call` for all 6 tools.
   - **Concurrent Multi-User Isolation Test:** `ExecutorService` running parallel `tools/call` requests for User A and User B simultaneously, asserting zero `UserPrincipal` or memory leakage between users.
   - Rate-limiting (`429`) on `/api/v1/mcp`.

---

## 13. Security Risks & Mitigations

| Risk | Mitigation |
| :--- | :--- |
| Cross-thread `ThreadLocal` principal leak | Use `McpTransportContext` + `McpTransportContextExtractor<ServerRequest>` instead of a custom `ThreadLocal`. |
| Unauthenticated MCP endpoint | Mount at `/api/v1/mcp` so `ApiKeyAuthFilter` enforces API-key auth before dispatch. |
| Cross-user ID tampering | Never accept `userId` in tool schemas; rely on `MemoryService`/`ContextService` ownership checks. |
| Secret exposure | Store only SHA-256 `keyHash`; never log `X-API-Key` / `Authorization` headers. |

---

## 14. Implementation & Verification Status

### Phase Status & Evidence

| Phase | Scope | Status | Evidence |
| :--- | :--- | :--- | :--- |
| **Phase 1** | `spring-ai-bom:1.1.8` + `spring-ai-starter-mcp-server-webmvc`, `/api/v1/mcp` (`STREAMABLE`, `SYNC`), `RateLimitFilter` coverage | **Implemented & Unit/Integration Tested** | `pom.xml`, `application.yml`, `application-test.yml`, `RateLimitFilter.java`, `RateLimitFilterTest.enforcesRateLimitOnMcpEndpoint` |
| **Phase 2** | `McpServerConfig` (`io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper`, `McpTransportContextExtractor<ServerRequest>`), `OmniMemoryMcpTools` (6 `@Tool` methods) | **Implemented & Unit/Integration Tested** | `McpServerConfig.java`, `OmniMemoryMcpTools.java`, `OmniMemoryMcpToolsTest` (6/6), `McpServerIntegrationTest` |
| **Phase 3** | Auth failures (`401`), `initialize`, `tools/list`, `tools/call`, concurrent two-user isolation, `mvn clean test` (52/52) | **Implemented & Integration Tested** | `McpServerIntegrationTest.mcpServerExecutesAllSixToolsEnforcesAuthAndIsolatesConcurrentUsers`, `mvn clean test` (52/52 passing) |
| **Phase 4** | Local `mcp-stdio` profile | **Not Implemented** | Deferred to avoid SQLite multi-JVM write contention |

### Verification Classification
- **Implemented:** Streamable HTTP at `/api/v1/mcp`, `io.modelcontextprotocol.json.jackson2.JacksonMcpJsonMapper`, `McpTransportContext` principal propagation, all 6 MCP tools (`search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, `delete_memory`), `MemoryService`/`ContextService` reuse, and `/api/v1/mcp` rate limiting.
- **Unit Tested:** `OmniMemoryMcpToolsTest` (10 tests: missing auth, `save_memory` defaults/validation, `search_memories` limit & clamping, `list_memories` pagination/empty/beyond-end/`Integer.MAX_VALUE` overflow/size clamping, `delete_memory` deactivation) and `RateLimitFilterTest` (3 tests, including `429` on `POST /api/v1/mcp`).
- **Integration Tested:** `McpServerIntegrationTest` (`401` on missing/invalid/revoked keys, `initialize`, `tools/list`, `tools/call`, cross-user `delete_memory` rejection, and 4-thread concurrent two-user isolation with `hikari.maximum-pool-size=1`).
- **Runtime Verified:**
  - REST core endpoints and SQLite persistence verified against live `mvn spring-boot:run` in `docs/RUNTIME_VERIFICATION_REPORT.md` (42/42 checks).
  - Live `mvn spring-boot:run` Streamable HTTP `/api/v1/mcp` verified (`401` on missing/invalid key, `initialize` with `Mcp-Session-Id`, `tools/list`, all 6 `tools/call` operations, and cross-user isolation).
- **Not Yet Verified:** Live end-to-end connection from external **Claude Desktop GUI** or **Cursor** applications (Claude Desktop is not installed locally).

---

## 15. Open Questions & Trade-Offs

1. **Adapter Slicing vs. `Pageable` in `MemoryService`:** Adapter slicing is sufficient for MVP; revisit `Specification` + `Pageable` if per-user memory counts exceed ~1,000.
2. **STDIO Support:** Deferred to a future `mcp-stdio` profile to avoid SQLite multi-JVM write contention.
