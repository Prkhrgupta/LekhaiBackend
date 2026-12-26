# core/account_master

The Chart of Accounts (खाता) — the master data of the accounting system. In Tally terms, this is the "Accounts Info" module. A shop records its books of accounts here before it can enter vouchers, print reports, or file GST.

## Business Goal

This module is the foundation every other accounting feature builds on. A shop captures:

- **Account groups** — the hierarchical, predefined structure of the ledger (like Tally's group tree: Assets, Income, Expenses, Liabilities, and their sub-groups). Each group gives its ledgers a nature (debit/credit) and a place in the books.
- **Ledgers** — the individual accounts a business actually posts to: cash, bank, customers (sundry debtors), suppliers (sundry creditors), sales, purchases, expenses. Every ledger carries its opening balance (so books carry forward from the previous year / previous software), credit limit, contact & tax details (GSTIN, PAN), and default area/broker/transporter so vouchers auto-fill.
- **Trade-party masters** — Area (sales territories), Broker (commission agents), Transport (goods carriers, with GST no). They attach to ledgers and feed both voucher entry and E-way bill generation.
- **Ship-to addresses** — delivery/consignee addresses (with GSTIN, PIN, distance and e-way-bill address lines) linked many-to-many to party ledgers; a sales invoice can ship to any ship-to of the shop (links organise the master, they do not restrict billing).
- **States (system-level)** — GST codes for every Indian state, shared by all shops; used to determine CGST/SGST/IGST and resolve addresses.
- **Purchase & sale ledger settings** — for each purchase/sale ledger, which ledgers its tax components (CGST/SGST/IGST) post to. This is what lets a purchase or sales voucher automatically split the bill into the correct duty & tax accounts. (Cess rates live on the commodity; cess ledgers live in the general setting below.)
- **General ledger setting** — one row per shop holding the shared defaults: freight/packing and round-off ledgers, TDS (percentage + ledger), TCS (percentage + ledger), and the output/input cess ledgers.

Everything downstream depends on this module: `voucher/` posts to ledgers, `accountbooks/` reports from them, and `gsp/` + `category/` validate GSTINs and move goods on the parties' behalf.

## Public API

Organised as the standard 4-layer pattern (controller → service → repository → domain) per master:

- `Ledger*` — the ledger of accounts (account group, GSTIN, address, opening balance, credit limit, defaults, PAN/TAN/email...).
- `AccountGroup*` — the group tree that structures all ledgers.
- `Area*` / `Broker*` / `Transport*` — trade-party masters for territories, commission agents, and goods carriers.
- `ShipTo*` — ship-to address master (`/ship-to` CRUD, dropdown + summary filterable by `ledgerId`). Links only ledgers under Sundry Debtors, Sundry Debtors (Others), Sundry Creditors or Cash in Hand (`ShipToLedgerValidator`, 422 otherwise); zero links allowed. Name unique per shop case-insensitively (409); delete is soft and blocked (409) while a sales invoice uses it.
- `State*` — India GST states (system-level).
- `PurchaseLedgerSetting*` / `SaleLedgerSetting*` — duty & tax ledger configuration per purchase/sale ledger. `PurchaseLedgerSettingRepository.findActiveByPurchaseType(purchaseType)` returns the non-deleted settings for a purchase type; `purchaseinvoice/` uses it to resolve the purchase and input-tax ledgers of each line.
- `GeneralLedgerSetting*` — singleton-per-shop shared defaults (freight/packing, round-off, TDS/TCS, output/input cess ledgers); singleton GET + PUT upsert, no dropdown/summary.
- `GstInDetails`, `Address` — tax-registration and address records owned by a ledger.
- `domain/LedgerSummaryProjection` — aggregate debit/credit/net balance of a ledger.
- `seeders/` — boot-time master seeding from `resources/seeds/*.csv`.
- `utils/LedgerUtils`, `utils/DateUtils` — ledger name/code and date helpers.

## Dependencies

- `common/` (`ShopAwareEntity`, `Result`), `shop/` (every shop-scoped master is RLS-isolated — never query without `ShopContext` active), `error/` (client/"not found" exceptions).

## How to Extend

To add a new master to the books of accounts, follow this module's own pattern plus a Flyway migration:

1. `domain/<X>` — extend `ShopAwareEntity` unless system-level (like `State`).
2. `repository/<X>Repository` — Spring Data JDBC interface.
3. `service/<X>Service` — business rules and validation.
4. `controller/<X>Controller` — generated `*Api`, `@PreAuthorize` only.
5. Throw a domain exception from `error/` for not-found / validation cases.
6. If vouchers must post against the new master, keep `LedgerRepository`'s raw-SQL lookups compatible — they are consumed across `voucher/` and `accountbooks/`.

## Deep Dive

> Read `DETAILS.md` when: changing ledger balances/queries, account-group seeding, the ledger-settings behaviour used during voucher posting, or adding a master to the ledger-linked graph.