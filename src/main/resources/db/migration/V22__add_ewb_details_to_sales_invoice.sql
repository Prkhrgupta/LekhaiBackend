-- E-way bill details on the sales invoice. Transport Doc No / Date reuse gr_no / gr_date (V20).
-- transport_gstin_snapshot freezes transport.gst_no at billing time, like the other *_snapshot columns.
-- generate_ewb is stored only for now (TODO: GSP generate-EWB integration).
ALTER TABLE sales_invoice
    ADD COLUMN transport_gstin_snapshot VARCHAR(15),
    ADD COLUMN vehicle_no VARCHAR(20),
    ADD COLUMN generate_ewb BOOLEAN NOT NULL DEFAULT FALSE;
