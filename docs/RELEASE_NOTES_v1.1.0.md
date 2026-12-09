# OmniMemory AI v1.1.0 — Release Notes

**Release Date:** 2026-12-09  
**Stack:** Java 25, Spring Boot 3.5.7, Spring AI 1.1.8, MCP SDK 0.18.3, Spring Data JPA / Hibernate 6.6.33, SQLite JDBC 3.49.1.0

---

## Highlights

- **Database-Level Pagination (`list_memories`):** `MemoryRepository.findPaged` and `MemoryService.listPaged` execute paged queries directly against SQLite instead of slicing all active memories in memory.
- **Native `stdio` MCP Profile (`application-stdio.yml`):** Run `java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=stdio` with `OMNIMEMORY_API_KEY` for STDIO-only MCP clients.
- **User Memory Export & Import:** Added `GET /api/v1/memories/export` and `POST /api/v1/memories/import` (batch up to 500 items with SHA-256 deduplication and strict user ownership).
- **Rate-Limit `Retry-After` Header:** `RateLimitFilter` now returns `Retry-After: 60` on `429 Too Many Requests`.
- **Optional Registration Gate:** Configure `OMNIMEMORY_REGISTRATION_TOKEN` (`omnimemory.auth.registration-token`) to require `X-Registration-Token` on `POST /api/v1/users`.
- **Developer Onboarding & License:** Added [LICENSE](../LICENSE) (MIT), [CONTRIBUTING.md](../CONTRIBUTING.md), [INSTALLATION.md](INSTALLATION.md), [GETTING_STARTED.md](GETTING_STARTED.md), [MCP_QUICKSTART.md](MCP_QUICKSTART.md), and [TROUBLESHOOTING.md](TROUBLESHOOTING.md).

## Verification

- `mvn clean package`: `Tests run: 57, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`
- Packaged JAR `prod` E2E (`scripts/verify-mcp-e2e.ps1`): passed (`SERVER_START=OK`, `CONTEXT_SCOPES=SESSION>PROJECT>GLOBAL`, `USER_B_ISOLATED=True`, `PERSISTED_AFTER_RESTART=True`)
