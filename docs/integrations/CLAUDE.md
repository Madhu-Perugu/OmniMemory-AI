# Claude Desktop & Claude Code Integration

> **Verification Status:** Server `/api/v1/mcp` Streamable HTTP endpoint is **runtime-verified** (`mvn spring-boot:run`, protocol `2025-03-26`); live **Claude Desktop / Claude Code GUI connection is NOT YET TESTED** (neither client is installed in this environment).

---

## 1. Transport & Authentication Support
- OmniMemory AI exposes Streamable HTTP at `http://localhost:8080/api/v1/mcp` requiring `X-API-Key: <API_KEY>` (or `Authorization: Bearer <API_KEY>`).
- **Claude Desktop (`claude_desktop_config.json`):** Natively spawns local `stdio` subprocesses (`command`, `args`, `env`) and does not natively pass custom `X-API-Key` headers for Streamable HTTP URLs. Use `npx -y mcp-remote` as a local STDIO-to-Streamable-HTTP bridge.
- **Claude Code:** Supports HTTP MCP servers or `mcp-remote` bridge with custom headers (untested locally).

## 2. Claude Desktop Configuration (`claude_desktop_config.json`)
- **Windows:** `%APPDATA%\Claude\claude_desktop_config.json`
- **macOS:** `~/Library/Application Support/Claude/claude_desktop_config.json`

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

## 3. Connection & Troubleshooting
- See [docs/CLAUDE_DESKTOP_INTEGRATION.md](../CLAUDE_DESKTOP_INTEGRATION.md) for full prerequisites, reproducible `curl` validation steps, and troubleshooting.
