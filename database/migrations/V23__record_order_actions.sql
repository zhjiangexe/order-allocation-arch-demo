-- 訂單從建立到交運的操作紀錄。四個模組各記自己的事，訂單頁再合併成一份。
-- 時間一律由資料庫填：四個模組用同一個時鐘，合併後才排得出先後。
-- 舊訂單不補造紀錄。

CREATE TABLE order_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    cancellation_request_id UUID,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    recorded_by UUID,
    CONSTRAINT order_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_order_records_type CHECK (
        type IN ('PLACED', 'CANCELLED', 'CANCELLATION_REJECTED', 'FULFILLED')),
    CONSTRAINT ck_order_records_cancellation_request CHECK (
        (type IN ('CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL)),
    -- 訂單在同一交易內稍後才寫入，因此交易結束時才檢查。
    CONSTRAINT fk_order_records_order FOREIGN KEY (order_id) REFERENCES orders(id)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_order_records_order ON order_records (order_id, id);
CREATE UNIQUE INDEX ux_order_records_once ON order_records (order_id, type)
    WHERE type <> 'CANCELLATION_REJECTED';
CREATE UNIQUE INDEX ux_order_records_rejected_request ON order_records (order_id, cancellation_request_id)
    WHERE type = 'CANCELLATION_REJECTED';

-- 保留與指定目前都由系統執行，因此沒有操作的人。
CREATE TABLE stock_operation_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    stock_operation_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT stock_operation_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_stock_operation_records_type CHECK (
        type IN ('RESERVED', 'LOCATIONS_ASSIGNED', 'RESERVATION_LOST', 'RELEASED')),
    CONSTRAINT fk_stock_operation_records_operation FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_stock_operation_records_operation ON stock_operation_records (stock_operation_id, id);

-- 指定儲位時從哪幾列庫存各拿多少。釋放庫存會刪掉原本的明細，所以在這裡另外留一份。
CREATE TABLE stock_operation_record_lines (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    stock_quant_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT stock_operation_record_lines_pkey PRIMARY KEY (id),
    CONSTRAINT ck_stock_operation_record_lines_quantity CHECK (quantity > 0),
    CONSTRAINT fk_stock_operation_record_lines_record FOREIGN KEY (record_id) REFERENCES stock_operation_records(id),
    CONSTRAINT fk_stock_operation_record_lines_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)
);

CREATE INDEX idx_stock_operation_record_lines_record ON stock_operation_record_lines (record_id, id);

-- 倉內作業目前由模擬執行，因此沒有操作的人。
CREATE TABLE outbound_shipment_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    shipment_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    cancellation_request_id UUID,
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT outbound_shipment_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_outbound_shipment_records_type CHECK (
        type IN ('CREATED', 'RELEASED', 'PICKED', 'PACKED', 'STAGED', 'HANDED_OVER',
                 'CANCELLED', 'CANCELLATION_REJECTED')),
    CONSTRAINT ck_outbound_shipment_records_cancellation_request CHECK (
        (type IN ('CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL)),
    CONSTRAINT fk_outbound_shipment_records_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_outbound_shipment_records_shipment ON outbound_shipment_records (shipment_id, id);
-- 只有放行會重複：貨不夠而退回等待的出貨單，重新保留後會再放行一次。
CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type)
    WHERE type <> 'RELEASED';

-- 誰申請取消訂單、原因。被拒絕時由拒絕的模組記錄；這裡的 REJECTED 是沒有送到其他模組就被拒絕的申請。
CREATE TABLE order_cancellation_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    order_id UUID NOT NULL,
    cancellation_request_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    recorded_by UUID,
    CONSTRAINT order_cancellation_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_order_cancellation_records_type CHECK (type IN ('REQUESTED', 'REJECTED')),
    CONSTRAINT ck_order_cancellation_records_reason CHECK (
        type <> 'REQUESTED' OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT uq_order_cancellation_records_request UNIQUE (cancellation_request_id, type)
);

CREATE INDEX idx_order_cancellation_records_order ON order_cancellation_records (order_id, id);

CREATE TRIGGER trg_order_records_append_only
    BEFORE UPDATE OR DELETE ON order_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_stock_operation_records_append_only
    BEFORE UPDATE OR DELETE ON stock_operation_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_stock_operation_record_lines_append_only
    BEFORE UPDATE OR DELETE ON stock_operation_record_lines
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_outbound_shipment_records_append_only
    BEFORE UPDATE OR DELETE ON outbound_shipment_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_order_cancellation_records_append_only
    BEFORE UPDATE OR DELETE ON order_cancellation_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
