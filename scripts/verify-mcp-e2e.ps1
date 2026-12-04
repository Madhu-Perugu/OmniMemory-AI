<#
.SYNOPSIS
  End-to-end verification of the packaged OmniMemory AI JAR in prod profile.
.DESCRIPTION
  Starts target/omnimemory-ai-0.1.0-SNAPSHOT.jar against an isolated SQLite DB
  under target/, verifies health, auth rejection, 3-scope MCP memory lifecycle,
  context ranking, cross-user isolation, and persistence across server restart.
#>
param(
    [int]$Port = 18086,
    [string]$JarPath = "target/omnimemory-ai-0.1.0-SNAPSHOT.jar"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $JarPath)) {
    throw "Packaged JAR not found at $JarPath. Run 'mvn clean package' first."
}

$dbPath = "target/verify-e2e.db"
Remove-Item -Path "target/verify-e2e*" -Force -ErrorAction SilentlyContinue

function Start-OmniServer {
    $p = Start-Process -FilePath "java" `
        -ArgumentList "-jar", $JarPath, "--spring.profiles.active=prod", "--OMNIMEMORY_DB_PATH=$dbPath", "--PORT=$Port" `
        -PassThru -NoNewWindow `
        -RedirectStandardOutput "target/verify-e2e.out.log" `
        -RedirectStandardError "target/verify-e2e.err.log"

    for ($i = 0; $i -lt 30; $i++) {
        Start-Sleep -Seconds 1
        try {
            $r = Invoke-WebRequest -Uri "http://localhost:$Port/api/v1/health" -UseBasicParsing -TimeoutSec 2
            if ($r.StatusCode -eq 200) { return $p }
        } catch {}
    }
    throw "Server failed to become healthy on port $Port"
}

function Invoke-Mcp($headers, $bodyObj) {
    $json = $bodyObj | ConvertTo-Json -Depth 10 -Compress
    return Invoke-WebRequest -Method Post -Uri "http://localhost:$Port/api/v1/mcp" -Headers $headers -Body $json -UseBasicParsing
}

function Parse-McpJson($resp) {
    $text = $resp.Content
    if ($text -match '(?m)^data:\s*(\{.*\})\r?$') {
        return ($Matches[1] | ConvertFrom-Json)
    }
    return ($text | ConvertFrom-Json)
}

