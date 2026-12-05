import { Language } from "../types/product";

export const ENGLISH_LANGUAGE_NAME = "English";

/**
 * Finds the English row in the reference-data language list. The catalog uses
 * its translation overlay as the fixed site-wide display language.
 */
export const findEnglishLanguageId = (languages: Language[] | undefined | null): number | undefined =>
  languages?.find((l) => l.languageName.trim().toLowerCase() === ENGLISH_LANGUAGE_NAME.toLowerCase())?.languageId;

export const isEnglishLanguageName = (languageName: string | undefined | null): boolean =>
  (languageName || "").trim().toLowerCase() === ENGLISH_LANGUAGE_NAME.toLowerCase();
