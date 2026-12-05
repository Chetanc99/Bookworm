# Bookworm frontend

React 19 + Vite 7 + TypeScript single-page app for the Bookworm store. It calls the Spring Boot API in `../../backend v3.0.1` and uses Razorpay Checkout for cart purchase/rental payments.

## Setup

```powershell
Copy-Item .env.example .env
npm install
npm run dev
```

Vite loads `.env` automatically.

| Variable | Default | Description |
| --- | --- | --- |
| `VITE_API_BASE_URL` | `http://localhost:8081/api/v1` | Backend API base URL |
| `VITE_RAZORPAY_KEY_ID` | — | Razorpay test key id; never put the secret here |

The dev server runs on `http://localhost:5173` and proxies `/api` and `/uploads` to backend port `8081`.

For container startup, use the root [Docker setup](../../docs/DOCKER.md). Vite values are embedded at image build time and are passed as Compose build arguments.

## Structure

- `src/routes/` — route table and `ProtectedRoute`
- `src/pages/customer/` — storefront, cart, transaction, payment, shelf, orders and library pages
- `src/pages/admin/` — product, user, transaction, royalty, beneficiary and audit pages
- `src/components/` — shared UI primitives, layouts and product components
- `src/hooks/` — `useFetch`, `useFetchById`, `useAuth`, `useCart`, `useOwnershipMap`
- `src/services/` — API calls grouped by domain
- `src/store/` — Redux Toolkit slices: `auth`, `cart`, `ui`

Session state is stored in `sessionStorage`, not `localStorage`. Data fetching uses Axios plus the custom hooks and services; there is no React Query or SWR.

## Checkout behavior

`PaymentPage` creates an order through the backend, opens Razorpay Checkout with the backend order id, then sends the gateway result back to the backend for HMAC verification. Access is granted only after the backend confirms payment.

Dismissing the modal leaves the cart intact; **Retry Payment** reopens the same order. Library package subscriptions are activated directly and do not use Razorpay Checkout.

See [root README](../../README.md), [architecture](../../docs/ARCHITECTURE.md) and [payment docs](../../docs/PAYMENTS.md) for the full flow and webhook setup.

## Checks

```powershell
npm run typecheck
npm run build
```

`npm run lint` currently checks only `.js`/`.jsx` files. There is no frontend test script.
