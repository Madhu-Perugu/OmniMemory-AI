# OmniMemory AI — Database Architecture & Operations (SQLite)

---

## 1. Configuration & Concurrency Model
- **Engine:** SQLite (`sqlite-jdbc:3.49.1.0`) via Spring Data JPA / Hibernate `6.6.33.Final` (`SQLiteDialect`).
- **Pragmas (`hikari.connection-init-sql`):**
  - `PRAGMA journal_mode=WAL;` — Concurrent readers with single writer.
  - `PRAGMA busy_timeout=5000;` — Waits up to 5s on transient locks.
  - `PRAGMA foreign_keys=ON;` — Enforces relational integrity at SQLite level.
- **Pool Sizing (`hikari.maximum-pool-size: 1`):** Serializes JDBC connections in Java to prevent `SQLITE_BUSY` during concurrent read-to-write lock upgrades (verified under 4-thread concurrent MCP integration tests).
- **`open-in-view: false`:** Prevents lazy-loading outside `@Transactional` service boundaries.

## 2. Tables & Indexes
- `users`: unique `username`, unique `email`.
- `api_keys`: unique `idx_api_keys_key_hash`, `idx_api_keys_user_id`.
- `projects`: `idx_projects_user_id`.
- `sessions`: `idx_sessions_user_id`, `idx_sessions_project_id`.
- `conversations`: `idx_conversations_user_id`, `idx_conversations_project_id`, `idx_conversations_session_id`.
- `messages`: `idx_messages_conv_seq (conversation_id, sequence_number)`.
- `memories`: `idx_memories_user_active (user_id, active)`, `idx_memories_project_id`, `idx_memories_session_id`.

## 3. Schema Evolution Strategy
- Production uses `spring.jpa.hibernate.ddl-auto: update` (never `create-drop`), preserving existing user data across restarts (verified in `docs/RUNTIME_VERIFICATION_REPORT.md`).
- Flyway is intentionally deferred for the MVP to avoid SQLite `ALTER TABLE` friction on existing local databases.

## 4. Backup & Restore Procedures
- **Online Hot Backup (WAL-safe):**
  ```bash
  sqlite3 /data/omnimemory.db ".backup '/backups/omnimemory-$(date +%F).db'"
  ```
- **Restore:** Stop the application, replace `omnimemory.db` (and remove stale `-wal` / `-shm` files), then restart.
