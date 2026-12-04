# OmniMemory-AI
**One memory. Every AI. Zero repeated explanations.**

OmniMemory AI is a centralized, persistent, user-owned memory and conversation backend built with **Java 25**, **Spring Boot 3.5.7**, **Spring AI 1.1.8**, **Spring Data JPA**, and **SQLite**. It exposes a user-isolated REST API (`/api/v1`) and a **Model Context Protocol (MCP)** Streamable HTTP server (`/api/v1/mcp`) so AI platforms and coding agents can store, rank, and reuse context across projects and sessions.

---

## Key Capabilities
- **Multi-Key API Authentication:** SHA-256 hashed keys (`X-API-Key` / `Bearer`), key issuance, rotation, revocation, expiration, `lastUsedAt` tracking, and sliding-window rate limiting.
- **Strict User Data Isolation:** Every project, session, conversation, message, memory, and API key is scoped to the authenticated `UserPrincipal`.
- **Intelligent Memory Lifecycle:** `GLOBAL`, `PROJECT`, and `SESSION` scopes, SHA-256 `contentHash` deduplication, same-title conflict detection & versioning, `expiresAt` expiration, message-level provenance, and soft deactivation.
- **Ranked Context Assembly:** Explainable scoring (`SESSION` > `PROJECT` > `GLOBAL`, importance, confidence, recency, keyword match) within a configurable `maxChars` budget.
- **MCP Server (`/api/v1/mcp`):** Streamable HTTP server exposing `search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, and `delete_memory` via `McpTransportContext`.

---

## Prerequisites
- **Java 25** (JDK 25+)
- **Apache Maven 3.9+**

## Build, Test, and Run
```bash
# Run full automated test suite
mvn clean test

# Build executable JAR
mvn clean package

# Run locally (SQLite stored at ./omnimemory.db)
mvn spring-boot:run

# Run packaged JAR with production profile
java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod --OMNIMEMORY_DB_PATH=./omnimemory.db
```

Verify liveness and docs:
- Health: `GET http://localhost:8080/api/v1/health`
- Swagger UI (dev): `http://localhost:8080/swagger-ui/index.html` (`GET /v3/api-docs`)

---

## REST & MCP Quickstart
1. **Register a user:** `POST /api/v1/users` (`{"username":"alice","email":"alice@example.com"}`) → save the one-time `apiKey`.
2. **Create a project & session:** `POST /api/v1/projects`, then `POST /api/v1/sessions`.
3. **Log conversations & messages:** `POST /api/v1/conversations` → `POST /api/v1/conversations/{id}/messages`.
4. **Store & retrieve memories:** `POST /api/v1/memories` → `GET /api/v1/memories?query=...` → `GET /api/v1/context?sessionId=...`.
5. **Connect via MCP (`/api/v1/mcp`):** Send `X-API-Key` and `Accept: application/json, text/event-stream`, call `initialize` to obtain `Mcp-Session-Id`, then `tools/list` and `tools/call`.

---

## Documentation
- Architecture: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)
- API Reference: [docs/API_REFERENCE.md](docs/API_REFERENCE.md)
- MCP Server Architecture: [docs/MCP_SERVER_ARCHITECTURE.md](docs/MCP_SERVER_ARCHITECTURE.md)
- Client Integration Guides: [docs/integrations/CLAUDE.md](docs/integrations/CLAUDE.md), [docs/integrations/CURSOR.md](docs/integrations/CURSOR.md), [docs/integrations/MCP_CLIENT_COMPATIBILITY.md](docs/integrations/MCP_CLIENT_COMPATIBILITY.md)
- Security & Database: [docs/SECURITY.md](docs/SECURITY.md), [docs/DATABASE.md](docs/DATABASE.md)
- Deployment & Operations: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md), [docs/OPERATIONS.md](docs/OPERATIONS.md)
- Audits & Release: [docs/PROJECT_AUDIT.md](docs/PROJECT_AUDIT.md), [docs/RELEASE_CHECKLIST.md](docs/RELEASE_CHECKLIST.md), [docs/PROJECT_COMPLETION_REPORT.md](docs/PROJECT_COMPLETION_REPORT.md)

---

## Current Limitations & Roadmap
- **Keyword Retrieval Only:** Deterministic keyword/importance/recency ranking is used in MVP; semantic/vector retrieval is a future enhancement behind `MemoryRetriever`.
- **Single-Node SQLite:** Serialized Hikari pool (`maximum-pool-size: 1`) + WAL mode; suitable for single-node deployments.
- **External GUI Clients Untested:** Claude Desktop and Cursor are not installed locally, so live GUI client testing remains pending (see [docs/integrations/MCP_CLIENT_COMPATIBILITY.md](docs/integrations/MCP_CLIENT_COMPATIBILITY.md)).
- **STDIO Transport Deferred:** Local `mcp-stdio` profile is planned for a future phase.
