import api from "../api/client";
import { API_ENDPOINTS } from "../api/endpoints";
import {
  ProductBeneficiaryResponse,
  ProductBeneficiaryLine,
  ProductTranslationResponse,
} from "../types/product";

export const getProductBeneficiaries = async (productId: number): Promise<ProductBeneficiaryResponse[]> => {
  const res = await api.get(API_ENDPOINTS.PRODUCTS.BENEFICIARIES(productId));
  return res.data;
};

export const replaceProductBeneficiaries = async (
  productId: number,
  lines: ProductBeneficiaryLine[]
): Promise<ProductBeneficiaryResponse[]> => {
  const res = await api.put(API_ENDPOINTS.PRODUCTS.BENEFICIARIES(productId), lines);
  return res.data;
};

export const getProductTranslations = async (productId: number): Promise<ProductTranslationResponse[]> => {
  const res = await api.get(`/products/${productId}/translations`);
  return res.data;
};

export const upsertProductTranslation = async (
  productId: number,
  payload: { languageId: number; title: string; shortDescription?: string; description?: string }
): Promise<ProductTranslationResponse> => {
  const res = await api.put(`/products/${productId}/translations`, payload);
  return res.data;
};

export const removeProductTranslation = async (productId: number, languageId: number): Promise<void> => {
  await api.delete(`/products/${productId}/translations/${languageId}`);
};
