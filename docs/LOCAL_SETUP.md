# Local setup

This document covers the environment, database and run commands needed to work on `Bookworm-v2` locally. Application behavior and architecture are described in [Architecture](ARCHITECTURE.md).

## Prerequisites

- Java 21 and Maven
- MySQL 8, or Docker for the provided compose file
- Node.js 20.19+ or 22.12+, with npm
- Razorpay test-mode key id, key secret and webhook secret for checkout work

## Environment templates

Copy all three templates:

```powershell
Copy-Item 'backend v3.0.1/.env.example' 'backend v3.0.1/.env'
Copy-Item 'frontend-updated/frontend-updated/.env.example' 'frontend-updated/frontend-updated/.env'
Copy-Item 'bookworm-notification-service/.env.example' 'bookworm-notification-service/.env'
```

Vite reads the frontend `.env` automatically. Spring Boot does **not** load `.env` files by itself. Export backend variables in your shell or set them in your IDE run configuration.

Example for a PowerShell session:

```powershell
$env:JWT_SECRET = "a-long-random-local-secret"
$env:RAZORPAY_KEY_ID = "rzp_test_..."
$env:RAZORPAY_KEY_SECRET = "..."
$env:RAZORPAY_WEBHOOK_SECRET = "..."
```

Never commit real `.env` files or credentials. The root `.gitignore` excludes `.env`, `*.env`, uploads, build output and IDE metadata.

## Backend variables

Source: `backend v3.0.1/.env.example` and `src/main/resources/application.yml`.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/bookworm_db?...createDatabaseIfNotExist=true` | JDBC URL; not present in `.env.example` but supported |
| `DB_USERNAME` | `root` | Database user |
| `DB_PASSWORD` | `root` | Database password; local default only |
| `JWT_SECRET` | none | Required JWT signing secret |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | example values | First-run admin bootstrap when no admin exists |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | none | SMTP credentials; required for startup unless supplied |
| `MAIL_FROM` | `no-reply@bookworm.local` | Sender address |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET` | none | Google OAuth2 client; required for startup unless supplied |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173,http://127.0.0.1:5173` | Allowed SPA origins |
| `BOOKWORM_NOTIFICATION_SERVICE_ENABLED` | `false` | Use the remote notification relay instead of local mail |
| `BOOKWORM_NOTIFICATION_BASE_URL` | `http://localhost:8082` | Relay base URL |
| `RAZORPAY_KEY_ID`, `RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET` | empty | Required for payment endpoints |
| `RAZORPAY_CURRENCY` | `INR` | Checkout currency |
| `RAZORPAY_API_BASE_URL` | `https://api.razorpay.com/v1` | Gateway API base URL |
| `RAZORPAY_REQUEST_TIMEOUT` | `10s` | Gateway request timeout |
| `RAZORPAY_ORDER_TTL` | `15m` | How long an order stays payable |
| `SPRING_PROFILES_ACTIVE` | `dev` | Spring profile; Dockerfile defaults to `prod` |

