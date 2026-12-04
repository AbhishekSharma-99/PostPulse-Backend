# Deployment

Production runs on Railway from the Docker Hub image built by the `Deploy` workflow.

## Pipeline

1. A push to `main` triggers `Build` (`mvn clean verify`, JaCoCo gate).
2. On success, `Deploy` builds a `linux/amd64` image and pushes `<DOCKERHUB_USERNAME>/postpulse-backend:latest` and `:<sha>` to Docker Hub.
3. `Deploy` then runs `railway redeploy --service postpulse-backend`, which re-pulls `:latest`.

See [`.github/workflows/build.yaml`](../.github/workflows/build.yaml) and [`.github/workflows/deploy.yaml`](../.github/workflows/deploy.yaml).

## Required GitHub secrets

| Secret | Purpose |
|---|---|
| `DOCKERHUB_USERNAME` | Docker Hub namespace for the image |
| `DOCKERHUB_TOKEN` | Docker Hub push token |
| `RAILWAY_TOKEN` | Railway project token used for redeploy |

## Required Railway service variables

| Variable | Value / notes |
|---|---|
| `SPRING_PROFILES_ACTIVE` | `prod` (mandatory; otherwise `application-prod.properties` is not loaded and startup fails) |
| `SPRING_DATASOURCE_URL` | JDBC URL, e.g. `jdbc:postgresql://${{Postgres.PGHOST}}:${{Postgres.PGPORT}}/${{Postgres.PGDATABASE}}` |
| `SPRING_DATASOURCE_USERNAME` | `${{Postgres.PGUSER}}` |
| `SPRING_DATASOURCE_PASSWORD` | `${{Postgres.PGPASSWORD}}` |
| `JWT_SECRET_KEY` | Base64 HMAC secret, 32+ bytes decoded (`openssl rand -base64 32`); override the dev default |

## Optional variables

| Variable | Notes |
|---|---|
| `JWT_EXPIRATION_MILLISECONDS` | Token lifetime in ms, default `604800000` |
| `APP_SEED_DATA_ENABLED` | Set `true` on first boot to seed demo data, then remove or set `false` (off by default under `prod`) |
| `APP_DEMO_ADMIN_PASSWORD` | Override the seeded admin password (default `Admin#2026`) |

The application binds through `server.port=${PORT:8080}`, so Railway's injected `PORT` is used automatically.

## Verification

After a deploy, confirm `https://<railway-domain>/actuator/health` returns `200` with `{"status":"UP"}`, then load `https://<railway-domain>/swagger-ui/index.html`.
