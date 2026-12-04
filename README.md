# OmniMemory-AI
**One memory. Every AI. Zero repeated explanations.**

OmniMemory AI is a centralized, persistent, user-owned memory and conversation backend built with **Java 25**, **Spring Boot 3.5.7**, **Spring AI 1.1.8**, **Spring Data JPA**, and **SQLite**. It exposes a user-isolated REST API (`/api/v1`) and a **Model Context Protocol (MCP)** Streamable HTTP server (`/api/v1/mcp`) so AI platforms and coding agents can store, rank, and reuse context across projects and sessions.

---

## Key Capabilities
- **Multi-Key API Authentication:** SHA-256 hashed keys (`X-API-Key` / `Bearer`), key issuance, rotation, revocation, expiration, `lastUsedAt` tracking, and per-user sliding-window rate limiting.
- **Strict User Data Isolation:** Every project, session, conversation, message, memory, and API key is scoped to the authenticated `UserPrincipal`.
- **Intelligent Memory Lifecycle:** `GLOBAL`, `PROJECT`, and `SESSION` scopes, SHA-256 `contentHash` deduplication, same-title conflict detection & versioning, `expiresAt` expiration, message-level provenance, and soft deactivation.
- **Ranked Context Assembly:** Explainable scoring (`SESSION` > `PROJECT` > `GLOBAL`, importance, confidence, recency, keyword match) within a configurable `maxChars` budget.
- **MCP Streamable HTTP Server (`/api/v1/mcp`):** Exposes `search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, and `delete_memory` with `McpTransportContext` auth propagation.

---

## Architecture Overview

```mermaid
flowchart LR
    Clients["REST & MCP Clients (Cursor / Claude Desktop via mcp-remote)"] --> Auth["ApiKeyAuthFilter + RateLimitFilter"]
    Auth --> REST["REST API (/api/v1/**)"]
    Auth --> MCP["MCP Streamable HTTP (/api/v1/mcp)"]
    MCP --> Tools["OmniMemoryMcpTools (6 Tools)"]
    REST --> Services["User, Project, Session, Conversation, Memory & Context Services"]
    Tools --> Services
    Services --> DB[("SQLite (WAL, Pool Size 1)")]
```

See [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) and [docs/MCP_SERVER_ARCHITECTURE.md](docs/MCP_SERVER_ARCHITECTURE.md) for full details.

---

## Prerequisites & Setup
- **Java 25** (JDK 25+)
- **Apache Maven 3.9+**
- Optional for production containerization: Docker & Docker Compose (`.env.example`, `Dockerfile`, `docker-compose.yml`)

## Build, Test, and Run
```bash
# Run full automated test suite (55 tests)
mvn clean test

# Build executable JAR
mvn clean package

# Run locally (SQLite stored at ./omnimemory.db)
mvn spring-boot:run

# Run packaged JAR with production profile
java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod --OMNIMEMORY_DB_PATH=./data/omnimemory.db

# Run isolated end-to-end REST + MCP verification (Windows PowerShell)
powershell -ExecutionPolicy Bypass -File scripts/verify-mcp-e2e.ps1
```

Verify liveness and docs:
- Health: `GET http://localhost:8080/api/v1/health`
- Swagger UI (dev only; disabled in `prod`): `http://localhost:8080/swagger-ui/index.html` (`GET /v3/api-docs`)

---

## REST & MCP Quickstart
1. **Register a user:** `POST /api/v1/users` (`{"username":"alice","email":"alice@example.com"}`) → save the one-time `apiKey`.
2. **Create a project & session:** `POST /api/v1/projects`, then `POST /api/v1/sessions`.
3. **Log conversations & messages:** `POST /api/v1/conversations` → `POST /api/v1/conversations/{id}/messages`.
4. **Store & retrieve memories:** `POST /api/v1/memories` → `GET /api/v1/memories?query=...` → `GET /api/v1/context?sessionId=...`.
5. **Connect via MCP (`/api/v1/mcp`):** Send `X-API-Key` and `Accept: application/json, text/event-stream`, call `initialize` to obtain `Mcp-Session-Id`, then `tools/list` and `tools/call`.

