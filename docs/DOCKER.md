# Docker setup

The root `docker-compose.yml` starts the full local stack:

- MySQL 8
- Spring Boot backend on host port `8081`
- React SPA on host port `3000`
- Optional notification relay on host port `8082`

This is a local/demo setup. It does not include TLS, secrets management, backups or a production-grade database topology.

## 1. Prepare the environment

From the project root:

```powershell
Copy-Item '.env.docker.example' '.env'
```

Edit `.env` and set at least:

```env
DB_PASSWORD=change-me
JWT_SECRET=replace-with-a-long-random-secret
```

For checkout testing, also set Razorpay test values:

```env
RAZORPAY_KEY_ID=rzp_test_your_key_id
RAZORPAY_KEY_SECRET=your_test_secret
RAZORPAY_WEBHOOK_SECRET=your_webhook_secret
VITE_RAZORPAY_KEY_ID=rzp_test_your_key_id
```

Spring Boot variables are passed by Compose directly. Vite variables are build arguments because `VITE_*` values are embedded into the static bundle when the frontend image is built.

## 2. Start the stack

```powershell
docker compose up --build
```

Open:

- SPA: `http://localhost:3000`
- API: `http://localhost:8081/api/v1`
- Swagger: `http://localhost:8081/swagger-ui.html`
- Health: `http://localhost:8081/actuator/health`

Compose waits for MySQL and the backend health checks before starting the frontend.

Uploaded files are stored in the named volume `uploads_data` at `/app/uploads`. MySQL data is stored in `mysql_data`.

## 3. Stop and reset

Stop without deleting data:

```powershell
docker compose down
```

Stop and delete database and upload volumes:

```powershell
docker compose down -v
```

## 4. Optional notification relay

The relay is behind the `notifications` profile and is not started by default.

```powershell
docker compose --profile notifications up --build
```

Enable it in the backend by setting this in `.env`:

```env
BOOKWORM_NOTIFICATION_SERVICE_ENABLED=true
NOTIFICATION_MAIL_ENABLED=false
```

With `NOTIFICATION_MAIL_ENABLED=false`, the relay logs requests without sending email. Set it to `true` and supply `MAIL_USERNAME` / `MAIL_PASSWORD` to deliver mail.

The relay has no authentication and must stay on a trusted network.

## 5. Host ports

Defaults can be changed in `.env`:

| Variable | Default | Maps to |
| --- | --- | --- |
| `BACKEND_HOST_PORT` | `8081` | backend container port `8081` |
| `FRONTEND_HOST_PORT` | `3000` | nginx container port `80` |
| `MYSQL_HOST_PORT` | `3307` | MySQL container port `3306` |
| `NOTIFICATION_HOST_PORT` | `8082` | relay container port `8082` |

If you change `BACKEND_HOST_PORT`, update `VITE_API_BASE_URL` to match the new host port before rebuilding the frontend image.

## 6. Frontend build behavior

`frontend-updated/frontend-updated/Dockerfile` builds the SPA with Node 22 and serves the output with nginx. `nginx.conf` falls back to `index.html` so React Router deep links work.

Because Vite embeds environment values at build time, changing `VITE_API_BASE_URL` or `VITE_RAZORPAY_KEY_ID` requires:

```powershell
docker compose up --build --force-recreate frontend
```

## 7. Legacy backend-only compose

`backend v3.0.1/docker-compose.yml` remains as a backend + MySQL-only demo. It publishes the backend on host port `8080`. For a full-stack start, use the root `docker-compose.yml` instead.

## 8. Troubleshooting

### Backend stays unhealthy and `/actuator/health` returns 503

If `MAIL_USERNAME` and `MAIL_PASSWORD` are empty, Spring Boot's mail health indicator reports `DOWN` and the overall health endpoint returns HTTP 503. The Compose file disables that indicator for local runs by default:

```env
MANAGEMENT_HEALTH_MAIL_ENABLED=false
```

Keep it `false` unless you have valid SMTP credentials and want container health to depend on the mail server.

### Backend exits with `Client id of registration 'google' must not be empty`

Spring Security registers Google OAuth2 at startup, so `GOOGLE_CLIENT_ID` cannot be empty even when Google sign-in is not being tested. The example env file includes harmless local placeholders:

```env
GOOGLE_CLIENT_ID=local-google-client-id
GOOGLE_CLIENT_SECRET=local-google-client-secret
```

After changing these values, recreate the backend container:

```powershell
docker compose up -d --force-recreate backend
docker compose logs backend --tail=80
```

### Host port is already in use

On Windows, WSL may reserve ports such as `3000`, `8081` or `3307` through `wslrelay.exe`. Check the listener:

```powershell
Get-NetTCPConnection -LocalPort 3000 -State Listen -ErrorAction SilentlyContinue |
  Select-Object LocalPort, OwningProcess
Get-Process -Id <OwningProcess>
```

Change the matching host port in `.env`. For example, to move the SPA to `3001`:

```env
FRONTEND_HOST_PORT=3001
CORS_ALLOWED_ORIGINS=http://localhost:3001,http://127.0.0.1:3001,http://localhost:5173,http://127.0.0.1:5173
```

Then restart and open `http://localhost:3001`:

```powershell
docker compose up -d --force-recreate frontend
```

If `BACKEND_HOST_PORT` or `MYSQL_HOST_PORT` changes, update `VITE_API_BASE_URL` to match the backend host port and rebuild the frontend image before recreating it:

```powershell
docker compose up --build --force-recreate frontend
```

Container-to-container addresses are unaffected by these host port changes; the backend still reaches MySQL at `mysql:3306`.
