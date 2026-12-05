export type PaymentOrderStatus =
  | "CREATED"
  | "ATTEMPTED"
  | "PENDING"
  | "PAID"
  | "FAILED"
  | "EXPIRED"
  | "CANCELLED";

export interface PaymentOrderItemResponse {
  productId: number;
  productTitle: string;
  kind: "PURCHASE" | "RENT";
  rentDays: number | null;
  amount: number;
}

export interface PaymentOrderResponse {
  paymentOrderId: number;
  razorpayOrderId: string;
  keyId: string;
  amountPaise: number;
  amount: number;
  currency: string;
  status: PaymentOrderStatus;
  attemptCount: number;
  expiresAt: string;
  items: PaymentOrderItemResponse[];
}

export interface PaymentVerificationResponse {
  paymentOrderId: number;
  razorpayPaymentId: string;
  status: PaymentOrderStatus;
  purchaseTransactionIds: number[];
  rentTransactionIds: number[];
  loyaltyPointsEarned: number;
}

export interface RazorpayPaymentResult {
  razorpay_payment_id: string;
  razorpay_order_id: string;
  razorpay_signature: string;
}

interface RazorpayOptions {
  key: string;
  amount: number;
  currency: string;
  name: string;
  description: string;
  order_id: string;
  prefill: { name: string; email: string };
  theme: { color: string };
  handler: (result: RazorpayPaymentResult) => void;
  modal: { ondismiss: () => void };
}

interface RazorpayInstance {
  open: () => void;
}

declare global {
  interface Window {
    Razorpay?: new (options: RazorpayOptions) => RazorpayInstance;
  }
}
