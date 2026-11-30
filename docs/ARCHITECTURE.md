# OmniMemory AI — MVP Architecture Document

> **Status:** Proposed Baseline (Task 2)  
> **Architecture Style:** Modular Monolith (Backend-First)  
> **Primary Interface:** Versioned REST API (`/api/v1`)

---

## 1. Project Overview

**OmniMemory AI** is a centralized memory and conversation management backend designed to work across multiple AI platforms (such as ChatGPT, Gemini, Claude) and AI coding agents.

Today, users repeatedly re-explain their project background, architectural decisions, preferences, and ongoing work whenever they switch AI tools or start new chat sessions. OmniMemory AI solves this by providing a single, persistent, user-owned backend that stores structured conversations, sessions, project context, and reusable memories—exposing them through clean APIs so any AI client or agent can store and retrieve relevant context on demand.

This document defines the **Minimum Viable Product (MVP)** architecture: simple to build, easy to test, strictly isolated per user, and structured so future integrations (including MCP) can be added without rewriting core business logic.

---

## 2. Functional Requirements

### MVP Scope (Phase 1)
1. **User Management & Authentication**
   - Register/manage user accounts and issue API credentials (API keys or bearer tokens) for programmatic access by AI clients and agents.
2. **Project Management**
   - Create, list, update, and archive projects (`Project`) to group related conversations, sessions, and memories.
3. **Session Management**
   - Start, inspect, and close working sessions (`Session`) tied to a user and optionally scoped to a project and client/platform (e.g., `claude-code`, `chatgpt`, `gemini`, `cursor`).
4. **Conversation & Message Logging**
   - Create conversations (`Conversation`) and append ordered messages (`Message`) with role (`USER`, `ASSISTANT`, `SYSTEM`, `TOOL`), content, timestamps, and optional metadata.
5. **Memory Management**
   - Create, read, update, deactivate/delete, and search persistent memories (`Memory`).
   - Support **project-level** memories (shared across all sessions in a project), **session-level** memories (ephemeral or scoped to a single session), and **global/user-level** memories (personal preferences across all projects).
6. **Context Retrieval**
   - Retrieve assembled context for a given user, project, and/or session (e.g., active memories + recent conversation messages) via a dedicated REST endpoint.

### Out of Scope for MVP
- Vector databases, embedding pipelines, or semantic similarity search (keyword/tag/recency filtering via SQLite is used first).
- Microservices or distributed message brokers.
- Live MCP server implementation (architecture must only keep a clean seam for it).
- Frontend UI.

---

## 3. Non-Functional Requirements

1. **Modularity & Maintainability:** Clear separation between REST controllers, application services, domain models, and persistence repositories within a modular monolith.
2. **Data Isolation & Security:** Every query and mutation must enforce user ownership (`userId`). No user can read or modify another user's projects, sessions, conversations, or memories.
3. **Reliability & Persistence:** Durable local/embedded storage via SQLite with transactional integrity around multi-step writes.
4. **Testability:** Core business logic must be unit-testable with JUnit 5 and Mockito without requiring a running web server, complemented by slice/integration tests.
5. **Extensibility:** External AI platform integrations and future MCP adapters must depend on internal service interfaces (ports), not vice versa.
6. **Simplicity:** Minimal operational footprint—single executable Spring Boot JAR and a single SQLite database file.

---

## 4. Technology Stack and Justification

