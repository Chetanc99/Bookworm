# Razorpay payment integration

This document describes the implemented Razorpay flow for cart **purchase** and **rental** checkout. Library package subscriptions are outside this flow: `POST /api/v1/users/{userId}/library/subscriptions/{libraryPackageId}` activates a subscription directly, without gateway verification.

## Configuration

Backend variables from `backend v3.0.1/.env.example`:

| Variable | Required | Default | Purpose |
| --- | --- | --- | --- |
| `RAZORPAY_KEY_ID` | yes for payments | empty | Test key id; also returned to the SPA in the order response |
| `RAZORPAY_KEY_SECRET` | yes for payments | empty | Server-only secret for order creation and payment signature verification |
| `RAZORPAY_WEBHOOK_SECRET` | yes for webhooks | empty | Server-only secret for raw-body webhook HMAC |
| `RAZORPAY_CURRENCY` | no | `INR` | Checkout currency |
| `RAZORPAY_API_BASE_URL` | no | `https://api.razorpay.com/v1` | Gateway API base URL |
| `RAZORPAY_REQUEST_TIMEOUT` | no | `10s` | Gateway request timeout |
| `RAZORPAY_ORDER_TTL` | no | `15m` | Period during which an order can be paid or reopened |

Frontend variable: `VITE_RAZORPAY_KEY_ID`, the public test key id only. The SPA never receives the key secret or webhook secret.

If credentials are missing, payment endpoints fail with a server error instead of granting access.

## Endpoints

User endpoints require the normal JWT bearer token and are protected by the owning-user interceptor.

| Method | Path | Purpose |
| --- | --- | --- |
| `POST` | `/api/v1/users/{userId}/payments/orders` | Create or reuse an order for the current cart |
| `POST` | `/api/v1/users/{userId}/payments/verify` | Verify gateway signature and fulfill the order |
| `GET` | `/api/v1/users/{userId}/payments/orders/{paymentOrderId}` | Read current order status |
| `POST` | `/api/v1/users/{userId}/payments/orders/{paymentOrderId}/retry` | Reopen a failed or expired order |
| `POST` | `/api/v1/payments/webhook` | Razorpay webhook; authenticated by `X-Razorpay-Signature` |

`PaymentOrder.Status` values are `CREATED`, `ATTEMPTED`, `PENDING`, `PAID`, `FAILED`, `EXPIRED` and `CANCELLED`. In practice, order creation writes `ATTEMPTED`; `CANCELLED` has no code path that sets it.

## Checkout flow

1. `PaymentPage` generates a UUID `idempotencyKey` and posts it to `/payments/orders`.
2. The backend re-prices the cart from catalog data:
   - purchase amount = product price;
   - rental amount = `rentRate × rentDays`.
   Availability, rent eligibility, minimum rental days and acquisition eligibility are checked server-side. Client-supplied totals are ignored.
3. The total is converted to paise and a Razorpay order is created through `RazorpayClient` using HTTP Basic auth. The backend confirms that the amount and currency returned by Razorpay match its own values.
4. The backend persists `PaymentOrder` with status `ATTEMPTED`, line items and an expiry time, then returns the order id, amount, currency and public key id to the SPA.
5. The SPA loads `https://checkout.razorpay.com/v1/checkout.js` and opens Checkout with the backend order id.
6. On gateway success, the SPA posts `paymentOrderId`, `razorpayPaymentId` and `razorpaySignature` to `/payments/verify`. The SPA never marks an order paid itself.
7. The backend locks the order, verifies `HMAC_SHA256(keySecret, razorpayOrderId + "|" + razorpayPaymentId)`, marks it `PAID`, records a `CAPTURED` transaction and fulfills it.
8. If the customer dismisses Checkout, the cart is unchanged. **Retry Payment** reopens the existing order and reuses the same Razorpay order id.

## Fulfillment

Fulfillment is split by cart intent.

**Purchases**

- One `PurchaseTransaction` with payment references.
- One `PurchaseItem` per purchased product with a price snapshot.
- One `ROYALTY_LEDGER` row per beneficiary allocation, source `PURCHASE`.
- Permanent `USER_SHELF` access.
- One loyalty `EARN` entry: `floor(total purchase amount)` points.
- Receipt email with PDF invoice attachment, when mail is available.

