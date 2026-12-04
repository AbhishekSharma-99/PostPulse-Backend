# Local Development

## Prerequisites

- JDK 21
- Docker and Docker Compose (primary path)
- PostgreSQL 16 (only for the native path)

## Environment variables

Copy `.env.example` to `.env` and set the values.

| Variable | Purpose | Example |
|---|---|---|
| `POSTGRES_DB` | Database created by the Postgres container | `postpulse` |
| `POSTGRES_USER` | Postgres user | `postpulseuser` |
| `POSTGRES_PASSWORD` | Postgres password | a local password |
| `SPRING_DATASOURCE_URL` | JDBC URL the app uses | `jdbc:postgresql://postgres:5432/postpulse` |
| `SPRING_DATASOURCE_USERNAME` | App DB user | `postpulseuser` |
| `SPRING_DATASOURCE_PASSWORD` | App DB password | same as `POSTGRES_PASSWORD` |
| `SPRING_JPA_HIBERNATE_DDL_AUTO` | Hibernate schema mode | `validate` |
| `JWT_SECRET_KEY` | Base64 HMAC secret, 32+ bytes decoded | output of `openssl rand -base64 32` |
| `JWT_EXPIRATION_MILLISECONDS` | Token lifetime in ms | `604800000` |
| `DOCKERHUB_USERNAME` | Image namespace in `docker-compose.yml` | your Docker Hub username |
| `SPRING_PROFILES_ACTIVE` | Active profile; `dev` loads dev config (seeding on by default), `prod` loads the production datasource | `dev` locally, `prod` in production (required) |
| `APP_SEED_DATA_ENABLED` | Opt-in demo seeding (dev default `true`, prod default `false`) | `true` / `false` |
| `APP_DEMO_ADMIN_PASSWORD` | Override the seeded admin password | `Admin#2026` default |

`SPRING_DATASOURCE_URL` uses the Compose service name `postgres` as host. For a native PostgreSQL install, the `dev` profile falls back to `localhost` when the variable is not set.

Generate a valid secret. `JwtTokenProvider` Base64-decodes it, so a non-Base64 placeholder fails at login:

```bash
openssl rand -base64 32
```

Docker Compose reads `.env` automatically. `./mvnw spring-boot:run` does not: export the `SPRING_DATASOURCE_*` variables or use the `dev` defaults (`user_postgres` / `password`).

Production and Railway setup is covered in [Deployment](Deployment.md).

## Docker path (recommended)

```bash
git clone https://github.com/AbhishekSharma-99/PostPulse-Backend.git
cd PostPulse-Backend
cp .env.example .env
SPRING_PROFILES_ACTIVE=dev docker compose up --build -d
```

- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui/index.html

The Compose file builds the app image locally, starts PostgreSQL 16, and waits for the `pg_isready` healthcheck before starting the app. Flyway applies V1-V3 and the `dev` profile seeds demo data on first startup. The Compose default profile is `prod`; the explicit `dev` above is what enables the seeder. The `.env.example` defaults work for a local demo; change the passwords and secret for anything shared.

Log in:

```bash
curl -s -X POST http://localhost:8080/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"usernameOrEmail":"abhishek","password":"Admin#2026"}'
```

Demo credentials are listed in [README.md](../README.md#demo-credentials).

Stop and reset:

```bash
docker compose down
docker compose down -v   # also deletes the postgres_data volume
```

## Native PostgreSQL path

1. Install PostgreSQL 16 and start it.
2. Create the database and a user that match your environment.
3. Run the app with the `dev` profile.

```sql
CREATE USER user_postgres WITH PASSWORD 'password';
CREATE DATABASE postpulse OWNER user_postgres;
```

```bash
export JAVA_HOME=/path/to/jdk-21
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev
```

The `dev` profile uses `SPRING_DATASOURCE_URL` when set, otherwise `jdbc:postgresql://localhost:5432/postpulse`. Create the user and database above, or export `SPRING_DATASOURCE_USERNAME` and `SPRING_DATASOURCE_PASSWORD` before starting.

## OS-specific setup

### Linux

- Install JDK 21 (`sdk install java 21.0.3-tem`) and export `JAVA_HOME`.
- Install Docker Engine and the Compose plugin.
- Keep LF line endings; `.gitattributes` forces LF for `mvnw` and CRLF for `*.cmd`.
- If port 5432 or 8080 is taken, stop the conflicting service or change the published port.

Verified: JDK 21 and Docker Compose are present and `docker compose config` parses. A full container start requires the `build:` section in `docker-compose.yml`.

### macOS

- Install JDK 21 (`brew install openjdk@21` or Temurin) and export `JAVA_HOME`.
- Install Docker Desktop and ensure it is running before `docker compose`.
- Native path: `brew install postgresql@16` and `brew services start postgresql@16`.

Status: untested.

### Windows

- Install JDK 21 and set `JAVA_HOME` in the system environment variables.
- Install Docker Desktop with the WSL2 backend and enable WSL2 integration.
- Keep the repo inside the WSL filesystem or a path Docker Desktop can share, and keep shell scripts on LF (`mvnw` is covered by `.gitattributes`).
- Native path: install PostgreSQL 16 and add its `bin` directory to `PATH`.

Status: untested. To be verified by the maintainer.

## Common problems

| Symptom | Cause | Fix |
|---|---|---|
| `FlywayValidateException: Migration checksum mismatch` | An applied migration file was edited | Restore the file, or add a new migration instead of editing an old one |
| `Schema-validation: missing table` at startup | Entities and migrations disagree, `ddl-auto=validate` | Align the entity or add a migration; do not switch to `update` |
| Login fails with a decode or weak-key error | `JWT_SECRET_KEY` is not valid Base64 or decodes to under 32 bytes | Generate one with `openssl rand -base64 32` |
| Demo credentials do not exist after startup | Seeding is disabled, or the database already contains users | Set `APP_SEED_DATA_ENABLED=true` (dev default) and start with `SPRING_PROFILES_ACTIVE=dev`; seeding skips when users already exist |
| App exits while Postgres is starting | No healthcheck or no `depends_on` condition | Use the provided healthcheck and `condition: service_healthy` (already set) |
| `port is already allocated` on 5432 or 8080 | Another service owns the port | Stop it, or change the published port in `docker-compose.yml` |
| `DOCKERHUB_USERNAME` warning and blank image name | Variable missing from `.env` | Set `DOCKERHUB_USERNAME` in `.env` |
| `spring-boot:run` ignores the database host in `.env` | Spring Boot does not read `.env` | Export the `SPRING_DATASOURCE_*` variables, or use the `dev` defaults |
