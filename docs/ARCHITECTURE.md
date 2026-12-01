# Architecture

This document describes the implementation as it exists in `Bookworm-v2`. It is a source-level reference, not a feature wish list.

## System shape

```text
React SPA (:5173)
    |
    |  /api/v1
    v
Spring Boot backend (:8081)
    |
    |-- Spring MVC controllers
    |-- Services and business rules
    |-- Spring Data JPA repositories
    |-- MySQL (bookworm_db)
    |
    `-- optional POST /api/v1/notifications/email
            v
        Notification service (:8082) -> SMTP
```

In development, Vite proxies `/api` and `/uploads` to `http://localhost:8081`. Outside development the SPA uses `VITE_API_BASE_URL`.

There is one primary Spring Boot application. The notification service is a separate, optional process and does not own application data.

## Backend structure

| Package | Responsibility |
| --- | --- |
| `controller` | REST endpoints, request validation and response mapping |
| `service` / `service.impl` | Business rules: catalog, cart, checkout, fulfillment, royalties, library, admin operations |
| `repository` | Spring Data JPA repositories and a small number of native/tuple queries for admin reports |
| `entity` | JPA entities mapped to uppercase MySQL tables |
| `dto.request` / `dto.response` | Request validation and the `ApiResponse`/`PageResponse` envelopes |
| `security` | JWT filter, Spring Security rules, ownership checks, OAuth2 handlers, rate limiting |
| `config` | CORS, password encoding, admin bootstrap, notification client, scheduled cleanup, web MVC |
| `aspect` | Request logging, service exception logging and slow-service timing |
| `exception` | Exception types and `GlobalExceptionHandler` |

### Request pipeline

1. `RateLimitFilter` applies only to `/api/v1/auth/*` and returns HTTP 429 when a client exceeds the configured per-minute limit.
2. `JwtAuthFilter` reads `Authorization: Bearer <token>`, validates the JWT and loads authorities from the database.
3. `UserOwnershipInterceptor` applies to `/api/v1/users/{userId}/**` and rejects mismatches between the path user and the authenticated user, except for admins.
4. Controllers validate request bodies with Bean Validation.
5. Services enforce business rules and write through repositories.
6. Responses use `ApiResponse { success, message, data, timestamp }`. Paginated endpoints use `PageResponse { content, pageNumber, pageSize, totalElements, totalPages, last }`.

### Error mapping

`GlobalExceptionHandler` maps common exceptions to HTTP responses:

| Condition | Status |
| --- | --- |
| Missing resource | 404 |
| Duplicate resource or payment conflict | 409 |
| Payment verification failure | 400 |
| Payment gateway/configuration failure | 503 |
| Validation error | 400 with field messages |
| Bad credentials | 401 |
| Access denied | 403 |
| Unexpected error | 500 with a generic client message |

Internal messages and stack traces are logged, not returned to clients.

## API surface

All application endpoints are under `/api/v1`.

### Authentication and account

| Base path | Operations |
| --- | --- |
| `/auth` | `POST /register`, `POST /login`, `POST /verify-otp`, `POST /forgot-password`, `POST /reset-password`, `GET /verify-email`, `POST /resend-verification` |
| `/oauth2/**`, `/login/oauth2/**` | Spring OAuth2 login endpoints for Google |

### Catalog and reference data

| Base path | Operations |
| --- | --- |
| `/categories` | List/get categories; admin create/update/soft-deactivate |
| `/subcategories` | List by category or all; admin CRUD |
| `/genres` | List by subcategory or all; admin CRUD |
| `/languages` | List/get; admin CRUD |
| `/products` | Browse with filters and pagination; get; admin create/update/soft-delete |
| `/products/{productId}/translations` | List, upsert and remove translated title/description text |
| `/products/{productId}/stakeholders` | Stakeholder credit attribution CRUD |
| `/products/{productId}/credits` | Free-text credit CRUD tied to a `CreditType` |
| `/products/{productId}/beneficiaries` | Royalty split assignments; replace-all endpoint is admin-only |

### Master data

