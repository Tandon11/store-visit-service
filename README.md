# Store Visit Service

A Java 21 / Spring Boot 3.4 / PostgreSQL 16 service for idempotent retail store visit ingestion and paginated daily store reporting.

## Prerequisites

- **Docker** & **Docker Compose** (for PostgreSQL, running the containerized app, and Testcontainers integration tests)
- **JDK 21** & **Maven 3.9+** (to build and run tests locally)

## Quick Start (One Command)

```bash
docker compose up --build
```

This starts PostgreSQL 16 (`localhost:5432`), applies Flyway migrations automatically, and runs the Spring Boot API on `http://localhost:8080`.

- **Default API key:** `dev-api-key` (override via `APP_AUTH_API_KEY`)
- **Stop containers (keeps data):** `docker compose down`
- **Stop and wipe database volume:** `docker compose down -v`

## Running Tests

Runs both unit tests (`*Test.java`) and PostgreSQL Testcontainers integration tests (`*IT.java`, including the concurrent identical submission test in `VisitStoreIT`):

```bash
mvn verify
```

## Example Requests

All endpoints require the `X-API-Key` header (default: `dev-api-key`). Missing or invalid keys return `401 Unauthorized`.

### 1. Submit a Visit (`POST /visits`)

```bash
curl -i -X POST http://localhost:8080/visits \
  -H "Content-Type: application/json" \
  -H "X-API-Key: dev-api-key" \
  -d '{
    "visitId": "b7e1c0de-1111-4444-8888-1234567890ab",
    "storeId": "ST-1042",
    "repId": "REP-77",
    "capturedAt": "2026-11-10T09:42:00+05:30",
    "photos": [
      {
        "photoId": "PH-1",
        "sizeBytes": 2483011,
        "sha256": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
      }
    ],
    "answers": [
      { "questionId": "Q1", "value": "yes" }
    ]
  }'
```

- **First submission:** `201 Created`
- **Identical retry (even concurrently or with reordered arrays):** `200 OK` with the stored visit (no duplicate created)
- **Same `visitId` with different content:** `409 Conflict`
- **Validation error:** `400 Bad Request` (RFC 7807 `ProblemDetail` with field-level errors)

### 2. Fetch a Visit (`GET /visits/{visitId}`)

```bash
curl -s http://localhost:8080/visits/b7e1c0de-1111-4444-8888-1234567890ab \
  -H "X-API-Key: dev-api-key" | jq
```

Returns `200 OK` with the stored visit, or `404 Not Found` if unknown.

### 3. Daily Store Report (`GET /reports/store-daily`)

Visits are bucketed by **UTC calendar day** (`from` and `to` are inclusive `YYYY-MM-DD` dates).

All stores (paginated):

```bash
curl -s "http://localhost:8080/reports/store-daily?from=2026-08-01&to=2026-10-30&page=0&size=20" \
  -H "X-API-Key: dev-api-key" | jq
```

Filtered to a single store:

```bash
curl -s "http://localhost:8080/reports/store-daily?from=2026-08-01&to=2026-10-30&storeId=ST-0042" \
  -H "X-API-Key: dev-api-key" | jq
```
