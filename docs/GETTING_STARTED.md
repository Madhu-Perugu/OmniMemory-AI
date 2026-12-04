# Getting Started Guide

This guide walks through the complete first-time REST API workflow using verified endpoints and DTOs. Replace `<YOUR_API_KEY>`, `<PROJECT_ID>`, and `<SESSION_ID>` with the values returned by your server.

> **Security Note:** Never commit real API keys into Git or shell history files.

---

## 1. Register a User and Obtain an API Key

`POST /api/v1/users` is open for initial registration and returns your **one-time plaintext `apiKey`** (only its SHA-256 hash is stored in SQLite).

- **cURL:**
  ```bash
  curl -X POST http://localhost:8080/api/v1/users \
    -H "Content-Type: application/json" \
    -d '{"username":"devuser","email":"devuser@example.com"}'
  ```
- **Windows PowerShell:**
  ```powershell
  $user = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/users" `
    -ContentType "application/json" `
    -Body '{"username":"devuser","email":"devuser@example.com"}'
  $apiKey = $user.apiKey
  ```
- **Expected Response (`201 Created`):**
  ```json
  {
    "id": "...",
    "username": "devuser",
    "email": "devuser@example.com",
    "apiKey": "omni_...",
    "createdAt": "..."
  }
  ```

Store `apiKey` in an environment variable or password manager immediately—it cannot be retrieved again. You can also manage additional keys, rotate, or revoke keys via `/api/v1/auth/keys` (see [API_REFERENCE.md](API_REFERENCE.md)).

---

## 2. Create a Project

All endpoints other than `GET /api/v1/health` and `POST /api/v1/users` require `X-API-Key: <YOUR_API_KEY>` (or `Authorization: Bearer <YOUR_API_KEY>`).

- **cURL:**
  ```bash
  curl -X POST http://localhost:8080/api/v1/projects \
    -H "X-API-Key: <YOUR_API_KEY>" \
    -H "Content-Type: application/json" \
    -d '{"name":"my-app","description":"Backend service"}'
  ```
- **PowerShell:**
  ```powershell
  $headers = @{ "X-API-Key" = $apiKey; "Content-Type" = "application/json" }
  $project = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/projects" `
    -Headers $headers -Body '{"name":"my-app","description":"Backend service"}'
  $projectId = $project.id
  ```
- **Expected Response (`201 Created`):** JSON object containing `id`, `name`, `description`, `archived`, `createdAt`, `updatedAt`.

---

## 3. Create a Session

- **cURL:**
  ```bash
  curl -X POST http://localhost:8080/api/v1/sessions \
    -H "X-API-Key: <YOUR_API_KEY>" \
    -H "Content-Type: application/json" \
    -d '{"projectId":"<PROJECT_ID>","clientPlatform":"cursor"}'
  ```
- **PowerShell:**
  ```powershell
  $session = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/sessions" `
    -Headers $headers -Body "{`"projectId`":`"$projectId`",`"clientPlatform`":`"cursor`"}"
  $sessionId = $session.id
  ```
- **Expected Response (`201 Created`):** JSON object containing `id`, `projectId`, `clientPlatform`, `status`, `startedAt`.

---

## 4. Save a Memory

Valid `scope` values: `GLOBAL`, `PROJECT` (requires `projectId`), `SESSION` (requires `sessionId`).  
Valid `category` values: `PREFERENCE`, `DECISION`, `FACT`, `TASK`.

- **cURL:**
  ```bash
  curl -X POST http://localhost:8080/api/v1/memories \
    -H "X-API-Key: <YOUR_API_KEY>" \
    -H "Content-Type: application/json" \
    -d '{
      "scope": "PROJECT",
      "projectId": "<PROJECT_ID>",
      "category": "DECISION",
      "title": "Database choice",
      "content": "Use SQLite in WAL mode with Hikari pool size 1.",
      "importance": 4
    }'
  ```
- **PowerShell:**
  ```powershell
  $memory = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/api/v1/memories" `
    -Headers $headers `
    -Body "{`"scope`":`"PROJECT`",`"projectId`":`"$projectId`",`"category`":`"DECISION`",`"title`":`"Database choice`",`"content`":`"Use SQLite in WAL mode with Hikari pool size 1.`",`"importance`":4}"
  ```
- **Expected Response (`201 Created`):** `MemoryResponse` JSON with `id`, `scope`, `projectId`, `category`, `title`, `content`, `importance`, `confidence`, `active`, `createdAt`, `updatedAt`.

---

## 5. Search Memories

- **cURL:**
  ```bash
  curl "http://localhost:8080/api/v1/memories?query=SQLite&active=true" \
    -H "X-API-Key: <YOUR_API_KEY>"
  ```
- **PowerShell:**
  ```powershell
  Invoke-RestMethod -Method Get -Uri "http://localhost:8080/api/v1/memories?query=SQLite&active=true" -Headers $headers
  ```
- **Expected Response (`200 OK`):** JSON array of matching `MemoryResponse` objects.

---

## 6. Retrieve Assembled Context

`GET /api/v1/context` assembles ranked active memories and recent conversation messages within `maxChars` (default `8000`).

- **cURL:**
  ```bash
  curl "http://localhost:8080/api/v1/context?projectId=<PROJECT_ID>&sessionId=<SESSION_ID>&query=SQLite" \
    -H "X-API-Key: <YOUR_API_KEY>"
  ```
- **PowerShell:**
  ```powershell
  Invoke-RestMethod -Method Get `
    -Uri "http://localhost:8080/api/v1/context?projectId=$projectId&sessionId=$sessionId&query=SQLite" `
    -Headers $headers
  ```
- **Expected Response (`200 OK`):** `ContextResponse` JSON containing `memories`, `recentMessages`, `scopesIncluded`, `metadata` (`memoryCount`, `messageCount`, `charactersUsed`, `budgetChars`), and `formattedContext`.

---

## 7. How Scope Precedence & User Isolation Work

- **Scope Precedence:** When assembling context, `KeywordSqlMemoryRetriever` ranks `SESSION` memories ahead of `PROJECT` memories, and `PROJECT` ahead of `GLOBAL`, combined with `importance`, `confidence`, recency, and keyword match. Expired, inactive, superseded, and duplicate memories are excluded.
- **User Isolation:** Every query and mutation filters by the authenticated `UserPrincipal` derived from your API key. Another user's API key cannot search, read, update, or deactivate your projects, sessions, conversations, or memories.
