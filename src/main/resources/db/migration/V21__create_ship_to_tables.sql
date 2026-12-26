-- Ship-to (consignee / delivery) addresses. A ship-to can be linked to many party ledgers and a ledger can have
-- many ship-tos; the sales invoice offers only the ones linked to its party.
CREATE TABLE ship_to (
    id BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    address TEXT,
    state_id CHAR(2) NOT NULL REFERENCES state(state_code),
    gstin VARCHAR(15),
    contact_person VARCHAR(100),
    phone VARCHAR(15),
    email VARCHAR(150),
    location VARCHAR(100),
    pincode CHAR(6),
    distance NUMERIC(8,2),
    ewb_address_line1 TEXT,
    ewb_address_line2 TEXT,

    -- Audit & Shop
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    is_deleted BOOLEAN DEFAULT FALSE,
    shop_code INTEGER NOT NULL DEFAULT current_setting('app.shop_code', false)::INTEGER
);

-- why: names are unique per shop among live rows only, so a soft-deleted name can be reused.
CREATE UNIQUE INDEX uk_ship_to_shop_name ON ship_to (shop_code, UPPER(name))
    WHERE is_deleted IS NOT TRUE;

CALL create_shop_isolation_policy('ship_to', 'shop_isolation_ship_to');

CREATE TABLE ship_to_ledger (
    ship_to_id BIGINT NOT NULL REFERENCES ship_to(id) ON DELETE CASCADE,
    ledger_id BIGINT NOT NULL REFERENCES ledger(id),
    shop_code INTEGER NOT NULL DEFAULT current_setting('app.shop_code', false)::INTEGER,
    PRIMARY KEY (ship_to_id, ledger_id)
);

CREATE INDEX idx_ship_to_ledger_ledger ON ship_to_ledger (ledger_id);

CALL create_shop_isolation_policy('ship_to_ledger', 'shop_isolation_ship_to_ledger');

-- ship_to_id was a placeholder column with no table (V18); every existing value is NULL, so the FK is safe.
ALTER TABLE sales_invoice
    ADD CONSTRAINT fk_sales_invoice_ship_to FOREIGN KEY (ship_to_id) REFERENCES ship_to(id);
