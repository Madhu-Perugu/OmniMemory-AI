# OmniMemory AI — Runtime Verification & API Integration Report

> **Date:** 2026-12-04  
> **Git Commit:** `3aace5a` (`main`, clean working tree)  
> **Runtime:** Java `25.0.4.1`, Spring Boot `3.5.7`, Tomcat `10.1.48`, Hibernate `6.6.33.Final`, SQLite JDBC `3.49.1.0`  
> **Isolated Verification DB:** `target/runtime-verify.db` (existing `omnimemory.db` untouched)

---

## 1. Application Startup Result — **PASS**
- Started via `mvn spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.url=jdbc:sqlite:target/runtime-verify.db"`.
- Tomcat initialized on port `8080` (`context path '/'`), scanned `7` JPA repositories, initialized HikariPool-1 + SQLite `3.49.1`, and started in `9.312s` (first run) and `9.45s` (restart run).
- Zero bean initialization errors, zero database connection errors, zero missing configuration errors.

## 2. Swagger UI Result — **PASS**
- `GET http://localhost:8080/swagger-ui/index.html` returned `200 OK` (HTML payload, `734` bytes).

## 3. OpenAPI Result — **PASS**
- `GET http://localhost:8080/v3/api-docs` returned `200 OK` (`openapi: "3.1.0"`, `info.title: "OmniMemory AI API"`).

---

## 4. API Integration Test Results — **42 / 42 PASS**

*(All requests used synthetic users `qa_alice` and `qa_bob`; raw API keys are redacted.)*

| # | Test | Method | Endpoint | Expected | Actual | Result | Response Summary |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| 1 | Health | `GET` | `/api/v1/health` | 200 | 200 | **PASS** | `status=UP, service=omnimemory-ai` |
| 2 | SwaggerUI | `GET` | `/swagger-ui/index.html` | 200 | 200 | **PASS** | HTML served (`734` bytes) |
| 3 | OpenAPI | `GET` | `/v3/api-docs` | 200 | 200 | **PASS** | `openapi=3.1.0`, `OmniMemory AI API` |
| 4 | MissingKey | `GET` | `/api/v1/users/me` | 401 | 401 | **PASS** | Rejected without API key |
| 5 | InvalidKey | `GET` | `/api/v1/users/me` | 401 | 401 | **PASS** | Rejected invalid key |
| 6 | RegisterUserA | `POST` | `/api/v1/users` | 201 | 201 | **PASS** | `username=qa_alice`, key issued (`omni_4p9vR...`) |
| 7 | RegisterUserB | `POST` | `/api/v1/users` | 201 | 201 | **PASS** | `username=qa_bob` |
| 8 | DuplicateUsername | `POST` | `/api/v1/users` | 409 | 409 | **PASS** | `ProblemDetail` Conflict |
| 9 | InvalidRegisterPayload | `POST` | `/api/v1/users` | 400 | 400 | **PASS** | `ProblemDetail` field errors (`email`, `username`) |
| 10 | GetProfileA | `GET` | `/api/v1/users/me` | 200 | 200 | **PASS** | Authenticated profile returned |
| 11 | CreateExtraKey | `POST` | `/api/v1/auth/keys` | 201 | 201 | **PASS** | `label=qa-agent` |
| 12 | CreateExpiringKey | `POST` | `/api/v1/auth/keys` | 201 | 201 | **PASS** | Short-lived key (`+2s`) issued |
| 13 | ExpiredKeyRejected | `GET` | `/api/v1/users/me` | 401 | 401 | **PASS** | Rejected after `3s` |
| 14 | RotateKey | `POST` | `/api/v1/auth/keys/{id}/rotate` | 200 | 200 | **PASS** | Replacement key issued |
| 15 | RotatedOldKeyRejected | `GET` | `/api/v1/users/me` | 401 | 401 | **PASS** | Old key invalidated immediately |
| 16 | RotatedNewKeyWorks | `GET` | `/api/v1/users/me` | 200 | 200 | **PASS** | New key authenticated |
| 17 | RevokeKey | `DELETE` | `/api/v1/auth/keys/{id}` | 204 | 204 | **PASS** | Key revoked |
| 18 | RevokedKeyRejected | `GET` | `/api/v1/users/me` | 401 | 401 | **PASS** | Revoked key rejected |
| 19 | CreateProject | `POST` | `/api/v1/projects` | 201 | 201 | **PASS** | Project created |
| 20 | GetProject | `GET` | `/api/v1/projects/{id}` | 200 | 200 | **PASS** | Project retrieved |
| 21 | CreateSession | `POST` | `/api/v1/sessions` | 201 | 201 | **PASS** | `ACTIVE` session created |
| 22 | CreateConversation | `POST` | `/api/v1/conversations` | 201 | 201 | **PASS** | Conversation created |
| 23 | AppendMessage1 | `POST` | `/api/v1/conversations/{id}/messages` | 201 | 201 | **PASS** | `sequenceNumber=1` |
| 24 | AppendMessage2 | `POST` | `/api/v1/conversations/{id}/messages` | 201 | 201 | **PASS** | `sequenceNumber=2` |
| 25 | ListMessages | `GET` | `/api/v1/conversations/{id}/messages` | 200 | 200 | **PASS** | `count=2` |
| 26 | CreateGlobalMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | `GLOBAL` memory stored |
| 27 | CreateProjectMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | `PROJECT` memory with `sourceMessageId` |
| 28 | DeduplicateMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | `deduplicated=true`, same `id` returned |
| 29 | ConflictVersionMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | `conflictDetected=true`, `previousVersionId` linked |
| 30 | CreateSessionMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | `SESSION` memory stored |
| 31 | CreateExpiringMemory | `POST` | `/api/v1/memories` | 201 | 201 | **PASS** | Short-lived memory (`+2s`) stored |
| 32 | SearchMemories | `GET` | `/api/v1/memories?query=WAL` | 200 | 200 | **PASS** | `count=1` (superseded & expired excluded) |
| 33 | ContextRetrieval | `GET` | `/api/v1/context` | 200 | 200 | **PASS** | `mems=3, msgs=2, firstScope=SESSION, chars=260` |
| 34 | CrossUserProject | `GET` | `/api/v1/projects/{id}` | 404 | 404 | **PASS** | User B blocked |
| 35 | CrossUserSession | `GET` | `/api/v1/sessions/{id}` | 404 | 404 | **PASS** | User B blocked |
| 36 | CrossUserConversation | `GET` | `/api/v1/conversations/{id}` | 404 | 404 | **PASS** | User B blocked |
| 37 | CrossUserMessages | `GET` | `/api/v1/conversations/{id}/messages` | 404 | 404 | **PASS** | User B blocked |
| 38 | CrossUserMemory | `GET` | `/api/v1/memories/{id}` | 404 | 404 | **PASS** | User B blocked |
| 39 | CrossUserContext | `GET` | `/api/v1/context` | 404 | 404 | **PASS** | User B blocked |
| 40 | CrossUserKey | `DELETE` | `/api/v1/auth/keys/{id}` | 404 | 404 | **PASS** | User B blocked |
| 41 | RateLimit429 | `POST` | `/api/v1/users` | 429 | 429 | **PASS** | Triggered at attempt 57 (60/min bucket) |
| 42 | RestartPersistence | `GET` | `/api/v1/projects/{id}` | 200 | 200 | **PASS** | Data survived full server stop & restart |

