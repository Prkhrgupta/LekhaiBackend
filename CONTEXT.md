# Lekhai Glossary

This file is the glossary for this repo. It defines the canonical domain language for LekhaiBackend; when code or discussion conflicts with it, this file wins.

## Language

### Shop and tenancy

**Shop**:
A tenant business firm served by the system. One Shop Owner can own multiple Shops.
_Avoid_: Firm, Company, Tenant

**ShopCode**:
The unique identifier for a Shop, set on every shop-scoped record.
_Avoid_: tenant code, shop code

**Category**:
The business line a Shop is created within (e.g. gold, clothing, export), used to separate features and accounting behavior.
_Avoid_: Business vertical, segment

### Account masters

**Ledger**:
An individual postable account for a party the Shop buys from or sells to.
_Avoid_: Account, AccountMaster

**AccountGroup**:
A node in the predefined hierarchy (Assets, Income, Expenses, Liabilities) giving a Ledger its nature and behaviour.
_Avoid_: Group tree

**Area**:
A sales territory linked from a Ledger.
_Avoid_: Territory

**Broker**:
A commission agent linked from a Ledger.
_Avoid_: Agent, mediator

**Transport**:
A goods carrier master linked from a Ledger.
_Avoid_: Transporter, carrier

**State**:
The system-level Indian state GST reference, not shop-scoped.
_Avoid_: Status, active flag

**Purchase tax setting**:
The per-purchase-ledger duty and tax split configuration (GST, Cess, TDS, freight, round-off).
_Avoid_: Purchase voucher, purchase price

**Sale tax setting**:
The per-sale-ledger duty and tax split configuration (GST, Cess, TCS, freight, round-off).
_Avoid_: Sales voucher, sale price

**Opening balance**:
The carry-forward money amount and Dr/Cr type on a Ledger.
_Avoid_: Opening stock

### Inventory masters

**Commodity**:
A broad product class carrying HSN/SAC code, UOM, and sale/purchase GST rates.
_Avoid_: Item, product

**ItemCategory**:
A fine inventory classification within a Commodity.
_Avoid_: Category

**ItemFactory**:
A manufacturing origin unit for a StockItem, carrying a percentage share.
_Avoid_: Plant, warehouse, stock location

**StockItem**:
A buyable and sellable unit aggregating Commodity, ItemCategory, and ItemFactory with purchase/sale prices.
_Avoid_: Item, product

**Opening stock**:
The carry-forward quantity on a StockItem in pcs, meter, rate, and value.
_Avoid_: Opening balance

### Vouchers and ledger report

**Voucher**:
A financial-transaction header with type, number, date, and narration.
_Avoid_: Transaction, entry

**Voucher entry**:
A single double-entry debit or credit line under a Voucher.
_Avoid_: Posting entry, line item

**Voucher number**:
The per-type sequential number assigned to a Voucher at posting.
_Avoid_: Voucher ID

**Payment**:
A pay-out Voucher.
_Avoid_: PY as canonical

**Receipt**:
A receive-in Voucher.
_Avoid_: RC as canonical

**Contra voucher**:
An own cash-to-bank or bank-to-bank transfer Voucher.
_Avoid_: Contra entries, CNT as canonical

**Journal**:
A non-cash adjustment Voucher for opening balances, provisions, and corrections.
_Avoid_: JN as canonical

**Purchase voucher**:
A goods-purchase Voucher.
_Avoid_: PR as canonical, purchase price

**Voucher date**:
The date a Voucher is posted into the books; it decides the financial year and GST return period.
_Avoid_: Input date, entry date

**Supplier invoice number**:
The bill number printed on the supplier's invoice, recorded on a Purchase voucher; unique per supplier Ledger per Financial year.
_Avoid_: Bill no, party bill no

**Supplier invoice date**:
The date printed on the supplier's invoice, recorded on a Purchase voucher and used for GSTR-2B matching.
_Avoid_: Bill date

**Rate basis**:
The unit (primary or alternate UOM of the StockItem) that a purchase line's rate is quoted per.
_Avoid_: Per, rate unit

**Sales voucher**:
A goods-sale Voucher.
_Avoid_: SV as canonical, sale price

**Credit note**:
A sales-return or rate-correction Voucher.
_Avoid_: CN as canonical

**Debit note**:
A purchase-return or rate-correction Voucher.
_Avoid_: DN as canonical

**Posting**:
Validating a Voucher so debits equal credits and persisting it with its entries.
_Avoid_: Save, submit

**Ledger report**:
A dated statement for one Ledger with signed opening balance, voucher lines, and running balance, bounded by financial year.
_Avoid_: Account book, khaata, ledger master

**Counter ledger**:
Any other-side Ledger sharing the same Voucher as the reported Ledger. Provisional name pending code rename, see TODO.md.
_Avoid_: Contra entries

**Financial year**:
The 1 April to 31 March accounting year bounding reports.
_Avoid_: Fiscal year, calendar year

### GST and e-way bill

**GSP**:
The authorised gateway provider to the GST network, currently TaxPro.
_Avoid_: GSTN, TaxPro as canonical

**GSTIN**:
The single spelling for a party tax registration across ledgers, transports, and shops.
_Avoid_: gstNo, gstInNumber, gstNumber, gstinOrUin

**E-way bill**:
The goods-transit document for a consignment, with generate, cancel, extend-validity, and update-vehicle operations.
_Avoid_: EWB as canonical in prose, transporter record

**GSP credentials**:
The per-Shop GSP login used inside Shop context.
_Avoid_: GSP user, API key

**TransportMode**:
The e-way bill transit mode of Road, Rail, Air, Ship, or In-Transit.
_Avoid_: Transport

**Ledger address**:
The per-Ledger address carrying EWB distance.
_Avoid_: Registered address

### Users and access

**User**:
A login principal with roles and Shop access.
_Avoid_: UserAccounts

**Shop Owner**:
The paying-customer role owning one or more Shops.
_Avoid_: Admin, Tenant

**SuperAdmin**:
The platform overseer role above Shop Owners.
_Avoid_: Admin

**Feature**:
A capability or screen in the registry, keyed by stable feature key.
_Avoid_: Permission, menu item

**Menu**:
The per-User navigation tree built from Features and resolved permissions.
_Avoid_: Feature tree
