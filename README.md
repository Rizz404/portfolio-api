# Portfolio API

REST API that serves and manages the content of a personal portfolio
website: profile, projects, skills, work experience, blog posts with
attachments, "uses" items, and user accounts. Content supports English and
Indonesian translations.

## Features

- CRUD endpoints for projects, skills, experiences, blogs, blog attachments,
  uses, users, and the profile, including batch delete.
- JSON and `multipart/form-data` variants for resources with images or files,
  stored in Cloudinary.
- JWT authentication with access and refresh tokens. Read endpoints are
  public, except `/users`; write operations require the `ADMIN` role. There is
  no public registration.
- Page-based and cursor-based pagination, filtering, and sorting. See
  [docs/advanced-filtering.md](docs/advanced-filtering.md).
- Locale resolution from the `Accept-Language` header (`en`, `id`) with
  fallback to an available translation.
- Project pinning.
- Redis response caching (10-minute TTL) and an in-process rate limit of 100
  requests per 60 seconds.
- Spring Boot Actuator health checks and a password-protected Prometheus
  endpoint.

## Architecture

```text
Client ──▶ Spring Boot (context path /api/v1)
              ├─ Security: JWT filter, rate limit, method-level authorization
              ├─ Controllers → Services → Spring Data JPA repositories
              ├─ PostgreSQL (schema managed by Flyway)
              ├─ Redis (cache)
              └─ Cloudinary (image and file storage)
```

Entities use Snowflake-style `bigint` identifiers. Translatable resources
store per-locale rows in dedicated translation tables.

## Technology Stack

| Area | Technology |
| --- | --- |
| Language and framework | Java 25, Spring Boot 4.2 (Web, Validation, Security, Data JPA, Data Redis, Cache, Actuator) |
| Database | PostgreSQL 18, Flyway |
| Cache | Redis |
| Authentication | JJWT |
| Mapping and boilerplate | MapStruct, Lombok |
| Storage | Cloudinary |
| Metrics | Micrometer Prometheus registry |
| Testing | JUnit, Spring Security Test, Testcontainers |
| Formatting | Spotless with google-java-format |
| Build | Maven Wrapper |

## Repository Structure

```text
src/main/java/com/api/rizz/portfolio_api/
  config/         Security, monitoring security, cache, Cloudinary, locale
  controller/     REST controllers
  service/        Business logic, JWT, file uploads
  entity/ dto/ mapper/ repository/
  security/       JWT authentication and rate limit filters
  seeder/         Sample data for the dev profile
  util/           Filtering, sorting, Snowflake IDs, translation resolution
src/main/resources/
  application*.properties
  db/migration/   Flyway migrations
src/test/         Unit and Testcontainers integration tests
bruno/            Bruno API collection
docs/             API filtering reference
```

## Prerequisites

- JDK 25
- PostgreSQL and Redis
- A Cloudinary account for upload endpoints
- Docker, for the integration tests and the Compose stack

## Local Development

The application reads configuration from environment variables. It does not
load `.env` files by itself.

1. Start PostgreSQL and Redis, for example:

   ```sh
   docker run -d --name portfolio-db -e POSTGRES_DB=portfolio -e POSTGRES_USER=portfolio -e POSTGRES_PASSWORD=portfolio -p 5432:5432 postgres:18-alpine
   docker run -d --name portfolio-redis -p 6379:6379 redis
   ```

2. Export the required variables:

   ```sh
   export DB_URL='jdbc:postgresql://localhost:5432/portfolio?user=portfolio&password=portfolio'
   export JWT_SECRET='<base64-encoded key of at least 256 bits>'
   export JWT_EXPIRATION=900000
   export CLOUDINARY_CLOUD_NAME='<cloud-name>'
   export CLOUDINARY_API_KEY='<api-key>'
   export CLOUDINARY_API_SECRET='<api-secret>'
   ```

3. Run with the `dev` profile, which seeds sample data and enables debug
   security logging:

   ```sh
   ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
   ```

The API is available at `http://localhost:8080/api/v1`. Flyway applies all
migrations on startup.

