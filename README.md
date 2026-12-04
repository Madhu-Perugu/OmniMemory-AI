# OmniMemory-AI
One memory. Every AI. Zero repeated explanations.

OmniMemory AI is a centralized memory and conversation management backend built with **Java 25**, **Spring Boot**, **Spring Data JPA**, and **SQLite**. It exposes a user-isolated REST API (`/api/v1`) so AI platforms and coding agents can persist and retrieve shared context across sessions and projects.

For the full design, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md). For MCP integration, see [docs/MCP_SERVER_ARCHITECTURE.md](docs/MCP_SERVER_ARCHITECTURE.md) and [docs/CLAUDE_DESKTOP_INTEGRATION.md](docs/CLAUDE_DESKTOP_INTEGRATION.md).

---

## MCP Server (Streamable HTTP)

OmniMemory AI also exposes an authenticated **Model Context Protocol (MCP)** Streamable HTTP endpoint at `/api/v1/mcp` (`X-API-Key` or `Authorization: Bearer <apiKey>`), providing six tools (`search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, `delete_memory`) backed by `MemoryService` and `ContextService`.

Interactive REST API documentation (Swagger UI) is available at `http://localhost:8080/swagger-ui/index.html` (OpenAPI spec at `/v3/api-docs`).

---

## Prerequisites

- **Java 25** (JDK 25+)
- **Apache Maven 3.9+**

---

## Build, Test, and Run

Run the full unit and integration test suite:
```bash
mvn test
```

Start the server locally (creates `omnimemory.db` in the project root):
```bash
mvn spring-boot:run
```

Verify the server is up:
```bash
curl http://localhost:8080/api/v1/health
```

---

## API Quickstart (`/api/v1`)

All endpoints except `GET /api/v1/health` and `POST /api/v1/users` require an API key via `X-API-Key: <apiKey>` (or `Authorization: Bearer <apiKey>`).

1. **Register a user** (save the returned `apiKey` — it is shown only once):
   ```bash
   curl -X POST http://localhost:8080/api/v1/users \
     -H "Content-Type: application/json" \
     -d '{"username":"alice","email":"alice@example.com"}'
   ```

2. **Create a project**:
   ```bash
   curl -X POST http://localhost:8080/api/v1/projects \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -d '{"name":"OmniMemory","description":"Central AI memory backend"}'
   ```

3. **Start a session**:
   ```bash
   curl -X POST http://localhost:8080/api/v1/sessions \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -d '{"projectId":"<PROJECT_ID>","clientPlatform":"CLAUDE"}'
   ```

4. **Create a conversation & append a message**:
   ```bash
   curl -X POST http://localhost:8080/api/v1/conversations \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -d '{"sessionId":"<SESSION_ID>","title":"Architecture Planning"}'

   curl -X POST http://localhost:8080/api/v1/conversations/<CONVERSATION_ID>/messages \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -d '{"role":"USER","content":"Use Java 25 and SQLite for the MVP."}'
   ```

5. **Store a memory** (`GLOBAL`, `PROJECT`, or `SESSION` scope):
   ```bash
   curl -X POST http://localhost:8080/api/v1/memories \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -d '{
       "scope":"PROJECT",
       "projectId":"<PROJECT_ID>",
       "category":"DECISION",
       "title":"Database",
       "content":"Use SQLite with Spring Data JPA for the MVP.",
       "tags":"db,sqlite",
       "importance":5
     }'
   ```

6. **Retrieve assembled AI context**:
   ```bash
   curl "http://localhost:8080/api/v1/context?sessionId=<SESSION_ID>" \
     -H "X-API-Key: $API_KEY"
   ```

