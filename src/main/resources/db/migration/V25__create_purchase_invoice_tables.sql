-- Purchase voucher (purchase invoice): header, item and tax snapshots. Mirrors sales_invoice (V18/V20).
-- Party, series, broker and transport names are frozen at posting time so later master edits never change old bills.
CREATE TABLE purchase_invoice (
    id BIGSERIAL PRIMARY KEY,
    shop_code INTEGER NOT NULL
        DEFAULT current_setting('app.shop_code', false)::INTEGER,
    voucher_id BIGINT NOT NULL UNIQUE REFERENCES voucher(id),
    series_id BIGINT NOT NULL REFERENCES custom_voucher_series(id),
    series_code_snapshot VARCHAR(30) NOT NULL,

    voucher_no BIGINT NOT NULL,
    voucher_display VARCHAR(16) NOT NULL,
    financial_year VARCHAR(10) NOT NULL,
    voucher_date DATE NOT NULL,

    supplier_invoice_no VARCHAR(50) NOT NULL,
    supplier_invoice_date DATE NOT NULL,
    due_days INTEGER,
    due_date DATE,

    party_ledger_id BIGINT NOT NULL REFERENCES ledger(id),
    party_name_snapshot VARCHAR(150) NOT NULL,
    party_gstin_snapshot VARCHAR(15),
    party_state_code_snapshot VARCHAR(2),
    party_address_snapshot TEXT,
    place_of_supply VARCHAR(2) NOT NULL,
    place_of_supply_source VARCHAR(10) NOT NULL,
    is_inter_state BOOLEAN NOT NULL DEFAULT FALSE,

    broker_id BIGINT REFERENCES broker(id),
    broker_name_snapshot VARCHAR(150),
    transport_id BIGINT REFERENCES transport(id),
    transport_name_snapshot VARCHAR(150),
    lr_no VARCHAR(100),
    lr_date DATE,
    bale_no VARCHAR(50),
    remarks TEXT,

    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',

    total_goods_value NUMERIC(18,2) NOT NULL DEFAULT 0,
    total_discount NUMERIC(18,2) NOT NULL DEFAULT 0,
    total_taxable NUMERIC(18,2) NOT NULL DEFAULT 0,
    cgst_amt NUMERIC(18,2) NOT NULL DEFAULT 0,
    sgst_amt NUMERIC(18,2) NOT NULL DEFAULT 0,
    igst_amt NUMERIC(18,2) NOT NULL DEFAULT 0,
    cess_amt NUMERIC(18,2) NOT NULL DEFAULT 0,
    round_off NUMERIC(18,2) NOT NULL DEFAULT 0,
    net_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    tds_pct NUMERIC(6,3),
    tds_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    payable_amount NUMERIC(18,2) NOT NULL DEFAULT 0,

    -- Edit/cancel are deferred; columns exist so cancellation can land without a reshaping migration.
    cancelled_at TIMESTAMPTZ,
    cancel_reason TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX uk_purchase_invoice_voucher_no
    ON purchase_invoice(shop_code, series_id, financial_year, voucher_no);
-- Backstop for the duplicate-bill rule: one ACTIVE bill per supplier invoice number, supplier and financial year.
CREATE UNIQUE INDEX uk_purchase_invoice_supplier_invoice
    ON purchase_invoice(shop_code, party_ledger_id, financial_year, lower(supplier_invoice_no))
    WHERE status = 'ACTIVE';
CREATE INDEX idx_purchase_invoice_date ON purchase_invoice(shop_code, voucher_date);
CREATE INDEX idx_purchase_invoice_party ON purchase_invoice(shop_code, party_ledger_id);

CALL create_shop_isolation_policy('purchase_invoice', 'shop_isolation_purchase_invoice');

CREATE TABLE purchase_invoice_item (
    id BIGSERIAL PRIMARY KEY,
    shop_code INTEGER NOT NULL
        DEFAULT current_setting('app.shop_code', false)::INTEGER,
    purchase_invoice_id BIGINT NOT NULL REFERENCES purchase_invoice(id),
    srno INTEGER NOT NULL,

    stock_item_id BIGINT NOT NULL REFERENCES stock_item_master(id),
    item_name_snapshot VARCHAR(255) NOT NULL,
    hsn_code_snapshot VARCHAR(10),
    factory_name_snapshot VARCHAR(255),
    purchase_ledger_id BIGINT NOT NULL REFERENCES ledger(id),
    bale_no VARCHAR(50),

    quantity NUMERIC(18,3) NOT NULL,
    uom_id BIGINT NOT NULL,
    uom_snapshot VARCHAR(10) NOT NULL,
    alternate_quantity NUMERIC(18,3),
    alternate_uom_id BIGINT,
    alternate_uom_snapshot VARCHAR(10),

    rate NUMERIC(18,2) NOT NULL,
    rate_basis VARCHAR(10) NOT NULL DEFAULT 'PRIMARY',
    gross_amount NUMERIC(18,2) NOT NULL,
    discount_pct NUMERIC(18,2) NOT NULL DEFAULT 0,
    discount_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    taxable_value NUMERIC(18,2) NOT NULL,
    gst_rate_snapshot NUMERIC(18,2) NOT NULL,
    cess_rate_snapshot NUMERIC(18,2) NOT NULL DEFAULT 0,
    cgst_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    sgst_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    igst_amount NUMERIC(18,2) NOT NULL DEFAULT 0,
    cess_amount NUMERIC(18,2) NOT NULL DEFAULT 0,

    CONSTRAINT uk_purchase_invoice_item_line UNIQUE (purchase_invoice_id, srno)
);

CREATE INDEX idx_purchase_invoice_item_invoice ON purchase_invoice_item(purchase_invoice_id);

CALL create_shop_isolation_policy('purchase_invoice_item', 'shop_isolation_purchase_invoice_item');

CREATE TABLE purchase_invoice_tax (
    id BIGSERIAL PRIMARY KEY,
    shop_code INTEGER NOT NULL
        DEFAULT current_setting('app.shop_code', false)::INTEGER,
    purchase_invoice_id BIGINT NOT NULL REFERENCES purchase_invoice(id),

    tax_type VARCHAR(10) NOT NULL,
    tax_rate NUMERIC(18,2) NOT NULL,
    taxable_amount NUMERIC(18,2) NOT NULL,
    tax_amount NUMERIC(18,2) NOT NULL,
    tax_ledger_id BIGINT NOT NULL REFERENCES ledger(id)
);

CREATE INDEX idx_purchase_invoice_tax_invoice ON purchase_invoice_tax(purchase_invoice_id);

CALL create_shop_isolation_policy('purchase_invoice_tax', 'shop_isolation_purchase_invoice_tax');