### Bruno collection

The [`bruno/`](bruno/) directory contains requests and fixtures for every
resource, including setup and cleanup steps. Use the `local` environment
(`bruno/environments/local.yml`). Keep requests with real credentials in the
Git-ignored `bruno/private/` collection described in
[bruno/README.md](bruno/README.md).

## Configuration

| Variable | Required | Description |
| --- | --- | --- |
| `DB_URL` | Yes | JDBC URL of the PostgreSQL database |
| `JWT_SECRET` | Yes | Base64-encoded HMAC signing key |
| `JWT_EXPIRATION` | Yes | Access token lifetime in milliseconds |
| `JWT_REFRESH_EXPIRATION` | No | Refresh token lifetime in milliseconds (default `604800000`) |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Yes | Cloudinary credentials |
| `CORS_ALLOWED_ORIGINS` | No | Allowed origins (default `http://localhost:5173`) |
| `SPRING_DATA_REDIS_HOST`, `SPRING_DATA_REDIS_PORT`, `SPRING_DATA_REDIS_PASSWORD` | No | Redis connection (Spring defaults to `localhost:6379`) |
| `SPRING_PROFILES_ACTIVE` | No | `dev` for local development, `prod` for deployments |
| `MONITORING_METRICS_PASSWORD` | No | Enables the Prometheus endpoint; when empty, the endpoint denies all requests |
| `APP_PORT` | No | Container port (default `8080`) |
| `JAVA_OPTS` | No | JVM options for the container (default `-XX:MaxRAMPercentage=75.0`) |

Uploads are limited to 10 MB per file, 10 files per request, and 120 MB per
request.

The Compose stack uses the variables in [`.env.example`](.env.example);
staging uses [`.env.staging.example`](.env.staging.example). Never commit
real values.

## API Overview

All paths are relative to `/api/v1`.

| Resource | Endpoints |
| --- | --- |
| Authentication | `POST /auth/login`, `POST /auth/refresh` |
| Profile | `GET /profile`, `PUT /profile` |
| Projects | `GET /projects`, `GET /projects/{id}`, `POST /projects`, `POST /projects/batch`, `PATCH /projects/{id}`, `PATCH /projects/{id}/pin`, `PATCH /projects/{id}/unpin`, `DELETE /projects/{id}`, `DELETE /projects/batch` |
| Skills, experiences, blogs, uses, blog attachments | `GET`, `GET /{id}`, `POST`, `PATCH /{id}`, `DELETE /{id}`, `DELETE /batch` under `/skills`, `/experiences`, `/blogs`, `/uses`, `/blog-attachments` |
| Users | `GET /users`, `GET /users/{id}`, `GET /users/me`, `POST /users`, `PATCH /users/{id}`, `PATCH /users/me`, `DELETE /users/{id}`, `DELETE /users/batch` |
| Operations | `GET /actuator/health`, `GET /actuator/health/core`, `GET /actuator/prometheus` |

Send the access token as `Authorization: Bearer <token>`. The `core` health
group excludes Redis and is used for container health checks.

## Testing

```sh
./mvnw verify
```

`verify` checks formatting with Spotless and runs unit and integration tests.
Integration tests start PostgreSQL with Testcontainers, so Docker must be
running. Fix formatting with:

```sh
./mvnw spotless:apply
```

## Container

The multi-stage [`Dockerfile`](Dockerfile) builds the JAR with the Maven
Wrapper and runs it on a JRE Alpine image as a non-root user, with a health
check on `/api/v1/actuator/health/core`.

| File | Purpose |
| --- | --- |
| `docker-compose.yml` | PostgreSQL, Redis, and the backend image (`BACKEND_IMAGE`, default `docker.io/rizz404/portfolio-api:latest`) bound to `${APP_BIND:-127.0.0.1}:${APP_PORT:-8080}` |
| `compose.staging.yaml` | Isolated staging stack (`portfolio-api-staging`) on `127.0.0.1:18001` |
| `compose.production.yaml` | Production override that requires an explicit `BACKEND_IMAGE` |
| `compose.monitoring.yaml` | Adds `MONITORING_METRICS_PASSWORD` and the external `portfolio-prod-metrics` network |
| `compose.ci-smoke.yaml` | Disposable PostgreSQL and Redis for the CI smoke test |

