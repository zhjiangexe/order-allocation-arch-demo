-- 訂單、訂單明細，以及訂單自己的操作紀錄。訂單的排序採 received_at。

CREATE TABLE orders (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    external_order_no VARCHAR(128) NOT NULL,
    ship_to_zone VARCHAR(32) NOT NULL,
    ship_to_address VARCHAR(512) NOT NULL,
    promised_delivery_date DATE NOT NULL,
    dispatch_by TIMESTAMPTZ NOT NULL,
    release_priority INTEGER NOT NULL,
    facility_id UUID NOT NULL,
    -- 貨怎麼離開倉庫；交給物流商時指定哪一家，自己的車與貨主自取沒有物流商。
    delivery_method VARCHAR(32) NOT NULL,
    carrier_id UUID,
    status VARCHAR(32) NOT NULL,
    received_at TIMESTAMPTZ NOT NULL,
    placed_at TIMESTAMPTZ,
    allocated_at TIMESTAMPTZ,
    cancelled_at TIMESTAMPTZ,
    version BIGINT DEFAULT 0 NOT NULL,
    fulfilled_at TIMESTAMPTZ,
    cancellation_request_id UUID,
    cancellation_reason VARCHAR(512),
    fulfilled_by_shipment_id UUID,
    CONSTRAINT ck_orders_cancellation_correlation CHECK ((cancellation_request_id IS NULL) = (cancellation_reason IS NULL)),
    CONSTRAINT ck_orders_delivery_carrier CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL)),
    CONSTRAINT ck_orders_delivery_method CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP')),
    CONSTRAINT ck_orders_release_priority CHECK (release_priority BETWEEN 0 AND 100),
    CONSTRAINT orders_pkey PRIMARY KEY (id),
    CONSTRAINT uq_orders_owner_external_no UNIQUE (owner_id, external_order_no),
    CONSTRAINT fk_orders_carrier FOREIGN KEY (carrier_id) REFERENCES carriers(id),
    CONSTRAINT fk_orders_owner FOREIGN KEY (owner_id) REFERENCES owners(id),
    CONSTRAINT fk_orders_owner_facility FOREIGN KEY (owner_id, facility_id) REFERENCES owner_facilities(owner_id, facility_id)
);

CREATE INDEX idx_orders_recent
    ON orders (received_at DESC, id DESC);

CREATE UNIQUE INDEX uq_orders_cancellation_request
    ON orders (cancellation_request_id)
    WHERE cancellation_request_id IS NOT NULL;

CREATE UNIQUE INDEX uq_orders_fulfilled_shipment
    ON orders (fulfilled_by_shipment_id)
    WHERE fulfilled_by_shipment_id IS NOT NULL;

CREATE TABLE order_lines (
    id UUID NOT NULL,
    order_id UUID NOT NULL,
    line_no INTEGER NOT NULL,
    owner_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    -- 出貨時至少還要剩幾天才到期；收單時固定，之後改商品設定不影響。沒有效期的商品為空。
    min_remaining_days INTEGER,
    CONSTRAINT ck_order_lines_min_remaining_days CHECK (min_remaining_days BETWEEN 0 AND 3650),
    CONSTRAINT ck_order_lines_quantity_positive CHECK (quantity > 0),
    CONSTRAINT order_lines_pkey PRIMARY KEY (id),
    CONSTRAINT uq_order_lines_order_line_no UNIQUE (order_id, line_no),
    CONSTRAINT fk_order_lines_order FOREIGN KEY (order_id) REFERENCES orders(id),
    CONSTRAINT fk_order_lines_sku FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)
);

CREATE INDEX idx_order_lines_demand_fifo
    ON order_lines (owner_id, sku_code, order_id);

-- 訂單從建立到交運的操作紀錄。四個模組各記自己的事，訂單頁再合併成一份。
-- 時間一律由資料庫填：四個模組用同一個時鐘，合併後才排得出先後。
CREATE TABLE order_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    cancellation_request_id UUID,
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_order_records_cancellation_request CHECK (
        (type IN ('CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL)),
    CONSTRAINT ck_order_records_type CHECK (
        type IN ('PLACED', 'CANCELLED', 'CANCELLATION_REJECTED', 'FULFILLED')),
    CONSTRAINT order_records_pkey PRIMARY KEY (id),
    -- 訂單在同一交易內稍後才寫入，因此交易結束時才檢查。
    CONSTRAINT fk_order_records_order FOREIGN KEY (order_id) REFERENCES orders(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_order_records_order
    ON order_records (order_id, id);

CREATE UNIQUE INDEX ux_order_records_once ON order_records (order_id, type)
    WHERE type <> 'CANCELLATION_REJECTED';

CREATE UNIQUE INDEX ux_order_records_rejected_request ON order_records (order_id, cancellation_request_id)
    WHERE type = 'CANCELLATION_REJECTED';

-- 誰申請取消訂單、原因。被拒絕時由拒絕的模組記錄；這裡的 REJECTED 是沒有送到其他模組就被拒絕的申請。
CREATE TABLE order_cancellation_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id UUID NOT NULL,
    cancellation_request_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_order_cancellation_records_reason CHECK (
        type <> 'REQUESTED' OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT ck_order_cancellation_records_type CHECK (type IN ('REQUESTED', 'REJECTED')),
    CONSTRAINT order_cancellation_records_pkey PRIMARY KEY (id),
    CONSTRAINT uq_order_cancellation_records_request UNIQUE (cancellation_request_id, type)
);

CREATE INDEX idx_order_cancellation_records_order
    ON order_cancellation_records (order_id, id);

-- 紀錄只能新增，做法見 V2 的 reject_record_change。
CREATE TRIGGER trg_order_cancellation_records_append_only
    BEFORE DELETE OR UPDATE ON order_cancellation_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_order_records_append_only
    BEFORE DELETE OR UPDATE ON order_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- Logistics data → Ordering 的唯讀來源 View：新訂單可以指定的物流商，不含已停用的。
CREATE VIEW order_carrier_sources AS
SELECT c.id AS carrier_id
  FROM carriers c
 WHERE NOT c.disabled;

-- Logistics data → Ordering 的唯讀來源 View：收單時要固定下來的商品設定。
CREATE VIEW order_product_sources AS
SELECT sku.id AS sku_id, sku.owner_id, sku.sku_code, product.has_expiry_date, product.min_remaining_days
  FROM skus sku
  JOIN products product ON product.owner_id = sku.owner_id AND product.product_code = sku.product_code;
