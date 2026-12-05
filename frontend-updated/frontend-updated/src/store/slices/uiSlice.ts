import { createSlice, PayloadAction } from "@reduxjs/toolkit";

interface UIState {
  ownershipWarningBookName: string | null;
  cartModalMessage: string | null;
}

const initialState: UIState = {
  ownershipWarningBookName: null,
  cartModalMessage: null,
};

const uiSlice = createSlice({
  name: "ui",
  initialState,
  reducers: {
    setOwnershipWarning: (state, action: PayloadAction<string | null>) => {
      state.ownershipWarningBookName = action.payload;
    },
    setCartModalMessage: (state, action: PayloadAction<string | null>) => {
      state.cartModalMessage = action.payload;
    },
  },
});

export const { setOwnershipWarning, setCartModalMessage } = uiSlice.actions;
export default uiSlice.reducer;
