# Contributing to Bookworm

This file covers working rules for the existing Bookworm monolith and its React SPA. Keep changes inside the current architecture; do not introduce a new service, framework or frontend redesign as part of an unrelated change.

`Bookworm-v2` is a file copy without Git history. Do not initialize Git here unless you are explicitly asked to do so.

## Development setup

1. Install Java 21, Maven, MySQL 8, Node.js 20.19+ or 22.12+, and npm.
2. Copy each `.env.example` to `.env` in `backend v3.0.1/`, `frontend-updated/frontend-updated/` and `bookworm-notification-service/`, then fill in local values.
3. Export backend and notification-service variables in the shell or IDE. Spring Boot does not load `.env` files automatically; Vite does.
4. Never commit `.env`, credentials, Razorpay secrets, upload data, build output or IDE metadata. The root `.gitignore` covers these paths.
5. Follow [Local setup](docs/LOCAL_SETUP.md) for run commands and environment details.

## Project-specific conventions

- Keep the backend Controller → Service → Repository layering. Business rules belong in services, not controllers or frontend code.
- Use `ApiResponse` for JSON endpoints and `PageResponse` for paginated lists.
- Add Bean Validation to request DTOs instead of relying on client-side checks.
- Keep authorization rules in `SecurityConfig` and the user-ownership interceptor. Do not move ownership decisions to the browser.
- Keep payment amounts, signatures and webhook validation on the server. Do not add an unpaid checkout shortcut.
- Use the active frontend at `frontend-updated/frontend-updated/`. Generated archives and runtime data are not source of truth.
- Do not redesign the frontend as part of documentation, configuration or backend work.
- Keep comments concise and factual. Remove commented-out code and stale version references instead of adding more.
- Preserve existing copyright notices, license text, and legally required third-party attribution notices.

## Before opening a pull request

Run all checks from the repository root:

```powershell
mvn -q -f 'backend v3.0.1/pom.xml' clean test
mvn -q -f 'bookworm-notification-service/pom.xml' clean test
npm --prefix frontend-updated/frontend-updated run typecheck
npm --prefix frontend-updated/frontend-updated run build
```

Frontend lint currently targets only `.js`/`.jsx` files; `npm run typecheck` is the TypeScript check.

If behavior changes, update the relevant documentation in the same change:

- [README.md](README.md) for capabilities and quick start
- [Architecture](docs/ARCHITECTURE.md) for design, APIs and workflows
- [Local setup](docs/LOCAL_SETUP.md) for configuration and run instructions
- [Payments](docs/PAYMENTS.md) for Razorpay behavior
- [Docker setup](docs/DOCKER.md) for container startup and ports
- Module READMEs for module-specific commands

## Working in a Git checkout

When the source is maintained in a Git repository:

- Keep pull requests focused and write imperative commit subjects, for example `Fix Razorpay webhook idempotency`.
- Commit source, tests, configuration and documentation together so a fresh checkout builds and matches its docs.
- Do not rewrite published history. Add new commits instead.

## Scope and security

- `uploads/` and `bookworm_data/` are local runtime/content data, not source.
- The notification endpoint is unauthenticated; run the relay only on a trusted network.
- Local database defaults are for isolated development. Supply real secrets and restrictive CORS origins in shared environments.
- Schema changes currently rely on Hibernate `ddl-auto: update`. Be explicit about renames and removals until migrations are introduced.
