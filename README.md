# Bookworm

Bookworm is a digital literature marketplace with a Spring Boot API and a React single-page app. It handles a catalog of books, audiobooks, video courses and podcasts; cart-based purchases and rentals through Razorpay; library packages with borrowing; royalty attribution; and administrative catalog and user management.

The backend is a single monolithic Spring Boot application. A separate, optional notification service exists only as a mail relay and is disabled by default.

## Modules

| Path | Stack | Role |
| --- | --- | --- |
| `backend v3.0.1/` | Spring Boot 4.0.0, Java 21, Maven, MySQL, JWT | REST API on port `8081`; owns business logic and persistence |
| `frontend-updated/frontend-updated/` | React 19, Vite 7, TypeScript, Redux Toolkit | Customer and admin SPA on port `5173` |
| `bookworm-notification-service/` | Spring Boot 4.0.0, Java 21, Maven | Optional SMTP relay on port `8082`; not required to run the app |

`uploads/` and `bookworm_data/` are runtime storage paths, not source. They are covered by the root `.gitignore` when this tree is used in a Git checkout.

## Architecture at a glance

```text
Browser (React SPA, :5173)
    |  /api/v1 via Vite dev proxy, or VITE_API_BASE_URL
    v
Spring Boot backend (:8081)
    |  Controller -> Service -> Repository -> MySQL
    |
    +-- optional POST /api/v1/notifications/email
            v
        Notification service (:8082) -> SMTP
```

The backend exposes REST endpoints under `/api/v1`. The SPA handles presentation and does not make gateway or database decisions itself. Payment amounts, signatures and webhook events are verified on the server.

For the full breakdown, see [Architecture](docs/ARCHITECTURE.md).

## Implemented functionality

### Customers

- Browse and filter the catalog by category, genre, language, media type, rentability and keyword.
- View translated titles and descriptions when a display language is selected.
- Add products to a cart with `PURCHASE` or `RENT` intent; rent durations are 7, 14 or 30 days.
- Check out through Razorpay. The backend creates the order, verifies the payment signature and webhook signatures, records transactions, grants shelf access, writes royalties and loyalty points, and clears paid cart items.
- Retry a failed or expired payment order without creating a new Razorpay order.
- View purchased and rented items on the shelf, with expiry dates for rentals.
- Download PDF invoices for purchases.
- Subscribe to a library package, borrow library-eligible products and return them.
- View purchase/rental history, loyalty balance and ledger.
- Register, log in with email/password, reset a password, verify email, and sign in with Google OAuth2 when configured.

### Administrators

- Manage categories, subcategories, genres, languages, beneficiaries, beneficiary types, stakeholders and credit types.
- Create and edit products, translations, stakeholder credits and royalty beneficiary splits.
- Import products from `.xlsx` files, including a legacy Magento-style export format.
- Manage users, roles, activation state, transactions, audit logs and royalty ledgers.
- Upload cover images and content files.

### Scope notes

These details are part of the current implementation and should not be documented as missing or as future features:

- Cart checkout supports purchases and rentals only. Library packages are not paid through Razorpay; `POST /api/v1/users/{userId}/library/subscriptions/{libraryPackageId}` activates a subscription directly. If the package has a price, the backend records a `COMPLETED` purchase row for admin tracking, linked to the first product returned by the repository.
- There is no wishlist or review/rating feature.
- Royalty ledger rows record accruals. There is no payout execution workflow even though payout-status fields exist.
- Loyalty points are earned on purchases. Points redemption is not implemented.
- `CANCELLED` and `REFUNDED` values exist in payment enums, but no code path currently sets them. Refunds are not implemented.
- Both dev and prod profiles use `spring.jpa.hibernate.ddl-auto: update`. There is no Flyway or Liquibase migration setup.

## Quick start

### Prerequisites

- Java 21 and Maven
- MySQL 8, or Docker for the local compose setup
- Node.js 20.19+ or 22.12+, with npm
- Razorpay test-mode keys for checkout work

### Configuration

Copy the example environment files:

```powershell
Copy-Item 'backend v3.0.1/.env.example' 'backend v3.0.1/.env'
Copy-Item 'frontend-updated/frontend-updated/.env.example' 'frontend-updated/frontend-updated/.env'
Copy-Item 'bookworm-notification-service/.env.example' 'bookworm-notification-service/.env'
```

Important: Vite loads the frontend `.env` automatically, but Spring Boot does **not** load `.env` files. Export backend variables in the shell or configure them in your IDE before starting the backend. Never commit real `.env` values.

See [Local setup](docs/LOCAL_SETUP.md) for the full variable list, defaults, database setup, Docker note and font setup.

### Run the application

```powershell
# Backend, from backend v3.0.1/
mvn spring-boot:run

# Frontend, from frontend-updated/frontend-updated/
npm install
npm run dev
```

API docs: `http://localhost:8081/swagger-ui.html`
Health check: `http://localhost:8081/actuator/health`
SPA: `http://localhost:5173`

The optional notification relay is started from `bookworm-notification-service/` with `mvn spring-boot:run`, and must be explicitly enabled in the backend with `BOOKWORM_NOTIFICATION_SERVICE_ENABLED=true`.

For a full Docker stack, copy `.env.docker.example` to `.env` in the project root and run `docker compose up --build`. This starts MySQL, the backend on host port `8081` and the SPA on host port `3000`. The optional notification relay is available behind the `notifications` profile. See [Docker setup](docs/DOCKER.md).

## Verify changes

Run from the repository root:

```powershell
mvn -q -f 'backend v3.0.1/pom.xml' clean test
mvn -q -f 'bookworm-notification-service/pom.xml' clean test
npm --prefix frontend-updated/frontend-updated run typecheck
npm --prefix frontend-updated/frontend-updated run build
```

`npm run lint` in the frontend currently checks only `.js`/`.jsx` files; it does not type-check or lint `.ts`/`.tsx` sources. Use `npm run typecheck` for TypeScript.

## Documentation

- [Architecture](docs/ARCHITECTURE.md) â€” modules, API surface, data model, security and workflows
- [Local setup](docs/LOCAL_SETUP.md) â€” environment variables, database, fonts and troubleshooting
- [Payments](docs/PAYMENTS.md) â€” Razorpay order creation, verification, webhooks and retries
- [Docker setup](docs/DOCKER.md) â€” full local stack with Compose
- [Contributing](CONTRIBUTING.md) â€” project-specific development rules
- [Maintainer](AUTHORS.md) â€” current maintainer identity

## Provenance

`Bookworm-v2` is a file copy without Git history. The documentation separates two kinds of work:

- **Existing project functionality** â€” the catalog, authentication, cart, Razorpay checkout, library borrowing, royalties, admin tools, bulk import, invoices and optional notification relay described above.
- **Maintainer changes present in this copy** â€” the verified Razorpay checkout work and repository cleanup already applied to the source copy, plus the author/contributor metadata cleanup in this copy. Those changes are described here as current implementation details, not attributed to earlier contributors.
