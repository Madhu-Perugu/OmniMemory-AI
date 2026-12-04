# OmniMemory AI — Claude Desktop MCP Integration Guide

> **Status:** Server-side `/api/v1/mcp` Streamable HTTP endpoint is **runtime-verified**; live **Claude Desktop GUI** connection is **not yet tested** (Claude Desktop is not installed on this machine).  
> **Endpoint:** `http://localhost:8080/api/v1/mcp` (`STREAMABLE`, `SYNC`)

---

## 1. Verified Server Behavior

Inspected and runtime-verified against `mvn spring-boot:run`:
- **Transport & Endpoint:** Streamable HTTP (`spring.ai.mcp.server.protocol=STREAMABLE`, `type=SYNC`) mounted at `/api/v1/mcp`.
- **Authentication:** Protected by `ApiKeyAuthFilter`. Every request requires `X-API-Key: <API_KEY>` (or `Authorization: Bearer <API_KEY>`). Missing, invalid, expired, or revoked keys return `401 Unauthorized`.
- **Required HTTP Headers:**
  - `Content-Type: application/json`
  - `Accept: application/json, text/event-stream`
  - `X-API-Key: <YOUR_OMNIMEMORY_API_KEY>` (or `Authorization: Bearer <YOUR_OMNIMEMORY_API_KEY>`)
  - `Mcp-Session-Id: <SESSION_ID>` (returned by `initialize`, required on subsequent `tools/list` and `tools/call` requests)
- **Protocol Version:** Verified with `2025-03-26`.
- **Registered Tools (6):** `search_memories`, `save_memory`, `get_context`, `list_memories`, `update_memory`, `delete_memory`. None accept `userId` as a caller argument; identity is extracted per request from `McpTransportContext`.
- **Error Handling:** Auth/rate-limit errors return HTTP `401` / `429` (`ProblemDetail`); domain/ownership errors inside tool execution return JSON-RPC `CallToolResult` with `isError: true`.

---

## 2. Does Claude Desktop Support Our Streamable HTTP Auth Directly?

**No — not via `claude_desktop_config.json` alone.**

Claude Desktop's local `claude_desktop_config.json` natively spawns local `stdio` subprocesses (`command`, `args`, `env`) and does not natively configure arbitrary custom HTTP headers (like `X-API-Key`) for remote Streamable HTTP URLs in `claude_desktop_config.json`.

**Minimum Safe Alternative:** Use the official/community `mcp-remote` STDIO-to-Streamable-HTTP bridge via `npx`, passing the API key through `env` (never hardcoded in plain URLs or logs).

---

## 3. Prerequisites

1. **OmniMemory AI Backend:** Java 25 + Maven 3.9+ running locally (`mvn spring-boot:run`).
2. **Registered User & API Key:** Obtain an API key from `POST /api/v1/users` (or `POST /api/v1/auth/keys`).
3. **Node.js (LTS):** Required for `npx mcp-remote` when running Claude Desktop.
4. **Claude Desktop:** Installed on Windows (`%APPDATA%\Claude\claude_desktop_config.json`) or macOS (`~/Library/Application Support/Claude/claude_desktop_config.json`).

---

## 4. Startup & User Credential Setup (Synthetic Test Data)

1. Start OmniMemory AI:
   ```bash
   mvn spring-boot:run
   ```
2. Register a synthetic user to obtain an API key (save the returned `apiKey`; it is shown once):
   ```bash
   curl -X POST http://localhost:8080/api/v1/users \
     -H "Content-Type: application/json" \
     -d '{"username":"claude_dev","email":"claude_dev@example.com"}'
   ```

---

## 5. Claude Desktop Configuration (`claude_desktop_config.json`)

Edit `%APPDATA%\Claude\claude_desktop_config.json` (Windows) or `~/Library/Application Support/Claude/claude_desktop_config.json` (macOS):

