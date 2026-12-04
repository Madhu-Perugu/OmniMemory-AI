# Installation Guide

This guide walks you through installing prerequisites, cloning OmniMemory AI, running the test suite, and starting the server on **Windows (PowerShell)**, **Linux**, and **macOS**.

---

## 1. Prerequisites

OmniMemory AI requires:

- **Java 25 JDK** (configured in `pom.xml` via `<java.version>25</java.version>`)
- **Apache Maven 3.9+**
- **Git**

Verify your installed versions:

```bash
java -version
mvn -version
git --version
```

Expected output:
- `java -version` shows `25.x.x` (for example, Eclipse Temurin 25).
- `mvn -version` shows Apache Maven `3.9.x` and reports Java version `25`.
- `git --version` shows Git `2.x`.

### Common `JAVA_HOME` and `PATH` Issues

If `java -version` shows an older JDK or `mvn -version` reports the wrong Java version:

- **Windows (PowerShell):**
  ```powershell
  $env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-25"
  $env:Path = "$env:JAVA_HOME\bin;$env:Path"
  java -version
  mvn -version
  ```
- **Linux / macOS (`bash` / `zsh`):**
  ```bash
  export JAVA_HOME=$(/usr/libexec/java_home -v 25)   # macOS
  # or on Linux: export JAVA_HOME=/usr/lib/jvm/temurin-25-jdk-amd64
  export PATH="$JAVA_HOME/bin:$PATH"
  java -version
  mvn -version
  ```

---

## 2. Clone the Repository

```bash
git clone https://github.com/Madhu-Perugu/OmniMemory-AI.git
cd OmniMemory-AI
```

Inspect the repository layout:
- `src/main/java/com/omnimemory/` — Application modules (`auth`, `user`, `project`, `session`, `conversation`, `memory`, `mcp`, `common`)
- `src/main/resources/` — `application.yml` (default/dev) and `application-prod.yml` (production)
- `src/test/java/` — Unit and integration tests
- `docs/` — Architecture, API, MCP, security, and deployment documentation

---

## 3. Build and Run Automated Tests

Run the full unit and integration test suite:

```bash
mvn clean test
```

Build the executable Spring Boot JAR:

```bash
mvn package
```

This produces `target/omnimemory-ai-0.1.0-SNAPSHOT.jar`.

---

## 4. First Startup

### Development Mode (Default)

Start the application directly with Maven:

```bash
mvn spring-boot:run
```

Or run the packaged JAR:

```bash
java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar
```

Default settings from `src/main/resources/application.yml`:
- **Port:** `8080`
- **Database:** SQLite at `jdbc:sqlite:omnimemory.db` (created automatically in the working directory on first startup, with `PRAGMA journal_mode=WAL`, `PRAGMA busy_timeout=5000`, `PRAGMA foreign_keys=ON`, and Hibernate `ddl-auto: update`)
- **MCP Endpoint:** `/api/v1/mcp` (Streamable HTTP, `SYNC`)
- **Rate Limit:** `60` requests/minute

### Production Profile

To run with `src/main/resources/application-prod.yml`:

```bash
java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar \
  --spring.profiles.active=prod \
  --OMNIMEMORY_DB_PATH=./data/omnimemory.db \
  --PORT=8080
```

In `prod`, Swagger UI and `/v3/api-docs` are disabled by default (`SWAGGER_ENABLED=false`, `OPENAPI_ENABLED=false`).

---

## 5. Verify Startup

1. **Health Check:**
   ```bash
   curl http://localhost:8080/api/v1/health
   ```
   Expected response (`200 OK`):
   ```json
   {
     "status": "UP",
     "application": "omnimemory-ai",
     "timestamp": "..."
   }
   ```
2. **Swagger UI (dev mode only):**
   Open `http://localhost:8080/swagger-ui/index.html` in your browser or inspect `http://localhost:8080/v3/api-docs`.

---

## Next Steps

- Follow [GETTING_STARTED.md](GETTING_STARTED.md) to register a user, obtain an API key, and store your first memory.
- Follow [MCP_QUICKSTART.md](MCP_QUICKSTART.md) to connect an MCP client.
