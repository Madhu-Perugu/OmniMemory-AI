# OmniMemory AI — Deployment Guide

## 1. Executable JAR Packaging
```bash
mvn clean package
java -jar target/omnimemory-ai-0.1.0-SNAPSHOT.jar --spring.profiles.active=prod --OMNIMEMORY_DB_PATH=/data/omnimemory.db
```

## 2. Production Environment Variables (`prod` profile)
| Variable | Default | Description |
| :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | `default` | Set to `prod` in production |
| `PORT` | `8080` | HTTP server port |
| `OMNIMEMORY_DB_PATH` | `/data/omnimemory.db` | Persistent SQLite file path |
| `RATE_LIMIT_ENABLED` | `true` | Enable sliding-window rate limiter |
| `RATE_LIMIT_RPM` | `60` | Requests per minute per IP+endpoint |
| `CONTEXT_MAX_CHARS` | `8000` | Default context budget |
| `SWAGGER_ENABLED` | `false` | Keep `false` in production |
| `OPENAPI_ENABLED` | `false` | Keep `false` in production |

## 3. Docker Deployment (Unverified Live — Build Recipe Provided)
```bash
docker build -t omnimemory-ai:0.1.0 .
docker run -d --name omnimemory-ai -p 127.0.0.1:8080:8080 -v omnimemory_data:/data omnimemory-ai:0.1.0
```
*(Always place behind an HTTPS reverse proxy when exposing beyond `localhost`.)*