**Rentals**

- One `RentTransaction` per rented product, with start/end dates and a rent-rate snapshot.
- Royalty ledger rows with source `RENT`.
- `USER_SHELF` access with an expiry equal to the rental end date.
- No loyalty points.

Paid cart lines are removed after fulfillment. Receipt-mail failures are logged and do not roll back fulfillment.

## Webhooks

Configure a test-mode webhook in the Razorpay dashboard:

```text
https://<your-host>/api/v1/payments/webhook
```

Subscribe to `payment.captured`, `payment.failed`, `payment.pending` and `order.paid`. Put the dashboard webhook secret into `RAZORPAY_WEBHOOK_SECRET`.

The webhook endpoint has no JWT because Razorpay cannot supply one. It verifies HMAC SHA-256 over the **raw request body** using `X-Razorpay-Signature`, then parses the JSON.

| Event | Behavior |
| --- | --- |
| `payment.captured`, `order.paid` | Mark paid, record a captured transaction and fulfill if the order is still payable |
| `payment.failed` | Mark failed and store the gateway error code/description |
| `payment.pending` | Record a pending transaction and leave the order payable |
| Other events | Ignored, but the event id is recorded |

The client verification path and the webhook path both take a pessimistic write lock on the order. Whichever arrives first performs fulfillment; the second sees `PAID` and returns without duplicating transactions, shelf rows or ledger entries.

If processing throws, the webhook event row is deleted so Razorpay can redeliver it. Duplicate successful deliveries are acknowledged without reprocessing.

## Idempotency and retries

- `idempotencyKey` is unique. Reusing it with the same user while the order is still payable returns the same order. Reuse by another user, or after payment/expiry, returns `409`.
- Only one active payable order per user is allowed. This blocks a second checkout while one is in progress; it is not scoped to a specific cart.
- `razorpay_payment_id` is unique in `PAYMENT_TRANSACTIONS`.
- Webhook event ids are primary keys in `PAYMENT_WEBHOOK_EVENTS`.
- Signature failure marks the order `FAILED`, records a failed transaction and performs no fulfillment. The cart remains intact.
- `retry` rejects paid orders and orders that already have a captured transaction. It increments `attemptCount`, clears the failure reason and extends `expiresAt`. It does not create a new Razorpay order.
- A repeated `/verify` call for an already paid order returns the previous verification response without re-fulfilling.

## Payment limitations

These are current implementation boundaries, not omissions in this document:

- No refund or cancellation flow exists. `REFUNDED` and `CANCELLED` are declared enum values but are not written by application code.
- The backend creates Razorpay orders only. It does not call Razorpay capture, fetch or refund APIs.
- Webhook fulfillment trusts the webhook HMAC and order state; it does not separately verify a payment-id signature.
- `PaymentOrder.paidByPaymentId` is transient, so the order entity itself does not retain the gateway payment id after reload. Captured transactions remain the durable source.
- Library package subscriptions do not use this flow. A priced subscription creates a `COMPLETED` purchase row linked to the first product in the repository for admin reporting only.

## Test-mode checklist

1. Use `rzp_test_...` credentials and keep Razorpay in test mode.
2. Put purchasable or rentable products in the cart.
3. Complete checkout with a test payment method and confirm:
   - the success page shows the order reference;
   - paid items leave the cart and appear on the shelf;
   - purchase/rental history contains the Razorpay ids;
   - royalties and loyalty entries are written where expected.
4. Dismiss Checkout mid-payment, then use **Retry Payment** and confirm the same order is reopened.
5. Send an invalid signature to `/verify`; expect `400`, no shelf access and an unchanged cart.
6. Trigger a webhook manually, repeat it, and confirm no duplicate transactions or ledger rows.
7. Inspect `PAYMENT_ORDERS`, `PAYMENT_TRANSACTIONS` and `PAYMENT_WEBHOOK_EVENTS` for consistent statuses.

## Security notes

- Amounts are computed only on the server.
- Gateway order creation uses HTTPS and HTTP Basic auth with the key id/secret.
- Payment signature comparison and webhook signature comparison use constant-time comparison.
- Secrets and stack traces are not returned in API responses.
- CORS allows only the origins configured in `CORS_ALLOWED_ORIGINS`.
- Do not put live keys in local `.env` files.
