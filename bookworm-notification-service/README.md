# Bookworm notification service

Optional Spring Boot mail relay on port `8082`. The backend uses its local mail sender unless `BOOKWORM_NOTIFICATION_SERVICE_ENABLED=true` is set in the backend environment.

## Run locally

```powershell
Copy-Item .env.example .env
```

Export the variables into the shell or IDE before starting; Spring Boot does not load `.env` files automatically.

```powershell
mvn spring-boot:run
```

`NOTIFICATION_MAIL_ENABLED` defaults to `false`, so requests are logged without contacting SMTP. Set it to `true` and provide the SMTP variables from `.env.example` to deliver mail.

## API

The service exposes one endpoint:

```text
POST /api/v1/notifications/email
```

Request fields:

| Field | Requirement |
| --- | --- |
| `to` | Required, valid email |
| `subject` | Required |
| `body` | Required |
| `attachmentFilename`, `attachmentContentType`, `attachmentBase64` | Optional, but required together |

Responses use the same envelope as the backend: `{ success, message, data, timestamp }`. When mail is disabled, the service still reports success after logging the request.

This endpoint has no authentication. Keep the service on a trusted network.

In Docker, this service runs behind the `notifications` Compose profile. See the root [Docker setup](../docs/DOCKER.md).

## Backend integration

Set these in the backend environment:

```powershell
$env:BOOKWORM_NOTIFICATION_SERVICE_ENABLED = "true"
$env:BOOKWORM_NOTIFICATION_BASE_URL = "http://localhost:8082"
```

The backend posts Base64-encoded attachments and expects `{ success, message }` in return. OTP, verification and receipt emails are best-effort; password-reset mail errors propagate if the relay is unreachable.

## Check

```powershell
mvn -q clean test
```

See the [root README](../README.md), [local setup](../docs/LOCAL_SETUP.md) and [architecture](../docs/ARCHITECTURE.md) for the full system context.
