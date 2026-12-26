# purchaseinvoice — details

## Create flow (`PurchaseInvoiceService.create`)

1. `PurchaseInvoicePreparationService.prepareForCreate`, in order:
   - items non-empty, `series_code`, `voucher_date` present (400);
   - `supplier_invoice_no` trimmed (> 50 → 400); create needs both `supplier_invoice_no` and `supplier_invoice_date` (422, the schema leaves them optional so preview can run while typing); `supplier_invoice_date > voucher_date` → 422 (preview too);
   - `tds_pct` outside 0–100 → 400; `due_days < 0` → 400; `due_date = voucher_date + due_days`;
   - party (`PurchaseInvoicePartyResolver`): ledger must sit under **Sundry Creditors** or **Cash in Hand** (incl. sub-groups) → else 422. Place of supply = first 2 digits of the party GSTIN when they are a known state `gst_code` (source `GSTIN`), else the ledger address state (source `LEDGER`), else 422. Inter-state = differs from `shops.state_code`'s `gst_code` (422 when the shop has no state);
   - dispatch (`PurchaseInvoiceDispatchResolver`): broker/transport names read from the masters (404 when unknown); `lr_no` ≤ 100, `bale_no` ≤ 50 (blank → null, over-length → 400);
   - items (`PurchaseInvoiceItemResolver`): snapshot name, HSN + GST/cess from the commodity (422 if none), factory name, primary + alternate UOM codes; line `bale_no` defaults to the header `bale_no`. `quantity > 0`, `alternate_quantity ≥ 0`, `rate ≥ 0`, discount 0–100 (400). Rate basis null → `PRIMARY`; `ALTERNATE` needs an item alternate UOM and `alternate_quantity > 0` (422). `alternate_quantity` is never derived from the conversion factor — it stays null when not sent;
   - net must be > 0 (400);
   - ledgers (`PurchaseInvoiceLedgerResolver`), see below;
   - duplicate: an ACTIVE bill with the same party, financial year (of the voucher date) and case-insensitive `supplier_invoice_no` → 422.
2. `PurchaseInvoiceCalculator`: billing qty = `quantity` (PRIMARY) or `alternate_quantity` (ALTERNATE), then the sales `InvoiceCalculator` unchanged: gross = qty × rate; discount = gross × pct (2dp); taxable = gross − discount; GST summed unrounded per slab, rounded once per tax row (CGST+SGST at half rate, or IGST); cess per cess rate; net rounded to the rupee, `round_off` signed (net − exact). TDS = round(taxable total × tds_pct / 100, 2) when `tds_pct > 0`; payable = net − TDS.
3. `PurchaseInvoicePostingBuilder` (asserts Dr == Cr):
   - Dr purchase ledgers (grouped per ledger) = taxable;
   - Dr each input tax row (CGST/SGST/IGST per slab, CESS);
   - round-off: Dr when net was rounded up (`round_off > 0`), Cr when rounded down;
   - Cr party = payable; Cr TDS ledger = TDS.
4. `VoucherPostingService.post` (type PURCHASE + series; checks the voucher date is in the JWT financial year) allocates the voucher number; `PurchaseInvoicePersistenceService` writes header/items/taxes (a race past the duplicate check hits `uk_purchase_invoice_supplier_invoice` and is rethrown as the same 422); `PurchaseStockService` writes one `PURCHASE` stock row per line and updates `stock_item_master.purchase_price`.

### Posting example — inter-state bill with TDS

Shop in Maharashtra, supplier GSTIN `24…` (Gujarat). One line: 10 pcs / 55 m silk saree, rate ₹100 per meter (ALTERNATE), GST 5 %, TDS 0.1 %.
Taxable 5,500.00 · IGST 275.00 · net 5,775.00 (round-off 0) · TDS 5.50 · payable 5,769.50.

| Ledger | Dr | Cr |
|---|---|---|
| Purchase IGST 5 % (OUT_STATE setting) | 5,500.00 | |
| Input IGST 5 % | 275.00 | |
| Surat Silk Mills (party) | | 5,769.50 |
| TDS Payable (general `tds_ledger_id`) | | 5.50 |

## Ledger resolution

- Purchase type `IN_STATE` / `OUT_STATE` × line GST rate → `purchase_ledger_setting_master` (purchase + CGST/SGST/IGST ledgers); missing → 422 "Configure a … purchase ledger for GST x%".
- `purchase_ledger_id` (whole bill, 404 when the ledger does not exist) replaces only the purchase ledger; tax ledgers still come from the setting, so a GST-bearing line still needs a setting for its rate.
- CESS → general `input_cess_ledger_id` (422 when cess > 0 and not configured).
- Round-off → general `round_off_ledger_id`, required only when `round_off ≠ 0` (same rule as sales; 422).
- TDS → general `tds_ledger_id`, required when `tds_pct > 0` (422).

## Stock and purchase price

- `stock_ledger` row per line: `in_qty = quantity` (primary UOM), `in_alt_qty = alternate_quantity` (0 when null), `in_rate = taxable / quantity` (4dp), `in_value = taxable`, `transaction_date = voucher_date`.
- `purchase_price` = that line's `in_rate` rounded to 2dp (the master column is `NUMERIC(14,2)`); when an item repeats on one bill the last line wins.

## Preview

Runs the same preparation minus the supplier invoice requirement and the duplicate check; `voucher_no` is a peek at the series' next number (or the manual number); nothing is reserved (`SeriesFyMissingException` 422 when the series/FY does not exist).

## Data

Migration `V25__create_purchase_invoice_tables.sql`: `purchase_invoice`, `purchase_invoice_item`, `purchase_invoice_tax`, each with a shop isolation policy (FORCE RLS via the V24 helper). Unique `voucher_id`, `(shop_code, series_id, financial_year, voucher_no)`, and partial unique `(shop_code, party_ledger_id, financial_year, lower(supplier_invoice_no)) WHERE status = 'ACTIVE'`. Items store per-line CGST/SGST/IGST/cess amounts, so `getById` reads them back instead of re-deriving. `cancelled_at`/`cancel_reason` exist but are unused in v1.

## Purchase Register queries

- One `PurchaseInvoiceRegisterFilter` feeds `findPage`, `count` and `totals`, so the footer always equals the sum of every row in the range.
- Search: `SUPPLIER_INVOICE_NO` / `PARTY_NAME` / `GSTIN` use `ILIKE '%text%'` with `%`, `_`, `\` escaped; `VOUCHER_NO` is an exact `voucher_no` match for digits-only text, otherwise `voucher_display ILIKE`. Blank text is ignored.
- Known gap (pre-existing, voucher module): `uk_voucher_number` (V15) is per voucher type, so two PURCHASE series cannot both issue voucher no. 1.
- Sort keys are validated in `PurchaseInvoiceQueryService` against `PurchaseInvoiceRegisterRepository.SORTABLE_PROPERTIES` (400 otherwise); the repository assumes an already-validated sort.

## Known deviations / follow-ups

- `PurchaseInvoice`, `PurchaseInvoiceItem` and `PurchaseInvoiceTax` are plain records and do not extend `ShopAwareEntity` (same as `salesinvoice/`); `shop_code` comes from the DB column default and isolation from RLS.
- Purchase reuses `salesinvoice/`'s `InvoiceCalculator` and `StockLedger`/`StockLedgerRepository` directly. Candidate for extraction into a shared invoice-core module.
