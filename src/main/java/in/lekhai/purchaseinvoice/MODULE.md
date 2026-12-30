# purchaseinvoice

Recording a supplier's GST bill as a **Purchase voucher**: it prices the lines by **Rate basis**, books input GST, deducts optional TDS, posts the **Voucher**, freezes a snapshot of the bill, records the stock coming in and refreshes each item's last purchase price. Terms (Purchase voucher, Voucher date, Supplier invoice number, Supplier invoice date, Rate basis, Ledger, Account group) are defined in `CONTEXT.md`.

## Business Goal

One request turns a supplier, a **Voucher date**, a PURCHASE series, the **Supplier invoice number**/**Supplier invoice date** and a list of items into a numbered, balanced, immutable purchase bill. Preview runs the same maths without posting or reserving a voucher number, so the UI never duplicates GST/TDS rules.

## Public API

- `controller/PurchaseInvoiceController` — implements the generated `PurchaseInvoiceApi`: `POST /purchase-invoice` (201), `POST /purchase-invoice/preview`, `GET /purchase-invoice/{id}` (404 when missing), plus the Purchase Register read side: `GET /purchase-invoice` (paged list) and `GET /purchase-invoice/summary` (footer totals).
- `service/PurchaseInvoiceService` — `create`, `preview`, `getById`, all `@ShopContextTransactional`. Create = prepare → `VoucherPostingService.post` (type PURCHASE + series) → persist snapshot → stock-in rows + purchase price, in one transaction.
- `service/PurchaseInvoiceQueryService` — Purchase Register `list` and `summary`, both built from one `PurchaseInvoiceRegisterFilter` (ACTIVE only, `voucher_date` in `[from_date, to_date]` inclusive, optional `series_id`, search on `SUPPLIER_INVOICE_NO`/`VOUCHER_NO`/`PARTY_NAME`/`GSTIN`). Rejects `to_date < from_date` and `size > 100` with 400. Sort whitelist: `voucher_date`, `voucher_no`, `net_amount` (default `voucher_date, voucher_no`, then `series_id, id` as tie-break); anything else is 400.
- `service/PurchaseInvoicePreparationService` — read-only: validate, snapshot masters, calculate, resolve ledgers → `PreparedPurchaseInvoice`. `prepareForCreate` additionally requires supplier invoice no/date and rejects duplicates; `prepareForPreview` tolerates their absence.
- `calc/PurchaseInvoiceCalculator` — pure maths; delegates GST/discount/round-off to the sales `InvoiceCalculator` (fed with the rate-basis billing quantity) and adds TDS + payable (`PurchaseInvoiceModels` holds its value objects).
- `repository/PurchaseInvoiceRegisterRepository` — `NamedParameterJdbcTemplate` queries (page, count, totals). Shop isolation is RLS, no manual `shop_code`.
- `mapper/PurchaseInvoiceMapper` — stored rows (create + get) and `PreparedPurchaseInvoice` (preview) → contract responses. `mapper/PurchaseInvoiceRegisterMapper` — register rows/totals → contract.
- `entity/*` — `PurchaseInvoice`, `PurchaseInvoiceItem`, `PurchaseInvoiceTax` (immutable records with `withId`). Stock rows reuse `salesinvoice/entity/StockLedger`.

## Dependencies

`voucher/` (`VoucherPostingService`, PURCHASE series), `salesinvoice/` (`InvoiceCalculator`, `StockLedger` + `StockLedgerRepository`), `core/account_master/` (ledgers, account groups, purchase/general ledger settings, states, broker, transport), `core/inventory_master/` (stock item, commodity, UOM, factory; `StockItemRepository.updatePurchasePrice`), `core/domain/shop` (shop `state_code`), `shop/` (RLS), `error/`.

## How to Extend

- Cancel / edit: add the endpoint in the apispec first. Cancellation = status `CANCELLED` (frees the supplier invoice number through the partial unique index), reversal `voucher_entry` lines, `PURCHASE_CANCEL` stock rows. Never delete. Add a `status` filter to `PurchaseInvoiceRegisterFilter` when it lands.
- Debit note, RCM, ITC eligibility, freight/other charges, bill-wise payment settlement: deferred (see the purchase-voucher spec). Payments can reference `supplier_invoice_no` + `due_date` today.

## Deep Dive

> Read `DETAILS.md` when changing the calculation, validation order, posting lines, or stock valuation.