*(Note: Automated Maven suite `mvn clean test` also passed 40/40 tests across 17 test classes prior to this runtime run.)*

---

## 5. Authentication & Security Results — **PASS**
- Missing, invalid, expired, rotated-old, and revoked API keys all returned `401 Unauthorized`.
- `RateLimitFilter` enforced the 60 req/min sliding window on `POST /api/v1/users`, returning `429 Too Many Requests`.
- Only SHA-256 `keyHash` and masked `keyPrefix` are persisted in `api_keys`; raw keys are returned once on creation/rotation and never logged.

## 6. User-Isolation Results — **PASS**
- User B (`qa_bob`) attempting to access User A's (`qa_alice`) project, session, conversation, messages, memory, context, or API key received `404 Not Found` on all 7 checks.

## 7. Database Persistence Results — **PASS**
- SQLite `3.49.1` initialized with `PRAGMA journal_mode=WAL; PRAGMA busy_timeout=5000; PRAGMA foreign_keys=ON;`.
- All entities persisted cleanly across transactions, and `qa_alice`'s project remained intact after stopping and restarting the application against `target/runtime-verify.db`.

## 8. Context Retrieval Results — **PASS**
- `KeywordSqlMemoryRetriever` ranks by `scope` (`SESSION` +30, `PROJECT` +20, `GLOBAL` +10) + `importance * 5` + `confidence * 10` + recency + keyword match, excludes expired/superseded memories, and deduplicates by `contentHash`.
- Verified `GET /api/v1/context?sessionId=...&maxChars=1000` returned 3 active memories (`SESSION` first), 2 recent messages, `charactersUsed=260`, and excluded the expired memory.

---

## 9. Issues Discovered & Severity Classification

- **CRITICAL:** None.
- **HIGH:** None.
- **MEDIUM:** None.
- **LOW:**
  1. `RateLimitFilter` stores sliding-window counters in an in-memory `ConcurrentHashMap` without periodic eviction of stale IP/path buckets (acceptable for single-node MVP, could grow slowly over long uptime).
  2. `RateLimitFilter` keys buckets by `request.getRemoteAddr()`; behind a reverse proxy, `X-Forwarded-For` is not parsed (intentional unless proxy headers are trusted).
- **INFORMATIONAL:**
  1. `PRAGMA foreign_keys=ON;` is configured in `application.yml` and verified in connection init, though direct SQLite FK-violation testing outside JPA was not separately executed.
  2. `omnimemory.db` in the repo root was not touched; all runtime tests ran against `target/runtime-verify.db`.

## 10. Recommended Fixes (Optional Hardening)
- Add a lightweight periodic cleanup or bounded cache size in `RateLimitFilter` for expired timestamp buckets.

## 11. Commands Used to Reproduce
- Automated tests: `mvn clean test`
- Live runtime verification: `mvn spring-boot:run -Dspring-boot.run.arguments="--spring.datasource.url=jdbc:sqlite:target/runtime-verify.db"`
