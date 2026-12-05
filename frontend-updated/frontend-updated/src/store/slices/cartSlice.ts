import { createSlice, PayloadAction } from "@reduxjs/toolkit";
import { UICartItem } from "../../types/cart";

interface CartState {
  items: UICartItem[];
}

const initialState: CartState = {
  items: [],
};

const cartSlice = createSlice({
  name: "cart",
  initialState,
  reducers: {
    setCartItems: (state, action: PayloadAction<UICartItem[]>) => {
      state.items = action.payload;
    },
    clearCartState: (state) => {
      state.items = [];
    },
  },
});

export const { setCartItems, clearCartState } = cartSlice.actions;
export default cartSlice.reducer;
