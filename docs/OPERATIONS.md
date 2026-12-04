# OmniMemory AI — Operations Runbook

## 1. Startup & Shutdown
- **Startup:** `java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod`
- **Graceful Shutdown:** Send `SIGTERM` (`server.shutdown: graceful` allows in-flight requests to drain).

## 2. Health Checks
- **Liveness:** `GET /api/v1/health` → `200 OK` `{ "status": "UP", "service": "omnimemory-ai", "timestamp": "..." }`.

## 3. SQLite Backup & Restore
- **Hot Backup:**
  ```bash
  sqlite3 /data/omnimemory.db ".backup '/backups/omnimemory-$(date +%F).db'"
  ```
- **Restore:** Stop the service, replace `/data/omnimemory.db` (and delete any stale `-wal`/`-shm` files), then restart.

## 4. Incident Checks
- **`429 Too Many Requests`:** Inspect `RATE_LIMIT_RPM` or client polling frequency.
- **`401 Unauthorized`:** Check key revocation/expiration via `GET /api/v1/auth/keys`.