Run the stack with a locally built image:

```sh
cp .env.example .env
docker build -t portfolio-api:local .
BACKEND_IMAGE=portfolio-api:local docker compose up -d
```

## CI/CD

CI uses the shared workflows from
[platform-workflows](https://github.com/Rizz404/platform-workflows), pinned to
`v0.7.1` by commit SHA in [`.github/workflows/ci.yaml`](.github/workflows/ci.yaml).

| Job | Description |
| --- | --- |
| Backend | `./mvnw verify` on Java 25 |
| Filesystem Security Scan | Trivy secret and HIGH/CRITICAL dependency scan |
| PR validation plan | Skips container validation only for reviewed low-risk edits |
| Container | Image build, Trivy scan, SBOM, smoke test with `compose.ci-smoke.yaml`, publish to `docker.io/rizz404/portfolio-api`, signed provenance, release metadata |
| Build and Test | Required aggregate status check |
| Delivery | Automatic staging and production deployment with deployment records |

The **Dependency Review** workflow fails pull requests that introduce
dependencies with HIGH or CRITICAL vulnerabilities.

Container validation can be skipped on pull requests that only modify
`README.md`, `docs/*.md`, or existing Java files in `controller/` or
`service/`. Pushes to `main` always run the full pipeline.

### Workflow

1. Create a feature branch from `main` and open a pull request.
2. Wait for the **Build and Test** check to pass.
3. Squash merge into `main`.
4. The pipeline publishes the image, deploys it to staging, verifies it, and
   promotes the same image digest to production.

### Operational workflows

| Workflow | Purpose |
| --- | --- |
| Deploy production | Promote the release currently active in staging |
| Rollback production | Restore the previous verified production release |
| Synchronize deployment record | Reconcile the record in platform-infra without redeploying |

## Deployment

Staging and production run on a host managed by
[platform-infra](https://github.com/Rizz404/platform-infra). Before each
deployment, the runtime creates a validated `pg_dump` backup and checks Flyway
compatibility between staging and production. Promotion is blocked when the
schemas are incompatible; such migrations require operator maintenance.
Database backups are never restored automatically. Do not rebuild or restart
managed containers manually.

A change that touches only `README.md`, `docs/`, `bruno/`, or
`.github/dependabot.yaml` runs only the secret scan and is not released.
**Re-run all jobs** on the newest `main` run releases it anyway.

### Flash release

For a change you are completely sure of, label the pull request and merge it without waiting for its checks:

```sh
gh pr edit <number> --add-label flash
gh pr merge <number> --squash --admin
```

This skips the smoke test and staging and goes straight to production. The image scan runs beside the deployment: if it fails, the release is already live, so fix it or run **Rollback production**. The tests, the secret scan, the backup, and the health check on the server still run. If the new version is unhealthy, the server restores the previous image, but production can be down for a few minutes.

The normal path is used instead when the change touches a migration, schema, or SQL file, when an earlier change has not reached production, or when the run is a re-run. Do not use it for authentication or payment changes. Staging keeps its old version until the next normal release.

## Monitoring

[centralized-monitoring-deployment](https://github.com/Rizz404/centralized-monitoring-deployment)
scrapes `/api/v1/actuator/prometheus` in staging and production with basic
authentication (user `prometheus`, password `MONITORING_METRICS_PASSWORD`) and
probes `/api/v1/actuator/health/core` over HTTPS in production.

## Related Repositories

| Repository | Role |
| --- | --- |
| [platform-workflows](https://github.com/Rizz404/platform-workflows) | Shared CI/CD workflows |
| [platform-infra](https://github.com/Rizz404/platform-infra) | Deployment runtime and deployment records |
| [centralized-monitoring-deployment](https://github.com/Rizz404/centralized-monitoring-deployment) | Metrics, dashboards, and alerts |