| Base path | Operations |
| --- | --- |
| `/stakeholders` | Stakeholder master CRUD with soft delete |
| `/credit-types` | Credit type CRUD |
| `/beneficiaries` | Royalty beneficiary CRUD with soft delete |
| `/beneficiary-types` | Preset beneficiary types with default royalty percentage |

### Cart, checkout and payment

| Base path | Operations |
| --- | --- |
| `/users/{userId}/cart` | Get, add, update, remove items and clear cart |
| `/users/{userId}/payments/orders` | Create or reuse a Razorpay order; get status; retry |
| `/users/{userId}/payments/verify` | Verify gateway signature and fulfill the order |
| `/payments/webhook` | Razorpay webhook, authenticated by raw-body HMAC |

### Purchases, rentals, shelf and library

| Base path | Operations |
| --- | --- |
| `/users/{userId}/purchases` | Purchase history, single receipt and PDF invoice download |
| `/users/{userId}/rentals` | Rental history and single receipt |
| `/users/{userId}/shelf` | Purchased, rented and active library grants |
| `/library-packages` | List/get active packages; admin CRUD |
| `/users/{userId}/library` | Subscribe, get active subscription, borrow, return and list active borrows |
| `/users/{userId}/loyalty` | Balance and paginated ledger |

`PurchaseController` and `RentController` are read-only. Transactions are created by payment fulfillment, not by direct checkout POSTs.

### Royalties and administration

| Base path | Operations |
| --- | --- |
| `/beneficiaries/{beneficiaryId}/royalties` | Per-beneficiary ledger and summary, admin-only |
| `/royalty-ledger/by-source/{sourceType}/{sourceReferenceId}` | Distribution for one revenue event, admin-only |
| `/admin/users` | List/get users, change role, activate and deactivate |
| `/admin/transactions` | Cross-user transaction list and revenue summary |
| `/admin/audit-logs` | Paginated audit log read |
| `/admin/uploads/images`, `/admin/uploads/content` | Admin file uploads |
| `/admin/products/bulk-import` | `.xlsx` product import with row-level results |

The notification service exposes a single `POST /api/v1/notifications/email` endpoint.

## Authentication and authorization

- Passwords are hashed with `BCryptPasswordEncoder`.
- JWTs use HMAC SHA-256, carry the user email as subject and a `userId` claim, and expire after 24 hours.
- Roles are database rows in `USER_ROLES`, normally `CUSTOMER` or `ADMIN`. A `ROLE_<name>` authority is derived at runtime.
- `AdminBootstrapConfig` creates the first admin from `ADMIN_EMAIL`/`ADMIN_PASSWORD` when no admin exists.
- Public endpoints include auth, OAuth2, Razorpay webhook, Swagger/OpenAPI, actuator health, `/uploads/**` and public catalog GETs.
- Admin-only rules cover catalog/mutations, master-data mutations, royalties, admin users, transactions, uploads, bulk import and audit logs.
- All other requests require authentication.
- Ownership checks for `/users/{userId}/**` are applied by MVC interceptor, not by a method-security annotation.
- Google OAuth2 validates the ID token server-side, finds or provisions a user by email, issues the normal JWT and redirects to `http://localhost:5173/oauth2/callback` with `token`, `userId`, `email`, `fullName` and `role` as query parameters.
- Login OTP is disabled by default (`bookworm.otp.enabled=false`). When enabled, login returns `otpRequired` first and `/verify-otp` issues the JWT.
- Email verification endpoints exist, but `isEmailVerified` does not gate login.
- CORS origins come from `CORS_ALLOWED_ORIGINS`, defaulting to the two localhost SPA origins.

## Database design

Hibernate uses `spring.jpa.hibernate.ddl-auto: update` in both dev and prod. It adds tables and columns but does not manage renames or removals. There is no migration tool in this project.

