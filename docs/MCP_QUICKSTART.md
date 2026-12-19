# MCP Quickstart Guide

## 1. What is MCP and Why OmniMemory AI Provides It

The **Model Context Protocol (MCP)** lets AI coding assistants and desktop clients discover and invoke external tools over a standard JSON-RPC interface. OmniMemory AI exposes an MCP Streamable HTTP server so compatible AI clients can save and retrieve persistent memories without custom REST glue code.

- **Endpoint:** `POST http://localhost:8080/api/v1/mcp` (`application.yml`: `spring.ai.mcp.server.protocol: STREAMABLE`, `type: SYNC`)
- **Authentication:** `X-API-Key: <YOUR_API_KEY>` (or `Authorization: Bearer <YOUR_API_KEY>`)
- **Required HTTP Accept Header:** `Accept: application/json, text/event-stream`

> **Verification Status:** Protocol initialization, `tools/list`, all six `tools/call` executions, `401` auth rejection, `429` rate limiting, cross-user isolation, and restart persistence are **verified** against the running server. Live **Cursor** and **Claude Desktop** GUI connections are **NOT YET VERIFIED** (neither client is installed in the release build environment).

---

## 2. Configure Cursor (GUI Integration: NOT YET VERIFIED)

Add to `.cursor/mcp.json` (project-level, ignored by `.gitignore`) or `~/.cursor/mcp.json` (global):

```json
{
  "mcpServers": {
    "omnimemory-ai": {
      "url": "http://localhost:8080/api/v1/mcp",
      "headers": {
        "X-API-Key": "<YOUR_OMNIMEMORY_API_KEY>"
      }
    }
  }
}
```

Reload Cursor's MCP settings (or restart Cursor), confirm `omnimemory-ai` shows as connected with 6 tools, and test saving and searching a memory.

---

## 3. Configure Claude Desktop (GUI Integration: NOT YET VERIFIED)

Claude Desktop spawns local STDIO MCP processes and does not natively attach custom `X-API-Key` headers to Streamable HTTP URLs. Use `npx -y mcp-remote` (requires Node.js) as a local STDIO-to-Streamable-HTTP bridge in `%APPDATA%\Claude\claude_desktop_config.json` (Windows) or `~/Library/Application Support/Claude/claude_desktop_config.json` (macOS):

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

Completely quit and restart Claude Desktop, then check the MCP tools indicator for the 6 OmniMemory tools. See [integrations/CLAUDE.md](integrations/CLAUDE.md) and [CLAUDE_DESKTOP_INTEGRATION.md](CLAUDE_DESKTOP_INTEGRATION.md) for additional details.

---

## 4. Implemented MCP Tools (`OmniMemoryMcpTools`)

User identity is resolved from `McpTransportContext`—**no tool accepts a `userId` argument**.

| Tool | Required Args | Optional Args | Behavior |
| :--- | :--- | :--- | :--- |
| `save_memory` | `content`, `scope` (`GLOBAL`\|`PROJECT`\|`SESSION`) | `title`, `category` (default `FACT`), `projectId`, `sessionId`, `importance` (`1..5`), `confidence` (`0.0..1.0`), `tags`, `expiresAt` (ISO-8601), `sourceConversationId`, `sourceMessageId` | Saves memory with SHA-256 `contentHash` deduplication and same-title versioning |
| `search_memories` | *(none)* | `query`, `scope`, `projectId`, `sessionId`, `category`, `limit` (`1..100`, default `20`) | Searches active, non-expired memories |
| `get_context` | *(none)* | `query`, `projectId`, `sessionId`, `memoryLimit` (default `20`), `messageLimit` (default `10`), `maxChars` (default `8000`) | Returns ranked memories (`SESSION > PROJECT > GLOBAL`), recent messages, and `formattedContext` |
| `list_memories` | *(none)* | `scope`, `projectId`, `sessionId`, `active` (default `true`), `page` (default `0`), `size` (`1..100`, default `20`) | Lists user-owned memories with overflow-safe pagination |
| `update_memory` | `memoryId` | `title`, `content`, `category`, `tags`, `importance`, `confidence`, `expiresAt`, `active` | Updates owned memory (creates new version if `title` or `content` changes) |
| `delete_memory` | `memoryId` | *(none)* | Soft-deactivates owned memory (`active = false`) |
| `list_projects` | *(none)* | `archived` | Lists owned projects so agents can discover `projectId` values |
| `create_project` | `name` | `description` | Creates a new project owned by the authenticated user |
| `list_sessions` | *(none)* | `projectId`, `status` (`ACTIVE`\|`CLOSED`) | Lists owned sessions so agents can discover `sessionId` values |
| `create_session` | `clientPlatform` | `projectId` | Starts a new user-owned session, optionally linked to a project |
| `close_session` | `sessionId` | *(none)* | Closes an active user-owned session |
| `get_memory_history` | `memoryId` | *(none)* | Returns chronological version lineage (oldest → newest) |

---

## 5. Verify Protocol Directly (cURL / PowerShell)

1. **Initialize session:**
   ```bash
   curl -i -X POST http://localhost:8080/api/v1/mcp \
     -H "X-API-Key: <YOUR_API_KEY>" \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":1,"method":"initialize","params":{"protocolVersion":"2025-03-26","capabilities":{},"clientInfo":{"name":"curl-check","version":"1.0"}}}'
   ```
   Copy the returned `Mcp-Session-Id` response header.
2. **Save a memory (`tools/call`):**
   ```bash
   curl -X POST http://localhost:8080/api/v1/mcp \
     -H "X-API-Key: <YOUR_API_KEY>" \
     -H "Mcp-Session-Id: <SESSION_ID>" \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":2,"method":"tools/call","params":{"name":"save_memory","arguments":{"scope":"GLOBAL","category":"PREFERENCE","title":"Code style","content":"Prefer concise Java 25 examples."}}}'
   ```
3. **Search memories (`tools/call`):**
   ```bash
   curl -X POST http://localhost:8080/api/v1/mcp \
     -H "X-API-Key: <YOUR_API_KEY>" \
     -H "Mcp-Session-Id: <SESSION_ID>" \
     -H "Content-Type: application/json" \
     -H "Accept: application/json, text/event-stream" \
     -d '{"jsonrpc":"2.0","id":3,"method":"tools/call","params":{"name":"search_memories","arguments":{"query":"Java 25"}}}'
   ```