### MCP Tools (`/api/v1/mcp`)
| Tool | Purpose |
| :--- | :--- |
| `save_memory` | Store a `GLOBAL`, `PROJECT`, or `SESSION` memory |
| `search_memories` | Search active memories by query, scope, project, or category |
| `get_context` | Assemble ranked context (`SESSION > PROJECT > GLOBAL`) within budget |
| `list_memories` | List active memories with bounded pagination |
| `update_memory` | Update content, title, tags, importance, or expiration |
| `delete_memory` | Soft-deactivate an owned memory (`active = false`) |

---

## Client Integration Snippets (GUI Clients NOT YET VERIFIED)

- **Claude Desktop** (via `npx mcp-remote` STDIO bridge; see [docs/integrations/CLAUDE.md](docs/integrations/CLAUDE.md)):
  ```json
  {
    "mcpServers": {
      "omnimemory-ai": {
        "command": "npx",
        "args": ["-y", "mcp-remote", "http://localhost:8080/api/v1/mcp", "--header", "X-API-Key: ${OMNIMEMORY_API_KEY}"],
        "env": { "OMNIMEMORY_API_KEY": "<YOUR_OMNIMEMORY_API_KEY>" }
      }
    }
  }
  ```
- **Cursor** (Streamable HTTP in `.cursor/mcp.json` or `~/.cursor/mcp.json`; see [docs/integrations/CURSOR.md](docs/integrations/CURSOR.md)):
  ```json
  {
    "mcpServers": {
      "omnimemory-ai": {
        "url": "http://localhost:8080/api/v1/mcp",
        "headers": { "X-API-Key": "<YOUR_OMNIMEMORY_API_KEY>" }
      }
    }
  }
  ```

---

## Documentation
- Architecture: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) & [docs/MCP_SERVER_ARCHITECTURE.md](docs/MCP_SERVER_ARCHITECTURE.md)
- API Reference: [docs/API_REFERENCE.md](docs/API_REFERENCE.md)
- Client Integration Guides: [docs/integrations/CLAUDE.md](docs/integrations/CLAUDE.md), [docs/integrations/CURSOR.md](docs/integrations/CURSOR.md), [docs/integrations/MCP_CLIENT_COMPATIBILITY.md](docs/integrations/MCP_CLIENT_COMPATIBILITY.md)
- Security & Database: [docs/SECURITY.md](docs/SECURITY.md), [docs/DATABASE.md](docs/DATABASE.md)
- Deployment & Operations: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md), [docs/OPERATIONS.md](docs/OPERATIONS.md)
- Release & Audits: [docs/RELEASE_NOTES_v1.0.0.md](docs/RELEASE_NOTES_v1.0.0.md), [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md), [docs/PROJECT_COMPLETION_REPORT.md](docs/PROJECT_COMPLETION_REPORT.md)

---

## Troubleshooting & Known Limitations
- **401 Unauthorized on `/api/v1/mcp` or `/api/v1/**`:** Verify `X-API-Key: <key>` (or `Authorization: Bearer <key>`) is sent and not expired/revoked.
- **404 on `/swagger-ui/index.html` in `prod`:** Intentional; `application-prod.yml` disables Swagger/OpenAPI by default (`SWAGGER_ENABLED=false`).
- **Keyword Retrieval Only:** Deterministic keyword/importance/recency ranking is used in `v1.0.0`; semantic/vector retrieval is a future enhancement behind `MemoryRetriever`.
- **Single-Node SQLite:** Serialized Hikari pool (`maximum-pool-size: 1`) + WAL mode; suitable for single-node deployments.
- **External GUI Clients & Docker Not Verified Locally:** Claude Desktop, Cursor, and Docker were not installed in the release build environment; live GUI and container smoke tests remain pending manual verification.
- **STDIO Transport Deferred:** Direct `mcp-stdio` Spring profile is planned for a future phase; use `npx mcp-remote` for STDIO-only clients.