| Area | Key tables | Notes |
| --- | --- | --- |
| Identity | `USERS`, `USER_ROLES`, `PASSWORD_RESET_TOKENS`, `EMAIL_VERIFICATION_TOKENS`, `LOGIN_OTPS` | Roles are rows, not Java enums; reset/verification/OTP tokens are single-use with expiry |
| Catalog | `PRODUCT_CATEGORIES`, `PRODUCT_SUBCATEGORIES`, `GENRES`, `LANGUAGES`, `PRODUCTS`, `PRODUCT_TRANSLATIONS` | Products reference a required subcategory and language, plus an optional genre; translations overlay display text only |
| Credits and royalties | `STAKEHOLDERS`, `PRODUCT_STAKEHOLDERS`, `CREDIT_TYPES`, `PRODUCT_CREDITS`, `BENEFICIARIES`, `BENEFICIARY_TYPES`, `PRODUCT_BENEFICIARIES`, `ROYALTY_LEDGER` | Beneficiary splits are per product; ledger rows snapshot names and percentages |
| Cart and commerce | `CART`, `CART_ITEMS`, `PURCHASE_TRANSACTIONS`, `PURCHASE_ITEMS`, `RENT_TRANSACTIONS`, `USER_SHELF` | Cart intent is `PURCHASE` or `RENT`; shelf source is `PURCHASE`, `RENT` or `LIBRARY` |
| Payments | `PAYMENT_ORDERS`, `PAYMENT_ORDER_ITEMS`, `PAYMENT_TRANSACTIONS`, `PAYMENT_WEBHOOK_EVENTS` | Unique keys and pessimistic locks prevent duplicate fulfillment |
| Library | `LIBRARY_PACKAGES`, `USER_LIBRARY_PACKAGES`, `USER_LIBRARY` | One active subscription is enforced in service logic |
| Operations | `LOYALTY_LEDGER`, `AUDIT_LOGS` | Append-only records; loyalty balance is derived by summing entries |

Important enums include `MediaType`, `CartItem.Intent`, `PaymentOrder.Status`, `PaymentTransaction.Status`, `UserShelf.Source`, `UserLibraryPackage.Status`, `RoyaltyLedger.SourceType` and `RoyaltyLedger.PayoutStatus`.

## Core workflows

### Purchase and rental checkout

1. The SPA creates an idempotency key and asks the backend to create an order from the current cart.
2. The backend re-prices every cart line from catalog data, validates availability and ownership eligibility, converts the total to paise and calls Razorpay order creation.
3. The order is persisted with `ATTEMPTED` status, line items and a 15-minute default expiry.
4. The SPA opens Razorpay Checkout using the backend order id and public key id.
5. The SPA sends the gateway result to `/payments/verify`; the backend verifies the HMAC signature before changing any state.
6. Fulfillment creates purchase and/or rental rows, royalty ledger entries, shelf grants and loyalty points, then removes paid cart lines.
7. Purchase fulfillment also emails a receipt with a PDF invoice attachment when mail is available.

See [Payments](PAYMENTS.md) for webhooks, retries and idempotency.

### Library subscription and borrowing

`POST /users/{userId}/library/subscriptions/{libraryPackageId}` activates a `UserLibraryPackage` directly. It does not create a Razorpay order. A priced package creates a `COMPLETED` purchase row for admin reporting, currently linked to the first product in the repository.

Borrowing a library-eligible product requires an active subscription. The backend enforces the package's concurrent-borrow limit, records a `UserLibrary` row, writes a `LIBRARY` royalty using `rentRate × borrowDays`, and grants a shelf entry that expires with the borrow or subscription. Returning a book removes the shelf entry immediately. A scheduled cleanup expires stale subscriptions and borrows every 15 minutes.

### Royalties

Product beneficiary splits define percentages and must total no more than 100. When a purchase, rental or library borrow is recorded, `RoyaltyServiceImpl` allocates the gross amount across the product's beneficiaries and writes append-only `ROYALTY_LEDGER` rows with `UNPAID` status. If a product has no configured split, the service falls back to the first active beneficiary with a 10% default.

Payout status fields exist, but no endpoint transitions them to `PAID`.

### Invoice PDFs

