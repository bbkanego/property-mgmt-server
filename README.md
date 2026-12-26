# Property Management Server

Spring Boot backend for the Property Management app: authentication (password,
self-service registration, Google OAuth), the dashboard API, and the property /
lease / payment data behind them — PostgreSQL + JPA, JWT bearer auth.

## Requirements

- Java 21
- PostgreSQL — the database is created from `db/schema.sql` and populated from
  `db/data.sql`; this application never migrates it
- Maven wrapper is included (`./mvnw`)

## Quick start

1. Create your local secrets file from the template, then fill it in
   (at minimum `DB_USER`, `DB_PASSWORD`, `JWT_SECRET`):

   ```bash
   cp .env.example .env
   ```

   `.env` is gitignored and is loaded at startup by
   `DotenvEnvironmentPostProcessor`. Never commit it.

2. Run the server:

   ```bash
   ./mvnw spring-boot:run
   ```

   Everything is served under the `/propmax` context path, e.g.
   `http://localhost:8080/propmax/api/auth/login`; Swagger UI at
   `http://localhost:8080/propmax/swagger-ui.html`.

   For the scratch setup (port 8081, PostgreSQL on 5433) use the `local`
   profile:

   ```bash
   ./mvnw package
   java -jar target/property-management-server-0.1.0-SNAPSHOT.jar \
     --spring.profiles.active=local
   ```

3. Tests run on embedded H2 and need no PostgreSQL:

   ```bash
   ./mvnw test
   ```

## How configuration works

- `application.yml` is the parent config; `application-local.yml` and
  `application-release.yml` layer on top per profile.
- Every setting is an `${ENV_VAR:default}` placeholder, and OS environment
  variables outrank the YAML files.
- `.env` in the working directory is loaded as the **lowest-priority** property
  source: it fills in the placeholders when a variable is not set more
  explicitly, and a missing file is a no-op.
- The `release` profile has no JWT-secret fallback — the application refuses
  to start without `JWT_SECRET`.

| Variable | Purpose | Default |
|---|---|---|
| `DB_HOST` / `DB_PORT` / `DB_NAME` | PostgreSQL location / database | `localhost` / `5432` / `seerworksdb` |
| `DB_USER` / `DB_PASSWORD` | database credentials | none — **required** |
| `DB_POOL_SIZE` | HikariCP pool size | `10` |
| `DB_DDL_MODE` | Hibernate `ddl-auto` (`local` profile only) | `validate` |
| `JWT_SECRET` | HS256 signing secret (≥ 32 bytes) | dev placeholder (none in `release`) |
| `JWT_ISSUER` / `JWT_AUDIENCE` / `JWT_TTL_SECONDS` | token claims | `property-management-server` / `property-management-client` / `3600` |
| `SERVER_PORT` / `SERVER_CONTEXT_PATH` | HTTP port / path prefix | `8080` / `/propmax` |
| `CORS_ALLOWED_ORIGINS` | origins allowed to call the server directly | `http://localhost:3000,http://localhost:4200` |
| `LOG_LEVEL` | app package log level | `info` (`debug` under `local`) |

## Google sign-in ("Sign in with Google")

The OAuth authorization-code flow is owned by this server — the browser never
sees the client secret.

1. In [Google Cloud Console](https://console.cloud.google.com/apis/credentials)
   create an **OAuth 2.0 Client ID** of type **Web application**.
2. Register `http://localhost:4300/auth/google/callback` (the client's
   callback route) as an authorized redirect URI. It must match
   `GOOGLE_REDIRECT_URI` **verbatim**.
3. Put the credentials into `.env`:

   ```dotenv
   GOOGLE_CLIENT_ID=...
   GOOGLE_CLIENT_SECRET=...
   GOOGLE_REDIRECT_URI=http://localhost:4300/auth/google/callback
   ```

4. Restart the server. Without all three values the Google endpoints answer
   `400 {"error":"invalid_request", ...}` ("not configured") and password
   login remains the only way in.

`GOOGLE_AUTHORIZATION_URI`, `GOOGLE_TOKEN_URI` and `GOOGLE_USERINFO_URI`
override Google's production endpoints (used by tests/mocks).

## Auth endpoints

All paths below are relative to the `/propmax` context path.

| Method & path | Purpose |
|---|---|
| `POST /api/auth/register` | self-service registration — new users become `APPLICANT` |
| `POST /api/auth/login` | password login |
| `GET /api/auth/google/authorize` | `{url, state}` — point the browser at `url` |
| `POST /api/auth/google/callback` | `{code, state}` → `{accessToken, tokenType, expiresIn}` |
| `GET /api/me` | current user's claims (subject, username, email, role) |
