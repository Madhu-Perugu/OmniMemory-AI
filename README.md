# OmniMemory AI

**One memory. Every AI. Zero repeated explanations.**

OmniMemory AI is an open-source-style, persistent, user-owned memory and conversation backend built with **Java 25**, **Spring Boot 3.5.7**, **Spring AI 1.1.8**, **Spring Data JPA**, and **SQLite**.

---

## 1. What Is OmniMemory AI?

OmniMemory AI gives AI tools and coding agents a shared, persistent memory layer backed by your own database. It exposes both a versioned **REST API (`/api/v1`)** and a **Model Context Protocol (MCP) Streamable HTTP server (`/api/v1/mcp`)**.

## 2. The Problem It Solves

Developers switch between AI coding assistants, chat tools, and fresh sessions constantly—and end up re-explaining their project stack, preferences, and architectural decisions every time. OmniMemory AI stores that context once, scopes it cleanly (`GLOBAL`, `PROJECT`, `SESSION`), and serves it back on demand.

## 3. How It Works

1. **Register & Authenticate:** Create a user account (`POST /api/v1/users`) to receive a one-time API key (`X-API-Key` or `Authorization: Bearer`).
2. **Organize & Store:** Group work into projects, sessions, and conversations, and save reusable memories (`GLOBAL`, `PROJECT`, or `SESSION`).
3. **Retrieve Ranked Context:** Query memories or assemble a character-budgeted context block (`SESSION > PROJECT > GLOBAL`, ordered by importance, confidence, recency, and keyword match).
4. **Connect AI Clients:** Point REST scripts or MCP-compatible AI clients to the same backend without duplicating data.

## 4. Main Capabilities

- **Multi-Key API Authentication:** SHA-256 hashed keys, key issuance, rotation, revocation, expiration, `lastUsedAt` tracking, and per-user sliding-window rate limiting (`60/min` default).
- **Strict User Data Isolation:** Every project, session, conversation, message, memory, and API key is scoped to the authenticated `UserPrincipal`.
- **Intelligent Memory Lifecycle:** `GLOBAL`, `PROJECT`, and `SESSION` scopes, SHA-256 `contentHash` deduplication, same-title conflict detection & versioning, `expiresAt` expiration, and soft deactivation.
- **Ranked Context Assembly:** Deterministic scoring within `omnimemory.context.max-chars` (default `8000`).
- **MCP Streamable HTTP Server (`/api/v1/mcp`):** Six user-isolated tools using `McpTransportContext` (no `userId` parameter exposed to callers).

## 5. Architecture Overview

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

- **REST API vs MCP:** Use REST (`/api/v1/**`) for scripts, apps, and managing users/keys/projects/sessions/conversations; use MCP (`/api/v1/mcp`) so AI agents can call memory tools natively.
- **Local vs Remote Deployment:** Run locally via `mvn spring-boot:run` or `java -jar ...` on `localhost:8080`, or deploy remotely behind a TLS reverse proxy using `--spring.profiles.active=prod` (see [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md)).

## 6. Technology Stack

- **Java 25** & **Apache Maven 3.9+**
- **Spring Boot 3.5.7** (WebMVC, Validation, Data JPA)
- **Spring AI 1.1.8** (`spring-ai-starter-mcp-server-webmvc`, MCP SDK `0.18.3`)
- **Hibernate 6.6** + **SQLite JDBC** (WAL mode, Hikari pool size `1`)
- **springdoc-openapi** (Swagger UI in dev; disabled by default in `prod`)
- **JUnit 5**, **Mockito**, `MockMvc`

## 7. Prerequisites

- **Java 25 JDK**
- **Apache Maven 3.9+**
- **Git**

## 8. Installation & Quickstart

```bash
git clone https://github.com/Madhu-Perugu/OmniMemory-AI.git
cd OmniMemory-AI
mvn clean test
mvn package
mvn spring-boot:run
```

Verify startup:
- Health: `GET http://localhost:8080/api/v1/health` → `{"status":"UP","application":"omnimemory-ai",...}`
- Full OS-specific setup: [docs/INSTALLATION.md](docs/INSTALLATION.md)

## 9. API Authentication

- `GET /api/v1/health` and `POST /api/v1/users` are public.
- All other `/api/v1/**` endpoints (including `/api/v1/mcp`) require `X-API-Key: <YOUR_API_KEY>` or `Authorization: Bearer <YOUR_API_KEY>`.
- Keys are stored as SHA-256 hashes only; manage keys via `/api/v1/auth/keys`.

## 10. First Memory Save & Retrieval Example

1. Register (`POST /api/v1/users`):
   ```bash
   curl -X POST http://localhost:8080/api/v1/users \
     -H "Content-Type: application/json" \
     -d '{"username":"devuser","email":"devuser@example.com"}'
   ```
2. Save a global memory (`POST /api/v1/memories`):
   ```bash
   curl -X POST http://localhost:8080/api/v1/memories \
     -H "X-API-Key: <YOUR_API_KEY>" \
     -H "Content-Type: application/json" \
     -d '{"scope":"GLOBAL","category":"PREFERENCE","title":"Code style","content":"Prefer concise Java 25 examples.","importance":4}'
   ```
