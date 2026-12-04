# Contributing to OmniMemory AI

Thank you for your interest in OmniMemory AI. Please follow these guidelines when proposing changes.

---

## 1. Development Prerequisites

- **Java 25 JDK**
- **Apache Maven 3.9+**
- **Git**

See [docs/INSTALLATION.md](docs/INSTALLATION.md) for setup and `JAVA_HOME` verification.

---

## 2. Build and Test Commands

Before opening a pull request, run:

```bash
mvn clean test
mvn package
```

On Windows PowerShell, you can also run the isolated end-to-end REST + MCP verification script:

```powershell
powershell -ExecutionPolicy Bypass -File scripts/verify-mcp-e2e.ps1
```

All tests must pass without weakening assertions or skipping test classes.

---

## 3. Branch and Commit Recommendations

- Branch from `main` using descriptive names:
  - `feat/<short-topic>`
  - `fix/<short-topic>`
  - `docs/<short-topic>`
- Use clear, conventional commit messages (for example: `feat(mcp): ...`, `fix(auth): ...`, `docs: ...`).

---

## 4. Coding Standards

- Preserve the modular monolith package layout (`auth`, `user`, `project`, `session`, `conversation`, `memory`, `mcp`, `common`).
- Keep business logic in service classes; keep REST controllers and `OmniMemoryMcpTools` as thin adapters.
- Enforce strict user ownership (`userId` from `@CurrentUser` or `McpTransportContext` only—never from caller-supplied parameters).
- Never commit API keys, `.env` files, or SQLite `.db` files.

---

## 5. Pull Request Expectations

- Describe what changed, why it is needed, and how it was tested.
- Update relevant documentation in `README.md` or `docs/` when changing endpoints, configuration, or behavior.
- Do not claim external client tests passed unless they were actually executed.

---

## 6. Security Reporting

If you discover a security vulnerability, please **do not** disclose it in a public issue. Report it privately using GitHub's **Security Advisories** feature on `https://github.com/Madhu-Perugu/OmniMemory-AI` or contact the repository owner privately through GitHub.
