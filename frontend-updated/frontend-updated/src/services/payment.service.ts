import api from "../api/client";
import { API_ENDPOINTS } from "../api/endpoints";
import { PaymentOrderResponse, PaymentVerificationResponse } from "../types/payment";

const CHECKOUT_SCRIPT_URL = "https://checkout.razorpay.com/v1/checkout.js";
let checkoutScript: Promise<void> | null = null;

export const createPaymentOrderAPI = (userId: number, idempotencyKey: string) =>
  api.post<PaymentOrderResponse>(API_ENDPOINTS.PAYMENTS.ORDERS(userId), { idempotencyKey });

export const verifyPaymentAPI = (
  userId: number,
  payload: {
    paymentOrderId: number;
    razorpayPaymentId: string;
    razorpaySignature: string;
  }
) => api.post<PaymentVerificationResponse>(API_ENDPOINTS.PAYMENTS.VERIFY(userId), payload);

export const retryPaymentOrderAPI = (userId: number, paymentOrderId: number) =>
  api.post<PaymentOrderResponse>(API_ENDPOINTS.PAYMENTS.RETRY(userId, paymentOrderId));

export function loadRazorpayCheckout(): Promise<void> {
  if (window.Razorpay) {
    return Promise.resolve();
  }
  if (checkoutScript) {
    return checkoutScript;
  }

  checkoutScript = new Promise<void>((resolve, reject) => {
    const script = document.createElement("script");
    script.src = CHECKOUT_SCRIPT_URL;
    script.async = true;
    script.onload = () => resolve();
    script.onerror = () => {
      checkoutScript = null;
      reject(new Error("Unable to load the payment gateway. Check your connection and try again."));
    };
    document.body.appendChild(script);
  });

  return checkoutScript;
}
