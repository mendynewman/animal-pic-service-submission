# Animal Picture Microservice (`animal-pic-service`)

A self-contained Java 17 / Spring Boot 3.3.5 microservice built for the Camunda Technical Account Manager (TAM) technical challenge. It fetches animal images (`dog`, `cat`, `fox`) from allowlisted external APIs with failover, validates magic bytes (`JPEG`, `PNG`, `WEBP`, `GIF`), deduplicates by SHA-256, persists binaries to disk + metadata and audit logs in an embedded H2 file-based database, exposes `/actuator/health` with a custom upstream probe, returns plain-English errors with correlation IDs, and ships as a hardened non-root Docker container.

## Quick Start (Docker Compose)

```bash
docker compose up --build -d
```

- **Web UI:** http://localhost:8080/
- **Swagger UI:** http://localhost:8080/swagger-ui.html
- **Health (aggregate):** http://localhost:8080/actuator/health

## Key Endpoints

- `POST /images/fetch?animal=dog|cat|fox&count={1..10}` — Fetches, validates, deduplicates, and stores 1–10 images (default `1`). Returns a single `ImageRecord` when `count=1` and a JSON array when `count>1`.
- `GET /images/latest?animal=dog|cat|fox` — Returns the latest stored image binary with `X-Content-Type-Options: nosniff` (optional `animal` filter).
- `GET /images?limit=20&offset=0` — Lists stored image metadata records.

## Key Architectural & Security Decisions

1. **Embedded H2 + Mounted Volume:** Zero external DB container required for evaluation; uses a file-based H2 database (`jdbc:h2:file:/app/data/imagesdb;AUTO_SERVER=FALSE`) with JDBC `KeyHolder` persistence and `./data:/app/data` volume mounting. Migrate to PostgreSQL + object storage for multi-replica horizontal scaling.
2. **Health & Observability:** Exposes `/actuator/health` (backed by `AnimalApiHealthIndicator`), structured JSON logs to `stdout` with `X-Request-Id` MDC correlation, and `audit_log` rows in H2.
3. **Failover + Stale Fallback:** Tries the requested animal API first, fails over across configured providers, and—when `APP_ALLOW_STALE_FALLBACK=true`—can return the latest stored image (`STALE_FALLBACK`) if all upstreams fail.
4. **Human-Readable Errors + MDC Correlation:** `GlobalExceptionHandler` strips internal stack traces/SQL details and returns a `requestId` matching structured JSON logs (`stdout`) and H2 `audit_log`.
5. **Security Hardening:** HTTPS-only validated URLs (`UrlGuard`), magic-byte and byte-size checks, path-traversal guards, per-IP rate limiting (`RateLimiterService`), non-root container execution (`appuser`), read-only root filesystem with `/tmp` tmpfs, and `no-new-privileges:true`.

## Configuration

| Variable | Default | Purpose |
| :--- | :--- | :--- |
| `APP_STORAGE_DIR` | `/app/data/images` | Directory for persisted image binaries |
| `SPRING_DATASOURCE_URL` | `jdbc:h2:file:/app/data/imagesdb;AUTO_SERVER=FALSE` | H2 file-based JDBC URL |
| `APP_MAX_IMAGE_BYTES` | `5242880` | Max allowed image size in bytes |
| `APP_FETCH_RATE_LIMIT_PER_MINUTE` | `30` | Per-client fetch rate limit |
| `APP_ALLOW_STALE_FALLBACK` | `true` | Enables fallback to latest stored record on upstream failure |
