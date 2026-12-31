-- 入庫單、到倉、上架，以及入庫單的操作紀錄。
-- 狀態由已發生的事實推算。*_by 是操作的使用者；微服務部署沒有登入，因此可為空。

CREATE TABLE inbound_orders (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    external_order_no VARCHAR(128) NOT NULL,
    expected_arrival_date DATE NOT NULL,
    note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL,
    created_by UUID,
    cancelled_at TIMESTAMPTZ,
    cancelled_by UUID,
    cancellation_reason VARCHAR(512),
    receiving_closed_at TIMESTAMPTZ,
    receiving_closed_by UUID,
    receiving_closure_type VARCHAR(32),
    receiving_closure_reason VARCHAR(512),
    -- 這裡存一份推算結果，只供清單篩選與計數。
    status VARCHAR(32) NOT NULL,
    CONSTRAINT ck_inbound_orders_cancellation CHECK ((cancelled_at IS NULL) = (cancellation_reason IS NULL)),
    CONSTRAINT ck_inbound_orders_receiving_closure CHECK (
        (receiving_closed_at IS NULL) = (receiving_closure_type IS NULL)),
    CONSTRAINT ck_inbound_orders_receiving_closure_reason CHECK (
        (receiving_closure_type IS NOT DISTINCT FROM 'CLOSED_WITH_REASON') = (receiving_closure_reason IS NOT NULL)),
    CONSTRAINT ck_inbound_orders_receiving_closure_type CHECK (
        receiving_closure_type IN ('ALL_RECEIVED', 'CONFIRMED_NO_MORE', 'CLOSED_WITH_REASON')),
    CONSTRAINT ck_inbound_orders_status CHECK (
        status IN ('AWAITING_ARRIVAL', 'RECEIVING', 'PARTIALLY_ARRIVED', 'COMPLETED', 'CLOSED_WITHOUT_STOCK', 'CANCELLED')),
    CONSTRAINT inbound_orders_pkey PRIMARY KEY (id),
    CONSTRAINT uq_inbound_orders_id_owner UNIQUE (id, owner_id),
    CONSTRAINT fk_inbound_orders_owner_facility FOREIGN KEY (owner_id, facility_id) REFERENCES owner_facilities(owner_id, facility_id)
);

-- 貨主單號可以重複，因此不是唯一索引。
CREATE INDEX idx_inbound_orders_external_order_no
    ON inbound_orders (owner_id, external_order_no);

CREATE INDEX idx_inbound_orders_recent
    ON inbound_orders (created_at DESC, id DESC);

CREATE INDEX idx_inbound_orders_status
    ON inbound_orders (status, expected_arrival_date);

CREATE TABLE inbound_order_lines (
    inbound_order_id UUID NOT NULL,
    line_no INTEGER NOT NULL,
    owner_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    expected_quantity INTEGER NOT NULL,
    CONSTRAINT ck_inbound_order_lines_quantity CHECK (expected_quantity > 0),
    CONSTRAINT inbound_order_lines_pkey PRIMARY KEY (inbound_order_id, line_no),
    CONSTRAINT uq_inbound_order_lines_sku UNIQUE (inbound_order_id, sku_code),
    CONSTRAINT fk_inbound_order_lines_order FOREIGN KEY (inbound_order_id, owner_id) REFERENCES inbound_orders(id, owner_id),
    CONSTRAINT fk_inbound_order_lines_sku FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)
);

CREATE TABLE inbound_arrivals (
    id UUID NOT NULL,
    inbound_order_id UUID NOT NULL,
    sequence INTEGER NOT NULL,
    arrived_at TIMESTAMPTZ NOT NULL,
    arrived_by UUID,
    withdrawn_at TIMESTAMPTZ,
    withdrawn_by UUID,
    inspected_at TIMESTAMPTZ,
    inspected_by UUID,
    putaway_closed_at TIMESTAMPTZ,
    putaway_closed_by UUID,
    putaway_closure_reason VARCHAR(512),
    status VARCHAR(32) NOT NULL,
    CONSTRAINT ck_inbound_arrivals_putaway_closure CHECK (
        (putaway_closed_at IS NULL) = (putaway_closure_reason IS NULL)),
    CONSTRAINT ck_inbound_arrivals_status CHECK (
        status IN ('AWAITING_INSPECTION', 'AWAITING_PUTAWAY', 'PUTTING_AWAY', 'STOCK_UPDATING', 'STOCKED',
                   'CLOSED_WITHOUT_STOCK', 'WITHDRAWN')),
    CONSTRAINT ck_inbound_arrivals_withdrawn_or_inspected CHECK (withdrawn_at IS NULL OR inspected_at IS NULL),
    CONSTRAINT inbound_arrivals_pkey PRIMARY KEY (id),
    CONSTRAINT uq_inbound_arrivals_sequence UNIQUE (inbound_order_id, sequence),
    CONSTRAINT fk_inbound_arrivals_order FOREIGN KEY (inbound_order_id) REFERENCES inbound_orders(id)
);

