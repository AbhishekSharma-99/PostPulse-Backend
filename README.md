# PostPulse Backend

![Build](https://github.com/AbhishekSharma-99/PostPulse-Backend/actions/workflows/build.yaml/badge.svg?branch=main)
![Java](https://img.shields.io/badge/Java-21-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-brightgreen)
![PostgreSQL](https://img.shields.io/badge/Database-PostgreSQL%2016-336791)
![Coverage](.github/badges/jacoco.svg)

A RESTful editorial API on Java 21 and Spring Boot 3. It uses JWT authentication, a three-tier access model, Flyway-managed PostgreSQL 16, a strict layered architecture, and a containerized CI/CD pipeline.

## Live Demo

🔗 **Live API**: https://postpulse-backend-production.up.railway.app/swagger-ui/index.html

Try it with the [demo credentials](#demo-credentials) — no local setup required.

## Contents

- [Live Demo](#live-demo)
- [Quick Start](#quick-start)
- [Demo Credentials](#demo-credentials)
- [API](#api)
- [Access Matrix](#access-matrix)
- [Project at a Glance](#project-at-a-glance)
- [Documentation](#documentation)
- [CI/CD](#cicd)

## Quick Start

Docker and Docker Compose are the only prerequisites.

```bash
git clone https://github.com/AbhishekSharma-99/PostPulse-Backend.git
cd PostPulse-Backend
cp .env.example .env
SPRING_PROFILES_ACTIVE=dev docker compose up --build -d
```

Open http://localhost:8080/swagger-ui/index.html. Flyway applies V1-V3 on startup and the `dev` profile loads demo data. The `.env.example` defaults work locally. For the native PostgreSQL path, OS-specific setup, and troubleshooting, see [docs/Local-Development.md](docs/Local-Development.md).

## Demo Credentials

Seeded only when `app.seed-data.enabled=true` (on by default under `dev`, off under `prod`). The admin password can be overridden with `APP_DEMO_ADMIN_PASSWORD`.

| Username | Email | Role | Password |
|---|---|---|---|
| `abhishek` | `abhishek@postpulse.com` | ADMIN + USER | `Admin#2026` |
| `priya` | `priya@postpulse.com` | USER | `Priya#2026` |
| `rohan` | `rohan@postpulse.com` | USER | `Rohan#2026` |

Get a token from `POST /api/v1/auth/login`, then use **Authorize** in Swagger UI.

## API

Interactive docs: http://localhost:8080/swagger-ui/index.html. OpenAPI JSON: `/v3/api-docs`. Every error follows RFC 7807 and is documented in [docs/Errors.md](docs/Errors.md).

## Access Matrix

| Operation | Admin | User | Public |
|---|---|---|---|
| View posts, categories, comments | Yes | Yes | Yes |
| Create, update, delete post or category | Yes | No | No |
| Create comment | Yes | Yes | No |
| Update or delete own comment | Yes | Yes | No |
| Update or delete any comment | Yes | No | No |

Public read covers `GET` on `/api/v1/posts/**` and `/api/v1/categories/**`. Comment writes require a token; update and delete also enforce ownership in the service layer, with ADMIN bypass.

## Project at a Glance

- Flyway owns all DDL and Hibernate runs `ddl-auto=validate`, so schema drift fails fast ([Decisions](docs/Decisions.md)).
- Errors use RFC 7807 `ProblemDetail` with type URIs into `docs/Errors.md` ([Decisions](docs/Decisions.md)).
- Comment ownership is enforced in `CommentServiceImpl`, not only on the HTTP path ([Decisions](docs/Decisions.md)).
- Slugs regenerate on title change with a collision suffix ([Decisions](docs/Decisions.md)).
- `JpaAuditingConfig` is standalone so `@WebMvcTest` slices do not initialize JPA ([Challenges](docs/Challenges.md)).
- Demo data is opt-in via `app.seed-data.enabled`: on by default under `dev`, off under `prod`.

## Documentation

- [Architecture](docs/Architecture.md)
- [Security](docs/Security.md)
- [Decisions](docs/Decisions.md)
- [Challenges](docs/Challenges.md)
- [Testing](docs/Testing.md)
- [Error Reference](docs/Errors.md)
- [Local Development](docs/Local-Development.md)
- [Deployment](docs/Deployment.md)

## CI/CD

GitHub Actions runs `mvn clean verify` in the `Build` workflow with a JaCoCo 75% instruction-coverage gate and publishes the coverage badge. Once `Build` succeeds on `main`, the `Deploy` workflow builds and pushes the image to Docker Hub and redeploys it on Railway. See [`.github/workflows/build.yaml`](.github/workflows/build.yaml) and [`.github/workflows/deploy.yaml`](.github/workflows/deploy.yaml).

Maintained by [Abhishek Sharma](https://github.com/AbhishekSharma-99)
