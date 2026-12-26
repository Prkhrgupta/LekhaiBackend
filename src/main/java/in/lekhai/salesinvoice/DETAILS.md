# salesinvoice — details

## Create flow (`SalesInvoiceService.create`)

1. `SalesInvoicePreparationService.prepare`: reject empty items; party must be under Sundry Debtors, Sundry Debtors (Others) or Cash in Hand; place of supply = request, else party state, else 422; seller state from `shops.state_code`; `intra/inter` = seller `state.gst_code` vs place of supply.
2. Item snapshots: name, HSN, category name, primary UOM, GST/cess from the commodity (422 if no commodity). Cost rate = `purchase_price`, else `opening_rate`.
3. `InvoiceCalculator`: gross = qty × rate; discount = gross × pct (2dp); taxable = gross − discount. GST is summed **unrounded** per slab, then rounded once per tax row. Zero-amount rows are dropped. Net = taxable + taxes rounded to the rupee; `round_off` is signed.
4. Ledgers: `SalesInvoiceLedgerResolver` maps `IN_STATE`/`OUT_STATE` + GST rate to the sale and CGST/SGST/IGST ledgers (422 when missing). CESS posts to `output_cess_ledger_id`. Round-off ledger is required only when `round_off != 0`.
5. `SalesInvoicePostingBuilder`: Dr party (net); Cr sale ledgers grouped by ledger; Cr each tax row; round-off Cr (rounded up) or Dr (rounded down). The party debit is asserted equal to `net_amount`.
6. `VoucherPostingService.post` (type SALES + series) allocates the bill number; `SalesInvoicePersistenceService` writes header/items/taxes; `StockLedgerService.recordSale` writes `SALE` out rows.

## Rules

- `supply_type`: GSTIN present → `B2B`; else inter-state with taxable > ₹1,00,000 → `B2CL`; else `B2CS`.
- Negative stock is never blocked: a `NEGATIVE_STOCK` warning is returned and logged at WARN.
- `total_add_charges` is always 0 (deferred). `is_rcm` is always false.
- Preview's `bill_no` is a peek at the series' next number (or the manual number); nothing is reserved.
- `total_pcs` sums quantities of lines whose UOM code is `PCS` (cloth-shop v1).

## Data

Migration `V18__create_sales_invoice_tables.sql`: `shops.state_code` (backfilled from GSTIN prefix), `sales_invoice`, `sales_invoice_item`, `sales_invoice_tax`, `stock_ledger`, all with shop isolation policies. Unique `voucher_id` and `(shop_code, series_id, financial_year, bill_no)`.

`StockLedger` maps `in_alt_qty` (V18 column) so `purchaseinvoice/` can record the alternate-UOM receipt; sale rows write 0.

Migration `V20__add_transport_details_to_sales_invoice.sql`: nullable `area_id`, `broker_id`, `transport_id` (FKs to the masters, for filtering/grouping), their `*_name_snapshot` columns (what is shown), `bale_no VARCHAR(50)`, `gr_no VARCHAR(100)`, `gr_date DATE`.

Ship-to (V21): `SalesInvoiceShipToResolver.resolve(ship_to_id, party)` returns a `ShipToInfo(id, address)` on `PreparedInvoice`; the persistence service writes `ship_to_id` + `shipping_address_snapshot` (billing address when no ship-to). Later ship-to edits never change old invoices.

Create flow: `SalesInvoicePreparationService` calls `SalesInvoiceDispatchResolver.resolve(request, party)`, which returns a `DispatchInfo` carried on `PreparedInvoice`; `SalesInvoicePersistenceService` writes it. A party ledger default area that no longer exists is ignored (invoice carries no area) rather than failing the bill. `bale_no` (50) and `gr_no` (100) are trimmed, blank becomes null, and over-length is a 400. Preview runs the same validation.

Migration `V22__add_ewb_details_to_sales_invoice.sql`: `transport_gstin_snapshot VARCHAR(15)`, `vehicle_no VARCHAR(20)`, `generate_ewb BOOLEAN NOT NULL DEFAULT FALSE`. The resolver reads the transport GSTIN from the master (blank → null), normalizes `vehicle_no` (strip whitespace, upper case; over 20 → 400). With `generate_ewb = true` it enforces the e-way bill rule: `transport_id` present, and `vehicle_no` or (`gr_no` and `gr_date`). The actual GSP generation is a TODO.


## Sale Register queries

- One `SalesInvoiceRegisterFilter` feeds `findPage`, `count` and `totals`, so the footer always equals the sum of every row in the range, regardless of the page shown.
- Search: `PARTY_NAME` / `GSTIN` use `ILIKE '%text%'` with `%`, `_`, `\` escaped; `BILL_NO` is an exact `bill_no` match for digits-only text, otherwise `bill_display ILIKE`. Blank text is ignored.
- Known gap (pre-existing, not part of the register): `uk_voucher_number` (V15) still applies to series-scoped vouchers, so two SALES series cannot both issue bill no. 1.