| Technology | Role | Justification |
| :--- | :--- | :--- |
| **Java 25** | Language & Runtime | Modern LTS runtime already installed in the development environment; provides records, pattern matching, sealed types, and virtual threads. |
| **Spring Boot** | Application Framework | Industry-standard Java backend framework offering dependency injection, Spring MVC, validation, security, configuration management, and testing support out of the box. |
| **Maven** | Build & Dependency Tool | Standard, declarative build lifecycle (`pom.xml`) with strong Spring Boot plugin support; Apache Maven 3.9.9 is already available locally. |
| **SQLite** | Embedded Relational Database | Zero-infrastructure, file-based SQL database ideal for a backend-first MVP and local/single-node deployment; avoids external DB setup overhead. |
| **Spring Data JPA** | ORM & Data Access | Reduces boilerplate CRUD and query code via repository interfaces while keeping schema and entity relationships explicit. *(Note: Requires `sqlite-jdbc` and `hibernate-community-dialects` for Hibernate/SQLite compatibility, plus careful handling of SQLite's single-writer concurrency.)* |
| **REST APIs (Spring Web)** | Primary Communication | Universal HTTP/JSON interface consumable by any AI agent, CLI tool, browser extension, or backend service. |
| **JUnit 5** | Testing Framework | Standard modern Java test runner with parameterized tests, nested suites, and lifecycle hooks. |
| **Mockito** | Mocking Framework | Enables fast, isolated unit tests for service-layer business rules without touching the database. |
| **Git & GitHub** | Version Control | Clean branching, code review, and milestone tracking. |

---

## 5. High-Level Architecture

OmniMemory AI follows a **Modular Monolith** architecture organized into cohesive domain modules inside a single Spring Boot application.

```mermaid
flowchart TD
    Clients["AI Clients & Agents (ChatGPT / Gemini / Claude / Coding Agents / Future MCP)"]
    REST["REST API Layer (Controllers, DTOs, Validation, Auth Filter)"]
    
    subgraph App["OmniMemory AI Modular Monolith"]
        direction TB
        UserMod["User & Auth Module"]
        ProjectMod["Project Module"]
        SessionMod["Session Module"]
        ConvMod["Conversation & Message Module"]
        MemMod["Memory & Context Module"]
        Common["Shared Kernel (Exceptions, Auditing, Pagination)"]
    end

    JPA["Spring Data JPA / Hibernate"]
    DB[("SQLite Database")]

    Clients -->|"HTTPS / JSON + API Key"| REST
    REST --> UserMod
    REST --> ProjectMod
    REST --> SessionMod
    REST --> ConvMod
    REST --> MemMod

    UserMod --> JPA
    ProjectMod --> JPA
    SessionMod --> JPA
    ConvMod --> JPA
    MemMod --> JPA
    JPA --> DB
```

### Key Architectural Principles
- **Controllers are thin:** They handle HTTP mapping, input validation, authenticated user resolution, and DTO conversion—never business logic or direct repository calls.
- **Services own business rules & transactions:** Each module exposes a service API (`@Service`) that enforces ownership checks and invariants.
- **No cross-module entity leakage over HTTP:** Controllers accept and return dedicated request/response DTOs (Java `record`s), never JPA entities.

---

## 6. Module Responsibilities

| Module | Responsibility |
| :--- | :--- |
| **`user` / `auth`** | Manages `User` accounts, API key hashing/verification, and resolving the currently authenticated `UserPrincipal` for every request. |
| **`project`** | Manages `Project` lifecycle (create, rename, archive, lookup) and enforces project ownership per user. |
| **`session`** | Tracks active and closed `Session` instances, linking a user, optional project, and source AI platform/agent metadata. |
| **`conversation`** | Manages `Conversation` threads and ordered `Message` entries, including message pagination and association with sessions/projects. |
| **`memory`** | Manages `Memory` records (user-level, project-level, session-level), keyword/tag/scope filtering, and **context assembly** (combining relevant memories + recent messages into a compact payload for AI tools). |
| **`common`** | Shared base entity fields (`createdAt`, `updatedAt`), global exception handling (`@RestControllerAdvice` returning RFC 7807 `ProblemDetail`), pagination helpers, and common value types. |

---

## 7. Initial Database Entities and Relationships

### Entity Responsibilities & Relationship Rationale

Before finalizing the schema, here is how the six core entities relate and why each exists:

1. **`User`**
   - **Responsibility:** Represents the owner of all data in the system. Stores identity (`id`, `username`, `email`) and hashed API credential (`apiKeyHash`) or auth metadata.
   - **Relationships:** One `User` owns many `Project`s, `Session`s, `Conversation`s, and `Memory` entries.

2. **`Project`**
   - **Responsibility:** Represents a logical workspace or codebase (e.g., `"OmniMemory-AI"`, `"Personal Tax"`). Allows context to stay cleanly separated between different endeavors.
   - **Relationships:** Belongs to one `User` (`user_id`). Can have many `Session`s, `Conversation`s, and project-scoped `Memory` entries.

3. **`Session`**
   - **Responsibility:** Represents a single working interaction window with an AI platform or coding agent (e.g., a 2-hour coding session in Claude or a ChatGPT thread). Tracks `clientPlatform` (e.g., `CHATGPT`, `GEMINI`, `CLAUDE`, `AGENT`), `status` (`ACTIVE`, `CLOSED`), `startedAt`, and `endedAt`.
   - **Relationships:** Belongs to one `User` (`user_id`). Optionally belongs to one `Project` (`project_id`, nullable for general non-project chats). Can host one or more `Conversation`s and session-scoped `Memory` entries.

4. **`Conversation`**
   - **Responsibility:** Represents an ordered dialogue thread (`title`, `externalThreadId` for mapping back to a platform's native chat ID if available).
   - **Relationships:** Belongs to one `User` (`user_id`), optionally linked to a `Project` (`project_id`) and/or a `Session` (`session_id`). Contains many `Message`s.

5. **`Message`**
   - **Responsibility:** Represents an individual turn inside a conversation (`role`: `USER` | `ASSISTANT` | `SYSTEM` | `TOOL`, `content`, `sequenceNumber`, `tokenCount` optional, `createdAt`).
   - **Relationships:** Belongs to one `Conversation` (`conversation_id`). Ordered strictly by `sequenceNumber` (and `createdAt`).

6. **`Memory`**
   - **Responsibility:** Represents distilled, reusable knowledge (facts, decisions, user preferences, constraints, summaries) that outlives a single prompt.
   - **Scoping:** Uses a `scope` enum (`GLOBAL`, `PROJECT`, `SESSION`):
     - `GLOBAL`: `user_id` set; `project_id` and `session_id` null.
     - `PROJECT`: `user_id` and `project_id` set; `session_id` null.
     - `SESSION`: `user_id` and `session_id` set (`project_id` optional/inherited).
   - **Attributes:** `key`/`title`, `content`, `category` (e.g., `PREFERENCE`, `DECISION`, `FACT`, `TASK`), `tags`, `importance` (1–5), `active` (soft-delete/archival flag), `sourceConversationId` (optional provenance).

### Entity-Relationship Diagram

```mermaid
erDiagram
    USER ||--o{ PROJECT : owns
    USER ||--o{ SESSION : starts
    USER ||--o{ CONVERSATION : owns
    USER ||--o{ MEMORY : owns

    PROJECT ||--o{ SESSION : scopes
    PROJECT ||--o{ CONVERSATION : groups
    PROJECT ||--o{ MEMORY : stores

    SESSION ||--o{ CONVERSATION : contains
    SESSION ||--o{ MEMORY : scopes

    CONVERSATION ||--o{ MESSAGE : has
    CONVERSATION ||--o{ MEMORY : "optionally_sources"

    USER {
        string id PK
        string username
        string email
        string apiKeyHash
        timestamp createdAt
    }
    PROJECT {
        string id PK
        string userId FK
        string name
        string description
        boolean archived
        timestamp createdAt
    }
    SESSION {
        string id PK
        string userId FK
        string projectId FK
        string clientPlatform
        string status
        timestamp startedAt
        timestamp endedAt
    }
    CONVERSATION {
        string id PK
        string userId FK
        string projectId FK
        string sessionId FK
        string title
        string externalThreadId
        timestamp createdAt
    }
    MESSAGE {
        string id PK
        string conversationId FK
        string role
        text content
        int sequenceNumber
        timestamp createdAt
    }
    MEMORY {
        string id PK
        string userId FK
        string projectId FK
        string sessionId FK
        string sourceConversationId FK
        string scope
        string category
        string title
        text content
        string tags
        int importance
        boolean active
        timestamp createdAt
        timestamp updatedAt
    }
```

> **Design Note:** Using UUID strings (`CHAR(36)` / `TEXT`) as primary keys simplifies SQLite compatibility and avoids auto-increment contention across future integrations.

---

## 8. REST API Design

All endpoints are prefixed with `/api/v1`, accept/return `application/json`, and require authentication (except health/registration if enabled). Errors follow RFC 7807 (`ProblemDetail`).

### Health
- `GET /api/v1/health` — Liveness check.

### Projects
- `POST /api/v1/projects` — Create a project.
- `GET /api/v1/projects` — List authenticated user's projects (filterable by `archived`).
- `GET /api/v1/projects/{projectId}` — Get project details.
- `PATCH /api/v1/projects/{projectId}` — Update name/description/archive status.

### Sessions
- `POST /api/v1/sessions` — Start a new session (optional `projectId`, `clientPlatform`).
- `GET /api/v1/sessions` — List user's sessions (filterable by `projectId`, `status`).
- `GET /api/v1/sessions/{sessionId}` — Get session details.
- `POST /api/v1/sessions/{sessionId}/close` — Mark session as `CLOSED` and set `endedAt`.

### Conversations & Messages
- `POST /api/v1/conversations` — Create a conversation (optional `projectId`, `sessionId`, `title`).
- `GET /api/v1/conversations` — List conversations (filterable by `projectId`, `sessionId`).
- `GET /api/v1/conversations/{conversationId}` — Get conversation metadata.
- `POST /api/v1/conversations/{conversationId}/messages` — Append a message (`role`, `content`).
- `GET /api/v1/conversations/{conversationId}/messages` — List messages in order (paginated).

### Memories & Context Assembly
- `POST /api/v1/memories` — Store a new memory (`scope`, `projectId`, `sessionId`, `category`, `title`, `content`, `tags`, `importance`).
- `GET /api/v1/memories` — Search/filter memories (`scope`, `projectId`, `sessionId`, `category`, `query`, `active`).
- `GET /api/v1/memories/{memoryId}` — Get a single memory.
- `PATCH /api/v1/memories/{memoryId}` — Update memory content, importance, tags, or `active` flag.
- `DELETE /api/v1/memories/{memoryId}` — Soft-deactivate or delete memory.
- `GET /api/v1/context` — **Context Retrieval Endpoint:** Accepts `projectId`, `sessionId`, and optional `query` / `limit`; returns prioritized `GLOBAL` + `PROJECT` + `SESSION` memories and recent conversation messages formatted for AI consumption.

---

## 9. Application Package Structure

A package-by-feature (modular) layout under `com.omnimemory`:

```text
src/
├── main/
│   ├── java/com/omnimemory/
│   │   ├── OmniMemoryApplication.java
│   │   ├── common/
│   │   │   ├── config/          (SQLite/JPA config, Jackson, OpenAPI)
│   │   │   ├── exception/       (Domain exceptions, GlobalExceptionHandler)
│   │   │   └── model/           (BaseEntity / auditing fields)
│   │   ├── auth/
│   │   │   ├── ApiKeyAuthFilter.java
│   │   │   ├── SecurityConfig.java
│   │   │   └── UserPrincipal.java
│   │   ├── user/
│   │   │   ├── User.java
│   │   │   ├── UserRepository.java
│   │   │   └── UserService.java
│   │   ├── project/
│   │   │   ├── Project.java
│   │   │   ├── ProjectRepository.java
│   │   │   ├── ProjectService.java
│   │   │   ├── ProjectController.java
│   │   │   └── dto/
│   │   ├── session/
│   │   │   ├── Session.java
│   │   │   ├── SessionStatus.java
│   │   │   ├── SessionRepository.java
│   │   │   ├── SessionService.java
│   │   │   ├── SessionController.java
│   │   │   └── dto/
│   │   ├── conversation/
│   │   │   ├── Conversation.java
│   │   │   ├── Message.java
│   │   │   ├── MessageRole.java
│   │   │   ├── ConversationRepository.java
│   │   │   ├── MessageRepository.java
│   │   │   ├── ConversationService.java
│   │   │   ├── ConversationController.java
│   │   │   └── dto/
│   │   └── memory/
│   │       ├── Memory.java
│   │       ├── MemoryScope.java
│   │       ├── MemoryCategory.java
│   │       ├── MemoryRepository.java
│   │       ├── MemoryService.java
│   │       ├── ContextService.java
│   │       ├── MemoryController.java
│   │       └── dto/
│   └── resources/
│       └── application.yml
└── test/
    └── java/com/omnimemory/
        ├── project/
        ├── session/
        ├── conversation/
        ├── memory/
        └── integration/
```

---

## 10. Security and Data Isolation Approach

1. **Authentication:**
   - Every `/api/v1/**` endpoint (except `/api/v1/health`) requires a valid credential (e.g., `X-API-Key` header or `Authorization: Bearer <token>`).
   - Raw API keys are never stored in SQLite; only a cryptographic hash (e.g., SHA-256 / Argon2 or BCrypt) is persisted on `User.apiKeyHash`.
2. **Strict Tenant / User Isolation:**
   - Every repository query for `Project`, `Session`, `Conversation`, `Message`, and `Memory` filters by `userId` derived from the authenticated `UserPrincipal`—never from a client-supplied `userId` field.
   - Cross-entity links (e.g., creating a `Session` under a `projectId`, or a `Memory` under a `sessionId`) must verify that the referenced `Project` or `Session` belongs to the same authenticated `User`.
   - Unauthorized access attempts to another user's resource ID return `404 Not Found` (or `403 Forbidden`) consistently without leaking resource existence.
3. **Input Validation & Safe Defaults:**
   - Jakarta Bean Validation (`@NotBlank`, `@Size`, `@Min`, `@Max`) on all request DTOs.
   - Parameterized JPA/JPQL queries only (no string-concatenated SQL).

---

## 11. Testing Strategy

1. **Unit Tests (JUnit 5 + Mockito):**
   - Test all service-layer business logic (`ProjectService`, `SessionService`, `ConversationService`, `MemoryService`, `ContextService`) by mocking repositories.
   - Verify ownership checks, state transitions (e.g., closing a session), scope validation (`GLOBAL` vs `PROJECT` vs `SESSION`), and edge cases.
2. **Web Layer Slice Tests (`@WebMvcTest`):**
   - Verify HTTP status codes, JSON serialization/deserialization, Bean Validation errors, and auth filter behavior.
3. **Persistence & Integration Tests (`@DataJpaTest` / `@SpringBootTest`):**
   - Run against an isolated temporary SQLite test database (configured via `application-test.yml`) to verify real Hibernate mappings, foreign keys, query filters, and end-to-end REST flows.

---

## 12. Future Integration Strategy

To support ChatGPT, Gemini, Claude, coding agents, and **future MCP** without rewriting core logic:

1. **Internal Service Ports:**
   - Core capabilities (`MemoryService`, `ConversationService`, `ContextService`, `SessionService`) act as the stable internal API of the monolith.
2. **Client Adapters (Future Phase):**
   - **REST / Webhook Adapters** or **CLI / SDK wrappers** can translate platform-specific formats (e.g., OpenAI/ChatGPT custom GPT actions, Gemini extensions, IDE agent hooks) into calls to `ContextService` and `ConversationService`.
3. **Future MCP Integration Seam:**
   - When MCP is added later, an `mcp` module can expose `MemoryService` and `ContextService` methods as MCP Tools (`store_memory`, `search_memory`, `get_context`) and Resources (`omnimemory://projects/{id}/context`)—reusing 100% of the existing service, security, and persistence layers.
4. **Future Retrieval Upgrade Seam:**
   - `ContextService` can depend on a `MemoryRetriever` interface. The MVP implements `KeywordSqlMemoryRetriever` using SQLite queries; a later phase can add a hybrid/vector retriever behind the same interface without changing controllers.

---

## 13. Development Milestones

1. **Milestone 1 — Project Scaffolding & Baseline Config**
   - Add `.gitignore`, Maven `pom.xml` (Java 25, Spring Boot, SQLite JDBC + Hibernate dialect, JUnit 5, Mockito), `OmniMemoryApplication`, `application.yml`, and `/api/v1/health`.
2. **Milestone 2 — Core Domain Entities & Persistence**
   - Implement `User`, `Project`, `Session`, `Conversation`, `Message`, and `Memory` JPA entities and Spring Data repositories, verified with `@DataJpaTest` on SQLite.
3. **Milestone 3 — Authentication & User Isolation**
   - Implement API key authentication filter, `UserPrincipal`, and user-scoped service guards.
4. **Milestone 4 — Core REST APIs**
   - Implement `Project`, `Session`, `Conversation`/`Message`, and `Memory` controllers, services, DTOs, and global error handling (`ProblemDetail`).
5. **Milestone 5 — Context Assembly & Search**
   - Implement `ContextService` and `/api/v1/context` combining `GLOBAL`, `PROJECT`, and `SESSION` memories with recent messages.
6. **Milestone 6 — End-to-End Verification & Documentation**
   - Full integration test suite, API documentation (OpenAPI/Swagger if desired), and usage examples for AI clients.
