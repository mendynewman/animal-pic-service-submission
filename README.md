# Animal Picture Microservice (`animal-pic-service`)

A self-contained **Java 17 / Spring Boot 3** microservice built for the **Camunda Technical Account Manager (TAM)** technical challenge. It fetches animal images from allowlisted external APIs with failover, validates magic bytes, deduplicates by SHA-256, persists binaries to disk + metadata/audit logs in an embedded **SQLite** database, exposes Actuator health probes, returns plain-English errors with correlation IDs, and ships as a hardened non-root Docker container.

## Quick Start (Docker Compose)
```bash
docker compose up --build
```
- Web UI: `http://localhost:8080/`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Health (aggregate): `http://localhost:8080/actuator/health`
- Liveness probe: `http://localhost:8080/actuator/health/liveness`
- Readiness probe: `http://localhost:8080/actuator/health/readiness`

## Key Endpoints
- `POST /images/fetch?animal=dog|cat|fox` — Fetches, validates, deduplicates, and stores an image.
- `GET /images/latest?animal=dog` — Returns the latest stored image binary with `X-Content-Type-Options: nosniff`.
- `GET /images?limit=20&offset=0` — Lists stored image metadata records.

## Key Architectural & Security Decisions
1. **Embedded SQLite + Mounted Volume:** Zero external DB container required for evaluation; single-writer limitation is documented with a clear migration path to PostgreSQL for horizontal scaling.
2. **Liveness vs. Readiness Separation:** Liveness checks only the JVM process so upstream API/DB blips do not cause restart loops; readiness includes `db` and cached `animalApi` probes.
3. **Failover + Stale Fallback:** Tries the requested animal API first, falls back across providers, and optionally returns the latest stored image when all upstreams are down.
4. **Human-Readable Errors + MDC Correlation:** `GlobalExceptionHandler` strips stack traces/SQL details and returns a `requestId` matching structured JSON logs (`stdout`) and SQLite `audit_log`.
5. **Security Hardening:** HTTPS-only allowlisted hosts, private/loopback IP blocking (SSRF protection), magic-byte validation, path-traversal checks, per-IP rate limiting, and non-root container execution.
