# MCP Client Compatibility Matrix

| Client / Method | Transport | Auth Mechanism | Verification Status | Notes |
| :--- | :--- | :--- | :--- | :--- |
| **Spring AI / `MockMvc` MCP Client (`McpServerIntegrationTest`)** | Streamable HTTP (`/api/v1/mcp`) | `X-API-Key` + `Mcp-Session-Id` | **COMPLETE AND VERIFIED** | Verified `initialize`, `tools/list`, all 6 `tools/call`, `401`, concurrent isolation |
| **Direct HTTP / `curl` (`mvn spring-boot:run`)** | Streamable HTTP (`/api/v1/mcp`) | `X-API-Key` + `Mcp-Session-Id` | **COMPLETE AND VERIFIED** | Verified live against `target/mcp-runtime-check.db` (protocol `2025-03-26`) |
| **Claude Desktop** | STDIO → `npx mcp-remote` → Streamable HTTP | `OMNIMEMORY_API_KEY` env → `X-API-Key` | **NOT TESTED** | Claude Desktop not installed in local environment |
| **Claude Code** | Streamable HTTP / `mcp-remote` | `X-API-Key` | **NOT TESTED** | Not installed/tested in local environment |
| **Cursor** | Streamable HTTP (`/api/v1/mcp`) | `headers.X-API-Key` | **NOT TESTED** | Cursor not installed in local environment |
| **Direct STDIO (`mcp-stdio` profile)** | STDIO | `OMNIMEMORY_API_KEY` env | **NOT IMPLEMENTED** | Deferred to Phase 4 in `docs/MCP_SERVER_ARCHITECTURE.md` |
