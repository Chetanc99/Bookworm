import { useSelector, useDispatch } from "react-redux";
import { RootState, AppDispatch } from "../store";
import { setCartItems, clearCartState } from "../store/slices/cartSlice";
import { UICartItem } from "../types/cart";

export function useCart() {
  const dispatch = useDispatch<AppDispatch>();
  const { items } = useSelector((state: RootState) => state.cart);

  const updateItems = (cartItems: UICartItem[]) => {
    dispatch(setCartItems(cartItems));
  };

  const clear = () => {
    dispatch(clearCartState());
  };

  const purchaseTotal = items
    .filter((item) => item.intent !== "RENT")
    .reduce((sum, b) => sum + b.price, 0);

  const rentalTotal = items
    .filter((item) => item.intent === "RENT")
    .reduce((sum, item) => sum + item.price, 0);

  return {
    items,
    itemCount: items.length,
    purchaseTotal,
    rentalTotal,
    updateItems,
    clear,
  };
}
