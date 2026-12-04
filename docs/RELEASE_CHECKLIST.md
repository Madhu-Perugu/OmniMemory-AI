# OmniMemory AI — Release Checklist

This checklist tracks pre-release verification for `omnimemory-ai` (`0.1.0-SNAPSHOT`).

## 1. Build & Automated Tests

- [x] `mvn clean package` passes cleanly on Java 25 (`25.0.4.1`) and Maven `3.9.9`
- [x] Full test suite passes: `Tests run: 55, Failures: 0, Errors: 0, Skipped: 0`
- [x] Packaged fat JAR builds cleanly: `target/omnimemory-ai-0.1.0-SNAPSHOT.jar`

## 2. Live Packaged-JAR `prod` Profile Verification

Executed against `java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod --OMNIMEMORY_DB_PATH=target/pkg-verify.db --PORT=18085`:

- [x] `GET /api/v1/health` returns `200`
- [x] `GET /swagger-ui/index.html` returns `404` when Swagger UI is disabled in `prod`
- [x] Malformed JSON to `POST /api/v1/memories` returns `400` without leaking stack traces
- [x] `POST /api/v1/users` registers a user and issues an API key
- [x] `POST /api/v1/projects` creates a project (`201`)
- [x] `POST /api/v1/memories` stores a project-scoped memory (`201`)
- [x] `GET /api/v1/context` returns `200` with assembled context
- [x] `POST /api/v1/mcp` `initialize` returns `200` with `Mcp-Session-Id`
- [x] `POST /api/v1/mcp` `tools/list` returns `200` with all 6 tools (`save_memory`, `search_memories`, `get_context`, `list_memories`, `update_memory`, `delete_memory`)

## 3. Security & Configuration Hygiene

- [x] No hardcoded API keys or credentials in `src/` or `docs/`
- [x] `ApiKeyAuthFilter` protects `/api/v1/**` (except `GET /api/v1/health` and `POST /api/v1/users`)
- [x] `RateLimitFilter` enforces per-user RPM limits and evicts stale buckets (`MAX_TRACKED_BUCKETS = 10_000`)
- [x] `GlobalExceptionHandler` handles malformed JSON (`400`), type mismatches (`400`), missing static/disabled resources (`404`), and unexpected errors (`500`) without exposing stack traces
- [x] `server.error.include-stacktrace: never` and `server.error.include-message: never` set in `application.yml`
- [x] `application-prod.yml` disables Swagger UI and OpenAPI docs by default and enables graceful shutdown

## 4. Documentation & Deployment Artifacts

- [x] `README.md` updated with architecture, quickstart, REST & MCP overview, and doc links
- [x] `docs/PROJECT_AUDIT.md`
- [x] `docs/API_REFERENCE.md`
- [x] `docs/SECURITY.md`
- [x] `docs/DATABASE.md`
- [x] `docs/DEPLOYMENT.md`
- [x] `docs/OPERATIONS.md`
- [x] `docs/integrations/CLAUDE.md`
- [x] `docs/integrations/CURSOR.md`
- [x] `docs/integrations/MCP_CLIENT_COMPATIBILITY.md`
- [x] `Dockerfile` (multi-stage Temurin 25 build, non-root `omnimemory` user, `/data` volume)

## 5. Pending External Client Verification

- [ ] Live end-to-end GUI smoke test in **Claude Desktop** (not installed in build environment)
- [ ] Live end-to-end GUI smoke test in **Cursor** (not installed in build environment)
- [ ] Container runtime smoke test with Docker daemon (`docker build` / `docker run`) if deploying via Docker