`GET /users/{userId}/purchases/{purchaseTransactionId}/invoice` streams a PDFBox-generated PDF. Ownership is checked before rendering. The renderer uses Noto Sans Devanagari fonts placed in `src/main/resources/fonts/`; without those binaries, Devanagari text is replaced by `?` through a Helvetica fallback. The font setup note is kept in that directory because it includes an upstream license instruction.

### Bulk import

Admin users can upload `.xlsx` files. The importer detects a native Bookworm column layout or a legacy Magento-style export. Rows are processed independently and the response reports per-row success or failure. Legacy package rows create library packages; legacy product rows create or resolve catalog reference data and products.

### Notifications

The backend selects one of two `MailService` beans:

- Local sender, active by default: sends through configured SMTP when `bookworm.mail.enabled=true` (the default), or logs a `[MAIL DISABLED - would send]` line when false.
- Remote relay, active when `BOOKWORM_NOTIFICATION_SERVICE_ENABLED=true`: POSTs `{to, subject, body, attachmentFilename, attachmentContentType, attachmentBase64}` to the notification service.

OTP and verification emails are best-effort. Purchase receipts are best-effort. Password-reset mail is not caught, so an unreachable relay can fail that request. The notification service itself has no Spring Security setup and should be kept on a trusted network.

## Frontend structure

| Area | Implementation |
| --- | --- |
| Entry | `src/main.tsx` -> `src/App.tsx`, with Redux `Provider`, `BrowserRouter` and `react-hot-toast` |
| Routing | `src/routes/AppRoutes.tsx`; pages are lazy-loaded with a `Skeleton` fallback |
| Guards | `ProtectedRoute` redirects unauthenticated users to `/login`; `adminOnly` redirects non-admins to `/` |
| State | Redux Toolkit slices: `auth`, `cart`, `ui`; no React Query or SWR |
| Data access | `src/api/client.ts` (Axios), `src/api/endpoints.ts`, `src/services/*`, `useFetch`, `useFetchById` |
| Session | `sessionStorage` keys `token` and `user`; no `localStorage` persistence |
| Styling | Tailwind CSS v4 utility classes, shared primitives in `src/components/ui/`, layouts in `src/components/layout/` |

### Customer routes

`/`, `/products`, `/library`, `/library/subscribe/:libraryPackageId`, `/cart`, `/transaction`, `/payment`, `/success`, `/shelf`, `/orders`, `/my-library`, plus auth pages `/login`, `/register`, `/forgot-password`, `/reset-password`, `/verify-email` and `/oauth2/callback`.

### Admin routes

`/admin/dashboard`, `/admin/products`, `/admin/add-product`, `/admin/users`, `/admin/transactions`, `/admin/royalties`, `/admin/beneficiaries` and `/admin/audit-logs`.

### Frontend implementation notes

- `ProductsPage` filters and paginates the catalog, shows an active-subscription badge and can borrow library-eligible products.
- `TransactionPage` chooses purchase/rent intent and rent duration.
- `PaymentPage` generates an idempotency key, opens Razorpay Checkout, posts the result to `/verify`, refreshes the cart and navigates to `/success`; dismissal leaves the cart intact and **Retry Payment** reuses the order.
- `SubscribeConfirmPage` calls the library subscription endpoint directly; it has no Razorpay step.
- `RoyaltiesPage` displays ledger rows with payout status hardcoded to `Paid`; there is no mark-paid action.
- Endpoint constants for product credits and stakeholders exist, but no frontend page uses them.
- `tsconfig.json` sets `strict: false` and declares an `@/*` path alias; Vite config does not define a matching alias.
- `eslint.config.js` targets only `.js`/`.jsx` files.
- There is no frontend test script or test/spec file.

## Implementation boundaries

Do not describe the following as active features without changing the code first:

- Wishlist or reviews/ratings
- Royalty payout execution
- Loyalty points redemption
- Refunds or payment cancellation
- Frontend handling of Razorpay webhooks
- Direct purchase/rent creation endpoints
- Admin mark-as-paid workflow for royalties
- Frontend credits/stakeholder management UI
- Email-verification-gated login