3. Search (`GET /api/v1/memories?query=Java`) or assemble context (`GET /api/v1/context?query=Java`).

See [docs/GETTING_STARTED.md](docs/GETTING_STARTED.md) for the complete PowerShell and cURL walkthrough.

## 11. MCP Integration & Available Tools

Connect MCP clients to `http://localhost:8080/api/v1/mcp` with `X-API-Key: <YOUR_API_KEY>`.

| Tool | Purpose |
| :--- | :--- |
| `save_memory` | Store a `GLOBAL`, `PROJECT`, or `SESSION` memory with deduplication & versioning |
| `search_memories` | Search active memories by query, scope, project, session, or category |
| `get_context` | Assemble ranked context (`SESSION > PROJECT > GLOBAL`) within `maxChars` |
| `list_memories` | List active memories with bounded pagination |
| `update_memory` | Update title, content, tags, importance, confidence, or expiration |
| `delete_memory` | Soft-deactivate an owned memory (`active = false`) |
| `list_projects` | List owned projects to discover `projectId` values |
| `create_project` | Create a new user-owned project |
| `list_sessions` | List owned sessions to discover `sessionId` values |
| `create_session` | Start a new user-owned AI working session |
| `close_session` | Close an active user-owned AI working session |
| `get_memory_history` | Return chronological version history for a memory |

See [docs/MCP_QUICKSTART.md](docs/MCP_QUICKSTART.md) for Cursor & Claude Desktop setup. *(Note: protocol and tools are verified; live Cursor and Claude Desktop GUI connections are **NOT YET VERIFIED**.)*

## 12. API Documentation (Swagger UI)

- **Dev mode:** `http://localhost:8080/swagger-ui/index.html` and `http://localhost:8080/v3/api-docs`
- **Production (`prod` profile):** Disabled by default (`SWAGGER_ENABLED=false`, `OPENAPI_ENABLED=false`).

## 13. Configuration

- Default config: `src/main/resources/application.yml` (`server.port: 8080`, `jdbc:sqlite:omnimemory.db`, `requests-per-minute: 60`, `max-chars: 8000`).
- Production config: `src/main/resources/application-prod.yml` using `PORT`, `OMNIMEMORY_DB_PATH`, `RATE_LIMIT_RPM`, `CONTEXT_MAX_CHARS`, `SWAGGER_ENABLED`, and `OPENAPI_ENABLED` (see [.env.example](.env.example)).

## 14. Security Considerations

- SHA-256 API-key hashing, `McpTransportContext` tenant isolation, parameterized JPA queries, `GlobalExceptionHandler` (`ProblemDetail` without stack traces), and per-user rate limiting.
- Run behind HTTPS/TLS when exposed beyond `localhost`. See [docs/SECURITY.md](docs/SECURITY.md).

## 15. Testing Instructions

```bash
mvn clean test
mvn package
```

Isolated live REST + MCP verification (Windows PowerShell):
```powershell
powershell -ExecutionPolicy Bypass -File scripts/verify-mcp-e2e.ps1
```

## 16. Troubleshooting, Limitations & Roadmap

- **Troubleshooting:** See [docs/TROUBLESHOOTING.md](docs/TROUBLESHOOTING.md).
- **Current Limitations:** Keyword/recency/importance retrieval only (no vector DB), single-node SQLite (`maximum-pool-size: 1`), in-memory rate-limit buckets, in-memory pagination slicing in `list_memories`, and unverified live Cursor/Claude Desktop GUIs & Docker execution.
- **Roadmap:** Direct `mcp-stdio` profile, `Pageable` DB pagination for `list_memories`, and optional semantic retrieval behind `MemoryRetriever`.

## 17. License & Contributing

- **License:** Licensed under the [MIT License](LICENSE).
- **Contributing:** See [CONTRIBUTING.md](CONTRIBUTING.md).

---

## Documentation Navigation

- [Installation Guide](docs/INSTALLATION.md)
- [Getting Started Guide](docs/GETTING_STARTED.md)
- [MCP Quickstart](docs/MCP_QUICKSTART.md)
- [API Reference](docs/API_REFERENCE.md)
- [System Architecture](docs/ARCHITECTURE.md)
- [MCP Server Architecture](docs/MCP_SERVER_ARCHITECTURE.md)
- [Deployment Guide](docs/DEPLOYMENT.md)
- [Operations Guide](docs/OPERATIONS.md)
- [Security Architecture](docs/SECURITY.md)
- [Database Guide](docs/DATABASE.md)
- [Troubleshooting Guide](docs/TROUBLESHOOTING.md)
- [Contributing Guide](CONTRIBUTING.md)
- [Release Notes (v1.0.0)](docs/RELEASE_NOTES_v1.0.0.md)
- [Release Checklist](docs/RELEASE_CHECKLIST.md)
- [Project Completion Report](docs/PROJECT_COMPLETION_REPORT.md)