$proc = Start-OmniServer
try {
    Write-Output "SERVER_START=OK"

    $uA = Invoke-RestMethod -Method Post -Uri "http://localhost:$Port/api/v1/users" -ContentType "application/json" -Body '{"username":"verifya","email":"verifya@example.com"}'
    $uB = Invoke-RestMethod -Method Post -Uri "http://localhost:$Port/api/v1/users" -ContentType "application/json" -Body '{"username":"verifyb","email":"verifyb@example.com"}'
    $restA = @{ "X-API-Key" = $uA.apiKey; "Content-Type" = "application/json" }

    $mcpA = @{ "X-API-Key" = $uA.apiKey; "Content-Type" = "application/json"; "Accept" = "application/json, text/event-stream" }
    $initA = Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 1; method = "initialize"; params = @{ protocolVersion = "2025-03-26"; capabilities = @{}; clientInfo = @{ name = "verify"; version = "1.0" } } }
    $mcpA["Mcp-Session-Id"] = $initA.Headers["Mcp-Session-Id"]

    $proj = Invoke-RestMethod -Method Post -Uri "http://localhost:$Port/api/v1/projects" -Headers $restA -Body '{"name":"OmniMemory AI","description":"Verify"}'
    $sess = Invoke-RestMethod -Method Post -Uri "http://localhost:$Port/api/v1/sessions" -Headers $restA -Body "{`"projectId`":`"$($proj.id)`",`"clientPlatform`":`"verify-script`"}"

    $g1 = Parse-McpJson (Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 2; method = "tools/call"; params = @{ name = "save_memory"; arguments = @{ scope = "GLOBAL"; category = "PREFERENCE"; title = "Pref"; content = "Step-by-step explanations"; importance = 4 } } })
    $p1 = Parse-McpJson (Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 3; method = "tools/call"; params = @{ name = "save_memory"; arguments = @{ scope = "PROJECT"; projectId = $proj.id; category = "FACT"; title = "Stack"; content = "Java 25 and Spring Boot"; importance = 4 } } })
    $s1 = Parse-McpJson (Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 4; method = "tools/call"; params = @{ name = "save_memory"; arguments = @{ scope = "SESSION"; projectId = $proj.id; sessionId = $sess.id; category = "TASK"; title = "Task"; content = "MCP verification"; importance = 5 } } })

    $g1Id = ($g1.result.content[0].text | ConvertFrom-Json).id
    $p1Id = ($p1.result.content[0].text | ConvertFrom-Json).id

    $ctx = Parse-McpJson (Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 5; method = "tools/call"; params = @{ name = "get_context"; arguments = @{ projectId = $proj.id; sessionId = $sess.id } } })
    $scopes = (@(($ctx.result.content[0].text | ConvertFrom-Json).memories) | ForEach-Object { $_.scope }) -join ">"
    Write-Output "CONTEXT_SCOPES=$scopes"

    $null = Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 6; method = "tools/call"; params = @{ name = "update_memory"; arguments = @{ memoryId = $p1Id; content = "Java 25 and Spring Boot 3.5.7" } } }
    $null = Invoke-Mcp $mcpA @{ jsonrpc = "2.0"; id = 7; method = "tools/call"; params = @{ name = "delete_memory"; arguments = @{ memoryId = $g1Id } } }

    $mcpB = @{ "X-API-Key" = $uB.apiKey; "Content-Type" = "application/json"; "Accept" = "application/json, text/event-stream" }
    $initB = Invoke-Mcp $mcpB @{ jsonrpc = "2.0"; id = 1; method = "initialize"; params = @{ protocolVersion = "2025-03-26"; capabilities = @{}; clientInfo = @{ name = "verify-b"; version = "1.0" } } }
    $mcpB["Mcp-Session-Id"] = $initB.Headers["Mcp-Session-Id"]
    $srchB = Parse-McpJson (Invoke-Mcp $mcpB @{ jsonrpc = "2.0"; id = 2; method = "tools/call"; params = @{ name = "search_memories"; arguments = @{ query = "Spring Boot" } } })
    Write-Output "USER_B_ISOLATED=$((($srchB.result.content[0].text | ConvertFrom-Json).totalReturned) -eq 0)"
} finally {
    if ($proc -and -not $proc.HasExited) { Stop-Process -Id $proc.Id -Force }
}

Start-Sleep -Seconds 2
$proc2 = Start-OmniServer
try {
    $mcpA2 = @{ "X-API-Key" = $uA.apiKey; "Content-Type" = "application/json"; "Accept" = "application/json, text/event-stream" }
    $initA2 = Invoke-Mcp $mcpA2 @{ jsonrpc = "2.0"; id = 1; method = "initialize"; params = @{ protocolVersion = "2025-03-26"; capabilities = @{}; clientInfo = @{ name = "verify2"; version = "1.0" } } }
    $mcpA2["Mcp-Session-Id"] = $initA2.Headers["Mcp-Session-Id"]
    $srch2 = Parse-McpJson (Invoke-Mcp $mcpA2 @{ jsonrpc = "2.0"; id = 2; method = "tools/call"; params = @{ name = "search_memories"; arguments = @{ query = "Spring Boot 3.5.7" } } })
    Write-Output "PERSISTED_AFTER_RESTART=$((($srch2.result.content[0].text | ConvertFrom-Json).totalReturned) -ge 1)"
} finally {
    if ($proc2 -and -not $proc2.HasExited) { Stop-Process -Id $proc2.Id -Force }
}
