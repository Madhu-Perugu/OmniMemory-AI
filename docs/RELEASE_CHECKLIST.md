# OmniMemory AI — `v1.0.0` Release Checklist

## 1. Build & Automated Tests

- [x] `mvn clean test` passes on Java `25.0.4.1` and Maven `3.9.9` (`55` tests, `0` failures, `0` errors, `0` skipped)
- [x] `mvn package` builds `target/omnimemory-ai-0.1.0-SNAPSHOT.jar`

## 2. Packaged JAR `prod`-Profile End-to-End Verification

Executed against `target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod --OMNIMEMORY_DB_PATH=target/e2e-v1.db --PORT=18086`:

- [x] `GET /api/v1/health` → `200`
- [x] `GET /swagger-ui/index.html` → `404` & `GET /v3/api-docs` → `404`
- [x] Unauthenticated REST/MCP & invalid `X-API-Key` → `401`
- [x] User A & User B registration (`POST /api/v1/users`)
- [x] Project (`POST /api/v1/projects`) & Session (`POST /api/v1/sessions`) creation
- [x] MCP `initialize` (`200`) + `tools/list` (`200`, 6 tools)
- [x] MCP `save_memory` (`GLOBAL`, `PROJECT`, `SESSION`) + `get_context` (`SESSION>PROJECT>GLOBAL`)
- [x] MCP `update_memory`, `delete_memory`, `list_memories`, `search_memories`
- [x] Cross-user isolation (`USER_B_SEARCH_COUNT=0`, `USER_B_TAMPER_ERROR=True`)
- [x] Server stop & restart on same `target/e2e-v1.db` → `PERSISTED_AFTER_RESTART=True`
- [x] Logs verified clean (`LOG_KEY_LEAK=False`, `LOG_STACKTRACE=False`)

## 3. Repository & Documentation Hygiene

- [x] `.gitignore` excludes `target/`, `*.db`, `*.log`, `.env`, `.env.*`, `.cursor/mcp.json`
- [x] `README.md`, `docs/API_REFERENCE.md`, `docs/SECURITY.md`, `docs/DATABASE.md`, `docs/DEPLOYMENT.md`, `docs/OPERATIONS.md`
- [x] `docs/integrations/CLAUDE.md`, `docs/integrations/CURSOR.md`, `docs/integrations/MCP_CLIENT_COMPATIBILITY.md`
- [x] `docs/RELEASE_NOTES_v1.0.0.md` and `docs/PROJECT_COMPLETION_REPORT.md`

## 4. Pending Manual Verification (Not Installed in Build Environment)

- [ ] Live GUI smoke test in **Claude Desktop** (see [docs/integrations/CLAUDE.md](integrations/CLAUDE.md))
- [ ] Live GUI smoke test in **Cursor** (see [docs/integrations/CURSOR.md](integrations/CURSOR.md))
- [ ] Docker image build/run verification (`Dockerfile`)
- [ ] Commit final release docs, push to `origin/main`, and create `v1.0.0` tag
