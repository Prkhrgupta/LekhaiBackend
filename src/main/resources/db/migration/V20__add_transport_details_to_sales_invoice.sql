-- Sale Register transport / dispatch details.
-- Ids reference the masters (filtering, grouping); the *_snapshot columns freeze what was printed on the bill
-- so a later master rename never changes old invoices. All nullable: existing invoices need no backfill.
ALTER TABLE sales_invoice
    ADD COLUMN area_id BIGINT REFERENCES area(id),
    ADD COLUMN area_name_snapshot VARCHAR(100),
    ADD COLUMN broker_id BIGINT REFERENCES broker(id),
    ADD COLUMN broker_name_snapshot VARCHAR(150),
    ADD COLUMN transport_id BIGINT REFERENCES transport(id),
    ADD COLUMN transport_name_snapshot VARCHAR(150),
    -- Free text (e.g. "B-1204", "12 to 15").
    ADD COLUMN bale_no VARCHAR(50),
    -- Goods / lorry receipt number issued by the transporter; same width as transport_document_number (V11).
    ADD COLUMN gr_no VARCHAR(100),
    ADD COLUMN gr_date DATE;
