# Cursor MCP Integration

> **Verification Status:** Server `/api/v1/mcp` Streamable HTTP endpoint is **runtime-verified**; live **Cursor IDE GUI connection is NOT YET TESTED** (Cursor is not installed in this environment).

---

## 1. Transport & Authentication
- Cursor supports remote/local Streamable HTTP MCP servers with custom HTTP headers in `.cursor/mcp.json` (project-level) or `~/.cursor/mcp.json` (global).

## 2. Proposed Configuration (`.cursor/mcp.json`)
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

> **Security Note:** Never commit `.cursor/mcp.json` with a real API key into Git. Use a project `.gitignore` entry or per-developer `~/.cursor/mcp.json`.