CREATE TABLE inbound_arrival_lines (
    arrival_id UUID NOT NULL,
    line_no INTEGER NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    accepted_quantity INTEGER NOT NULL,
    damaged_quantity INTEGER NOT NULL,
    CONSTRAINT ck_inbound_arrival_lines_quantities CHECK (accepted_quantity >= 0 AND damaged_quantity >= 0),
    CONSTRAINT inbound_arrival_lines_pkey PRIMARY KEY (arrival_id, line_no),
    CONSTRAINT uq_inbound_arrival_lines_sku UNIQUE (arrival_id, sku_code),
    CONSTRAINT fk_inbound_arrival_lines_arrival FOREIGN KEY (arrival_id) REFERENCES inbound_arrivals(id)
);

CREATE TABLE inbound_quantity_adjustments (
    id UUID NOT NULL,
    arrival_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    quantity_before INTEGER NOT NULL,
    quantity_after INTEGER NOT NULL,
    reason VARCHAR(512) NOT NULL,
    adjusted_at TIMESTAMPTZ NOT NULL,
    adjusted_by UUID,
    CONSTRAINT ck_inbound_quantity_adjustments_change CHECK (
        quantity_before >= 0 AND quantity_after >= 0 AND quantity_before <> quantity_after),
    CONSTRAINT inbound_quantity_adjustments_pkey PRIMARY KEY (id),
    CONSTRAINT fk_inbound_quantity_adjustments_arrival_line FOREIGN KEY (arrival_id, sku_code) REFERENCES inbound_arrival_lines(arrival_id, sku_code)
);

CREATE INDEX idx_inbound_quantity_adjustments_arrival
    ON inbound_quantity_adjustments (arrival_id, sku_code);

-- id 同時是 inventory 的 receipt_id，用來避免同一次上架重複增加庫存。
CREATE TABLE inbound_putaways (
    id UUID NOT NULL,
    arrival_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    facility_id UUID NOT NULL,
    location_id UUID NOT NULL,
    in_date DATE NOT NULL,
    expiry_date DATE,
    quantity INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    put_away_at TIMESTAMPTZ NOT NULL,
    put_away_by UUID,
    -- 上架後等待庫存增加：記錄從何時開始等，超過期限標示需要處理。
    stock_update_started_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_inbound_putaways_quantity CHECK (quantity > 0),
    CONSTRAINT ck_inbound_putaways_status CHECK (
        status IN ('STOCK_UPDATING', 'NEEDS_ATTENTION', 'STOCKED')),
    CONSTRAINT inbound_putaways_pkey PRIMARY KEY (id),
    CONSTRAINT fk_inbound_putaways_arrival_line FOREIGN KEY (arrival_id, sku_code) REFERENCES inbound_arrival_lines(arrival_id, sku_code),
    CONSTRAINT fk_inbound_putaways_location FOREIGN KEY (location_id, facility_id) REFERENCES stock_locations(id, facility_id)
);

CREATE INDEX idx_inbound_putaways_arrival
    ON inbound_putaways (arrival_id, sku_code);

CREATE INDEX idx_inbound_putaways_needs_attention
    ON inbound_putaways (arrival_id)
    WHERE status = 'NEEDS_ATTENTION';

CREATE INDEX idx_inbound_putaways_stock_updating
    ON inbound_putaways (stock_update_started_at, id)
    WHERE status = 'STOCK_UPDATING';

-- 入庫單的操作紀錄：誰在何時做了什麼、改前與改後、原因。編號遞增，同一時間的多筆仍分得出先後。
CREATE TABLE inbound_order_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    inbound_order_id UUID NOT NULL,
    type VARCHAR(64) NOT NULL,
    arrival_id UUID,
    putaway_id UUID,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT inbound_order_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_inbound_order_records_arrival FOREIGN KEY (arrival_id) REFERENCES inbound_arrivals(id),
    CONSTRAINT fk_inbound_order_records_order FOREIGN KEY (inbound_order_id) REFERENCES inbound_orders(id),
    CONSTRAINT fk_inbound_order_records_putaway FOREIGN KEY (putaway_id) REFERENCES inbound_putaways(id)
);

CREATE INDEX idx_inbound_order_records_order
    ON inbound_order_records (inbound_order_id, id);

CREATE TABLE inbound_order_record_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    field VARCHAR(32) NOT NULL,
    sku_code VARCHAR(64),
    value_before VARCHAR(1000),
    value_after VARCHAR(1000),
    CONSTRAINT inbound_order_record_changes_pkey PRIMARY KEY (id),
    CONSTRAINT fk_inbound_order_record_changes_record FOREIGN KEY (record_id) REFERENCES inbound_order_records(id)
);

CREATE INDEX idx_inbound_order_record_changes_record
    ON inbound_order_record_changes (record_id, id);

-- 紀錄只能新增，做法見 V2 的 reject_record_change。
CREATE TRIGGER trg_inbound_order_record_changes_append_only
    BEFORE DELETE OR UPDATE ON inbound_order_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_inbound_order_records_append_only
    BEFORE DELETE OR UPDATE ON inbound_order_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE FUNCTION enforce_inbound_putaway_expiry_date()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    PERFORM assert_expiry_date(inbound_order.owner_id, NEW.sku_code, NEW.expiry_date)
       FROM inbound_arrivals arrival
       JOIN inbound_orders inbound_order ON inbound_order.id = arrival.inbound_order_id
      WHERE arrival.id = NEW.arrival_id;
    RETURN NULL;
END $$;

CREATE TRIGGER ck_inbound_putaways_expiry_date
    AFTER INSERT ON inbound_putaways
    FOR EACH ROW EXECUTE FUNCTION enforce_inbound_putaway_expiry_date();
