import React, { useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import { CreditCard, Lock, ShieldCheck } from "lucide-react";
import { useAuth } from "../../hooks/useAuth";
import { useCart } from "../../hooks/useCart";
import { getCartAPI } from "../../services/cart.service";
import {
  createPaymentOrderAPI,
  loadRazorpayCheckout,
  retryPaymentOrderAPI,
  verifyPaymentAPI,
} from "../../services/payment.service";
import { resolveFileUrl } from "../../api/client";
import { UICartItem } from "../../types/cart";
import { PaymentOrderResponse, RazorpayPaymentResult } from "../../types/payment";
import { Button } from "../../components/ui/Button";
import toast from "react-hot-toast";

const newIdempotencyKey = () =>
  typeof crypto.randomUUID === "function"
    ? crypto.randomUUID()
    : `${Date.now()}-${Math.random().toString(36).slice(2)}`;

export const PaymentPage: React.FC = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const { items, purchaseTotal, rentalTotal, updateItems } = useCart();
  const [isLoading, setIsLoading] = useState(false);
  const [paymentOrder, setPaymentOrder] = useState<PaymentOrderResponse | null>(null);
  const verifying = useRef(false);

  const amountToPay = purchaseTotal + rentalTotal;

  const refreshCart = async () => {
    if (!user?.userId) return;
    const response = await getCartAPI(user.userId);
    const remaining: UICartItem[] = (response.data?.items || []).map((item) => ({
      cartItemId: item.cartItemId,
      id: item.productId,
      name: item.productTitle,
      image: resolveFileUrl(item.coverImage),
      price: Number(item.lineTotal || 0),
      intent: item.intent,
      rentDays: item.rentDays,
      rentable: false,
      rentPerDay: 0,
      minRentDays: 1,
    }));
    updateItems(remaining);
  };

  const completePayment = async (
    order: PaymentOrderResponse,
    result: RazorpayPaymentResult
  ) => {
    if (!user?.userId || verifying.current) return;
    verifying.current = true;
    setIsLoading(true);
    try {
      const verification = await verifyPaymentAPI(user.userId, {
        paymentOrderId: order.paymentOrderId,
        razorpayPaymentId: result.razorpay_payment_id,
        razorpaySignature: result.razorpay_signature,
      });
      await refreshCart();
      setPaymentOrder(null);
      toast.success("Payment completed successfully!");
      navigate(`/success?orderId=${verification.data?.paymentOrderId ?? order.paymentOrderId}`);
    } catch (error: any) {
      toast.error(error.message || "Payment verification failed. Please try again.");
      setPaymentOrder(order);
    } finally {
      verifying.current = false;
      setIsLoading(false);
    }
  };

  const openCheckout = async (order: PaymentOrderResponse) => {
    if (!user?.userId) {
      toast.error("User session expired. Please sign in again.");
      return;
    }
    try {
      await loadRazorpayCheckout();
      const key = order.keyId || import.meta.env.VITE_RAZORPAY_KEY_ID;
      if (!key) {
        toast.error("Payment gateway is not configured.");
        return;
      }

      const Razorpay = window.Razorpay;
      if (!Razorpay) {
        toast.error("Payment gateway is unavailable. Please try again.");
        return;
      }

      const razorpay = new Razorpay({
        key,
        amount: order.amountPaise,
        currency: order.currency,
        name: "Bookworm",
        description: `Order ${order.paymentOrderId}`,
        order_id: order.razorpayOrderId,
        prefill: { name: user.fullName, email: user.email },
        theme: { color: "#f59e0b" },
        handler: (result) => {
          void completePayment(order, result);
        },
        modal: {
          ondismiss: () => {
            setIsLoading(false);
            toast.error("Payment was cancelled. Your items are still in the cart.");
          },
        },
      });
      razorpay.open();
    } catch (error: any) {
      toast.error(error.message || "Unable to open the payment gateway.");
    } finally {
      setIsLoading(false);
    }
  };

  const handlePayment = async (event: React.FormEvent) => {
    event.preventDefault();
    if (!user?.userId) {
      toast.error("User session expired. Please sign in again.");
      return;
    }
    if (items.length === 0) {
      toast.error("Your cart is empty.");
      return;
    }

    setIsLoading(true);
    try {
      let order = paymentOrder;
      if (!order) {
        const created = await createPaymentOrderAPI(user.userId, newIdempotencyKey());
        order = created.data;
        setPaymentOrder(order);
      }
      await openCheckout(order);
    } catch (error: any) {
      toast.error(error.message || "Unable to start payment. Please try again.");
      setIsLoading(false);
    }
  };

  const handleRetry = async () => {
    if (!user?.userId || !paymentOrder) return;
    setIsLoading(true);
    try {
      const response = await retryPaymentOrderAPI(user.userId, paymentOrder.paymentOrderId);
      setPaymentOrder(response.data);
      await openCheckout(response.data);
    } catch (error: any) {
      toast.error(error.message || "Unable to retry payment.");
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FDFCFB] dark:bg-slate-950 py-12 flex items-center justify-center p-4">
      <div className="w-full max-w-md bg-white dark:bg-slate-900 border border-slate-100 dark:border-slate-800 rounded-3xl p-8 shadow-2xl space-y-6">
        <div className="text-center space-y-2">
          <div className="w-12 h-12 rounded-2xl bg-amber-500/10 text-amber-500 flex items-center justify-center mx-auto">
            <Lock size={24} />
          </div>
          <h2 className="text-2xl font-serif font-bold text-slate-900 dark:text-white">
            Secure Checkout
          </h2>
          <p className="text-xs text-slate-500 dark:text-slate-400 uppercase tracking-widest">
            Total Amount Due
          </p>
          <p className="text-3xl font-serif font-bold text-amber-500">
            ₹{(paymentOrder?.amount ?? amountToPay).toLocaleString("en-IN")}
          </p>
        </div>

        <div className="rounded-2xl border border-slate-100 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800">
          {(paymentOrder?.items ?? []).map((line) => (
            <div key={`${line.productId}-${line.kind}`} className="flex justify-between gap-4 px-4 py-3 text-sm">
              <span className="text-slate-600 dark:text-slate-300">
                {line.productTitle}
                {line.kind === "RENT" && ` · ${line.rentDays} days`}
              </span>
              <span className="font-semibold text-slate-900 dark:text-white">
                ₹{line.amount.toLocaleString("en-IN")}
              </span>
            </div>
          ))}
          {!paymentOrder && items.map((item) => (
            <div key={item.cartItemId} className="flex justify-between gap-4 px-4 py-3 text-sm">
              <span className="text-slate-600 dark:text-slate-300">{item.name}</span>
              <span className="font-semibold text-slate-900 dark:text-white">
                ₹{item.price.toLocaleString("en-IN")}
              </span>
            </div>
          ))}
        </div>

        <div className="flex items-center justify-center gap-2 text-xs text-slate-500 dark:text-slate-400">
          <ShieldCheck size={16} className="text-emerald-500" />
          Payments are processed securely by Razorpay. Card and UPI details never reach Bookworm.
        </div>

        <form onSubmit={handlePayment} className="space-y-3">
          <Button
            type="submit"
            variant="gold"
            size="lg"
            className="w-full"
            isLoading={isLoading}
            rightIcon={<CreditCard size={18} />}
          >
            {paymentOrder ? "Continue Payment" : "Pay Securely"}
          </Button>
          {paymentOrder && paymentOrder.status !== "PAID" && (
            <Button type="button" variant="outline" size="lg" className="w-full" onClick={handleRetry}>
              Retry Payment
            </Button>
          )}
        </form>
      </div>
    </div>
  );
};
