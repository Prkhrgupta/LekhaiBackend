# salesinvoice

Creating a GST **Sales Invoice** (Tally "Sales Voucher"): it prices the lines, splits GST, posts the **Voucher**, freezes a snapshot of the bill, and records the stock leaving the shop. Terms (Voucher, Ledger, Account group) are defined in `CONTEXT.md`.

## Business Goal

One request turns a party, a date, a SALES series and a list of items into a numbered, balanced, immutable invoice. Preview runs the same maths without posting or reserving a bill number, so the UI never duplicates GST rules.

## Public API

- `controller/SalesInvoiceController` — implements the generated `SalesInvoiceApi`: `POST /sales-invoice` (201), `POST /sales-invoice/preview`, `GET /sales-invoice/{id}` (404 when missing), plus the Sale Register read side: `GET /sales-invoice` (paged list) and `GET /sales-invoice/summary` (footer totals).
- `core/inventory_master/controller/StockItemController#getStockItemAvailability` — delegates to `StockLedgerService` (`GET /stock-item/{id}/availability`).
- `service/SalesInvoiceService` — `create`, `preview` and `getById` (rebuilds the stored snapshot; per-line GST is derived from the frozen taxable value and rate), all `@ShopContextTransactional`.
- `service/SalesInvoiceQueryService` — Sale Register `list` and `summary`, both built from one `SalesInvoiceRegisterFilter` (ACTIVE only, `bill_date` in `[from_date, to_date]` inclusive, optional `series_id`, search on `BILL_NO`/`PARTY_NAME`/`GSTIN`). Rejects `to_date < from_date` and `size > 100` with 400. Sort whitelist: `bill_date`, `bill_no`, `net_amount` (default `bill_date, bill_no`, then `series_id, id` as tie-break); anything else is 400.
- `repository/SalesInvoiceRegisterRepository` — `NamedParameterJdbcTemplate` queries (list joins `state` on `gst_code` for the place-of-supply name; count; totals). Shop isolation is RLS, no manual `shop_code`.
- `service/SalesInvoicePreparationService` — read-only: validate, snapshot masters, calculate, resolve ledgers → `PreparedInvoice`.
- `service/StockLedgerService` — `getAvailability` (opening + in − out), `recordSale` (out rows).
- `calc/InvoiceCalculator` — pure BigDecimal GST maths (`InvoiceModels` holds its value objects).
- `mapper/SalesInvoiceMapper` — `PreparedInvoice` → contract responses.
- `entity/*` — `SalesInvoice`, `SalesInvoiceItem`, `SalesInvoiceTax`, `StockLedger` (immutable records with `withId`).

## Dependencies

`voucher/` (`VoucherPostingService`, series), `core/account_master/` (ledgers, sale/general ledger settings, states, ship-to), `core/inventory_master/` (stock item, commodity, UOM, category), `core/domain/shop` (seller `state_code`), `shop/` (RLS), `error/`.

## How to Extend

- Cancel: add the endpoint in the apispec first; reuse `SalesInvoiceResponse`. When it lands, add a `status` filter to `SalesInvoiceRegisterFilter` (the register currently lists ACTIVE only). Cancellation = status `CANCELLED`, reversal `voucher_entry` lines on the same voucher, `SALE_CANCEL` stock rows. Never delete.
- Ship-to: optional `ship_to_id` is resolved by `SalesInvoiceShipToResolver` — 404 if missing/deleted; any ship-to of the shop is accepted (ledger links do not restrict billing). Its formatted address (name, address, location, state, PIN) is frozen in `shipping_address_snapshot`; without a ship-to the snapshot is the party billing address. `SalesInvoiceResponse.shipping_address` reads the snapshot.
- Dispatch details (V20): `area_id`/`broker_id`/`transport_id` + `*_name_snapshot`, `bale_no`, `gr_no`, `gr_date` on `sales_invoice`, all nullable. `SalesInvoiceDispatchResolver` fills them on create: area always from the party ledger's `default_area_id` (never from the request), broker/transport from `broker_id`/`transport_id` on `SalesInvoiceRequest` (404 if unknown), names read from the masters and frozen. The register and `SalesInvoiceResponse` read the snapshots straight from the row (no master join).
- TODO(sale-register): IRN, Cash-Sale tag and `AREA` search field are still open.
- E-way bill details (V22): Transport Doc No / Date reuse `gr_no` / `gr_date`; new `vehicle_no` (upper-cased, spaces stripped, max 20), `transport_gstin_snapshot` (frozen from `transport.gst_no`) and `generate_ewb` (default false). When `generate_ewb` is true, `SalesInvoiceDispatchResolver` requires `transport_id` and either `vehicle_no` or `gr_no` + `gr_date` (400 otherwise). TODO: `generate_ewb` is stored only — wire the GSP generate-EWB call (`EwbProvider` has no generate operation yet) and link `ewb_records` to the invoice.

## Deep Dive

> Read `DETAILS.md` when changing the calculation, posting lines, or stock valuation.