`JWT_SECRET`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` have no defaults in `application.yml`, so supply them even if a feature is not being exercised. Razorpay credentials can be left empty for non-payment work; payment endpoints then fail with a server error instead of granting access.

Effective rate limits are `100` login requests/minute and `500` other auth requests/minute. The filter is registered only for single-segment `/api/v1/auth/*` paths.

## Frontend variables

Source: `frontend-updated/frontend-updated/.env.example`.

| Variable | Default | Purpose |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `http://localhost:8081/api/v1` | Backend API base URL |
| `VITE_RAZORPAY_KEY_ID` | — | Public Razorpay test key id |

The frontend must never receive `RAZORPAY_KEY_SECRET` or `RAZORPAY_WEBHOOK_SECRET`.

## Notification service variables

Source: `bookworm-notification-service/.env.example`.

| Variable | Default | Purpose |
| --- | --- | --- |
| `SPRING_MAIL_HOST` | `smtp.gmail.com` | SMTP host |
| `SPRING_MAIL_PORT` | `587` | SMTP port |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | empty | SMTP credentials |
| `MAIL_FROM` | `no-reply@bookworm.local` | Sender address |
| `NOTIFICATION_MAIL_ENABLED` | `false` | When false, requests are logged only |

Remember to export these too; Spring Boot does not read the notification service `.env` automatically.

## Database

The default URL creates `bookworm_db` if it does not exist and uses local `root`/`root` credentials. Change these outside an isolated local environment.

Both profiles use:

```yaml
spring:
  jpa:
    hibernate:
      ddl-auto: update
```

This creates missing tables and columns but does not manage renames or removals. There is no migration tool. Treat schema changes carefully in any shared environment.

### Docker compose option

From the project root, copy the Docker env template and start the full stack:

```powershell
Copy-Item '.env.docker.example' '.env'
docker compose up --build
```

This starts MySQL 8, the backend, and the nginx-served SPA. Default host ports are `3307` for MySQL, `8081` for the backend and `3000` for the SPA. The optional notification relay runs with `docker compose --profile notifications up --build`.

See [Docker setup](DOCKER.md) for environment details, volumes, rebuild behavior and the legacy backend-only compose file.

## Run locally

### Backend

```powershell
cd 'backend v3.0.1'
mvn spring-boot:run
```

Useful URLs:

- Swagger UI: `http://localhost:8081/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8081/v3/api-docs`
- Health: `http://localhost:8081/actuator/health`

### Frontend

```powershell
cd 'frontend-updated/frontend-updated'
npm install
npm run dev
```

The SPA runs at `http://localhost:5173`. In dev, Vite proxies `/api` and `/uploads` to port `8081`.

### Optional notification service

```powershell
cd 'bookworm-notification-service'
mvn spring-boot:run
```

Enable it in the backend with:

```powershell
$env:BOOKWORM_NOTIFICATION_SERVICE_ENABLED = "true"
$env:BOOKWORM_NOTIFICATION_BASE_URL = "http://localhost:8082"
```

The notification endpoint has no authentication, so keep this service on a trusted network.

## Invoice fonts

The invoice renderer expects these files in `backend v3.0.1/src/main/resources/fonts/`:

- `NotoSansDevanagari-Regular.ttf`
- `NotoSansDevanagari-Bold.ttf`

They are not bundled. Without them, Devanagari invoice text renders as `?`. See the README in that directory for download and placement instructions. Review and retain the font's upstream license notice when adding the files.

## Verification

From the repository root:

```powershell
mvn -q -f 'backend v3.0.1/pom.xml' clean test
mvn -q -f 'bookworm-notification-service/pom.xml' clean test
npm --prefix frontend-updated/frontend-updated run typecheck
npm --prefix frontend-updated/frontend-updated run build
```

Optional frontend lint:

```powershell
npm --prefix frontend-updated/frontend-updated run lint
```

This lint command currently targets only `.js`/`.jsx` files; use `npm run typecheck` for TypeScript checking.

## Troubleshooting

| Symptom | Likely cause |
| --- | --- |
| Backend fails at startup with an unresolved placeholder | Export `JWT_SECRET`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` |
| Payment endpoints return 503 | Razorpay key id, key secret or webhook secret is missing |
| SPA receives 401 after a while | JWT expires after 24 hours; log in again |
| CORS error in browser | Add the SPA origin to `CORS_ALLOWED_ORIGINS` |
| Dev frontend calls the wrong port | Check `VITE_API_BASE_URL`; it should point to backend port `8081` for direct runs |
| Compose frontend cannot reach backend | Compose publishes backend on host port `8080`, not `8081` |
| Devanagari invoice text shows `?` | Add the two required font files and rebuild the backend |
| Password reset fails when relay is enabled | Password-reset mail errors propagate if the notification service is unreachable |