```json
{
  "mcpServers": {
    "omnimemory-ai": {
      "command": "npx",
      "args": [
        "-y",
        "mcp-remote",
        "http://localhost:8080/api/v1/mcp",
        "--header",
        "X-API-Key: ${OMNIMEMORY_API_KEY}"
      ],
      "env": {
        "OMNIMEMORY_API_KEY": "<YOUR_OMNIMEMORY_API_KEY>"
      }
    }
  }
}
```

> **Security Notes:**
> - Replace `<YOUR_OMNIMEMORY_API_KEY>` with your user's API key; never commit `claude_desktop_config.json` to Git.
> - Keep `http://localhost:8080` bound locally. If exposing remotely, terminate TLS (HTTPS) in front of OmniMemory AI.
> - Fully quit and restart Claude Desktop after saving `claude_desktop_config.json`.

---

## 6. Reproducible Runtime Validation Steps

Before connecting Claude Desktop, verify the live server directly using `curl` (replace `$API_KEY` with your synthetic test key):

1. **Auth Rejection (`401`):**
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/mcp \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":1,"method":"tools/list"}'
   ```
2. **Initialize Session (capture `Mcp-Session-Id` response header):**
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/mcp \
     -H "X-API-Key: $API_KEY" \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"curl-check","version":"1.0.0"}}}'
   ```
3. **Discover Tools (`tools/list`):**
   ```bash
   curl -X POST http://localhost:8080/api/v1/mcp \
     -H "X-API-Key: $API_KEY" \
     -H "Mcp-Session-Id: $MCP_SESSION_ID" \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":2,"method":"tools/list"}'
   ```
4. **Exercise All 6 Tools (`tools/call`):**
   - `save_memory`: `{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"save_memory","arguments":{"scope":"GLOBAL","title":"Test","content":"Use Java 25","category":"FACT","importance":5}}}`
   - `search_memories`: `{"jsonrpc":"2.0","id":4,"method":"tools/call","params":{"name":"search_memories","arguments":{"query":"Java 25"}}}`
   - `list_memories`: `{"jsonrpc":"2.0","id":5,"method":"tools/call","params":{"name":"list_memories","arguments":{"page":0,"size":10}}}`
   - `get_context`: `{"jsonrpc":"2.0","id":6,"method":"tools/call","params":{"name":"get_context","arguments":{"query":"Java"}}}`
   - `update_memory`: `{"jsonrpc":"2.0","id":7,"method":"tools/call","params":{"name":"update_memory","arguments":{"memoryId":"<MEMORY_ID>","content":"Use Java 25 LTS"}}}`
   - `delete_memory`: `{"jsonrpc":"2.0","id":8,"method":"tools/call","params":{"name":"delete_memory","arguments":{"memoryId":"<UPDATED_MEMORY_ID>"}}}`
5. **User Isolation:** Initialize a second session with a second user's API key (`$API_KEY_B`) and invoke `delete_memory` on User A's `<MEMORY_ID>`; verify `isError: true` is returned.

---

## 7. Troubleshooting

| Symptom | Cause | Fix |
| :--- | :--- | :--- |
| `401 Unauthorized` | Missing, invalid, expired, or revoked `X-API-Key` | Verify `OMNIMEMORY_API_KEY` in `env` and ensure key is active (`GET /api/v1/auth/keys`). |
| `406 Not Acceptable` or `400` on `/api/v1/mcp` | Missing `Accept: application/json, text/event-stream` or missing `Mcp-Session-Id` | Ensure `initialize` is called first and `Mcp-Session-Id` is sent on subsequent calls. |
| `429 Too Many Requests` | Exceeded `omnimemory.rate-limit.requests-per-minute` (`60`) | Wait 60 seconds or adjust `omnimemory.rate-limit.requests-per-minute` in `application.yml`. |
| Claude Desktop does not show tools | Node.js not on PATH or Claude Desktop not restarted | Run `npx -v` in a terminal, verify `claude_desktop_config.json` JSON syntax, and fully quit/reopen Claude Desktop. |
