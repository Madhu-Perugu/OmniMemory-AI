# Troubleshooting Guide

Common setup, runtime, authentication, database, and MCP issues with diagnostic commands and fixes.

---

## 1. Java Version Mismatch
- **Symptom:** `mvn clean test` fails with `release version 25 not supported` or `UnsupportedClassVersionError`.
- **Check:**
  ```bash
  java -version
  mvn -version
  ```
- **Fix:** Ensure `JAVA_HOME` points to JDK 25+ and `%JAVA_HOME%\bin` (Windows) or `$JAVA_HOME/bin` (Linux/macOS) precedes older Java installations in `PATH`.

## 2. Maven Build Failure
- **Symptom:** Dependency resolution fails or stale classes remain.
- **Fix:**
  ```bash
  mvn clean test -U
  ```

## 3. Port `8080` Already in Use
- **Symptom:** `Web server failed to start. Port 8080 was already in use.`
- **Check:**
  - Windows PowerShell: `Get-NetTCPConnection -LocalPort 8080`
  - Linux/macOS: `lsof -i :8080`
- **Fix:** Stop the conflicting process or start OmniMemory AI on another port:
  ```bash
  java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --server.port=8081
  ```
  (In `prod` profile, pass `--PORT=8081`.)

## 4. Database Initialization Errors & SQLite File Permissions
- **Symptom:** `SQLITE_CANTOPEN` or `SQLITE_READONLY` on startup.
- **Fix:**
  - Ensure the parent directory of `OMNIMEMORY_DB_PATH` exists and is writable by the running OS user.
  - Keep `omnimemory.db`, `omnimemory.db-wal`, and `omnimemory.db-shm` in the same writable directory.
  - On Linux/macOS production hosts, ensure owner-only permissions (`chmod 600 /data/omnimemory.db`).

## 5. HTTP `401 Unauthorized` (Invalid, Expired, or Revoked API Key)
- **Symptom:** `401` JSON `ProblemDetail` (`Missing API key`, `Invalid API key`, or expired/revoked key).
- **Fix:**
  - Verify you are sending `X-API-Key: omni_...` or `Authorization: Bearer omni_...`.
  - List active keys with `GET /api/v1/auth/keys` (using another valid key) or register a new test user via `POST /api/v1/users`.

## 6. HTTP `404 Not Found`
- **Symptom:**
  - `/swagger-ui/index.html` or `/v3/api-docs` returns `404` → Expected in `prod` profile where `SWAGGER_ENABLED=false` and `OPENAPI_ENABLED=false`. Start without `prod` or pass `--SWAGGER_ENABLED=true --OPENAPI_ENABLED=true`.
  - Project/session/memory/conversation ID returns `404` → Either the ID does not exist or it belongs to a different user (ownership isolation returns `404` to avoid enumeration).

## 7. HTTP `429 Too Many Requests` (Rate Limiting)
- **Symptom:** Burst requests to `POST /api/v1/users`, `/api/v1/auth/keys/**`, or `/api/v1/mcp` return `429`.
- **Fix:** Default limit is `60` requests/minute (`omnimemory.rate-limit.requests-per-minute`). Wait for the 60-second window to reset or adjust `RATE_LIMIT_RPM` in `prod`.

## 8. Missing Environment Variables in `prod`
- **Symptom:** Database attempts to write to `/data/omnimemory.db` on Windows or non-container Linux where `/data` does not exist.
- **Fix:** Always pass `--OMNIMEMORY_DB_PATH=./data/omnimemory.db` (or set `OMNIMEMORY_DB_PATH` in `.env` / environment) when using `--spring.profiles.active=prod`.

## 9. MCP Connection Failures (cURL / Cursor / Claude Desktop)
- **Missing `Accept` header (`406` / transport error):** Always include `Accept: application/json, text/event-stream` for direct HTTP MCP calls.
- **Missing `Mcp-Session-Id`:** Send `initialize` first and pass the returned `Mcp-Session-Id` header on subsequent `tools/list` and `tools/call` requests.
- **Claude Desktop `npx mcp-remote` fails:** Verify Node.js (`node -v` and `npx -v`) is installed and on the system `PATH`, and confirm `OMNIMEMORY_API_KEY` is set in the `env` block of `claude_desktop_config.json`.
- **Cursor cannot connect:** Verify the OmniMemory AI server is running on `http://localhost:8080`, check `GET /api/v1/health`, and confirm `headers.X-API-Key` is set in `.cursor/mcp.json`.
