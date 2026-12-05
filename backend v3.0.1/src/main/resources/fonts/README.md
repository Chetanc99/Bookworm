# Invoice PDF fonts

`InvoicePdfRenderer` uses these two classpath resources to render Unicode/Devanagari
(Marathi, Hindi, Konkani) invoice text instead of falling back to `?` placeholders:

- `NotoSansDevanagari-Regular.ttf`
- `NotoSansDevanagari-Bold.ttf`

The font binaries are not included in the repository. To enable proper rendering:

1. Download "Noto Sans Devanagari" from
   https://fonts.google.com/noto/specimen/Noto+Sans+Devanagari
2. Copy the Regular and Bold static `.ttf` files into this directory using the exact
   filenames above. Review and retain the font's upstream license notice when adding them.
3. Rebuild the backend so the files are bundled into the application jar.

Without the fonts, invoice rendering falls back to Helvetica with non-Latin characters
replaced by `?`. The application continues to work; only Devanagari text is affected.
