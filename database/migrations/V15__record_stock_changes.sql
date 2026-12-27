-- 更正庫存的搬運不屬於任何作業單，改以更正編號說明來源；更正當下就已完成。
ALTER TABLE stock_moves ADD COLUMN correction_id UUID;
ALTER TABLE stock_moves ADD CONSTRAINT ck_stock_moves_origin CHECK (
    num_nonnulls(stock_operation_id, correction_id) = 1);
ALTER TABLE stock_moves ADD CONSTRAINT ck_stock_moves_correction_done CHECK (
    correction_id IS NULL OR state = 'DONE');

CREATE INDEX idx_stock_moves_correction
    ON stock_moves (correction_id)
    WHERE correction_id IS NOT NULL;

-- 庫存異動紀錄：現有數量每次改變時，誰在何時做了什麼、原因。編號遞增，同一時間的多筆仍分得出先後。
CREATE TABLE stock_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    type VARCHAR(32) NOT NULL,
    reference_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    inbound_order_id UUID,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT stock_records_pkey PRIMARY KEY (id),
    -- 收貨、出貨或更正的編號；同一次動作只會有一筆紀錄。
    CONSTRAINT uq_stock_records_reference UNIQUE (reference_id),
    CONSTRAINT ck_stock_records_type CHECK (
        type IN ('RECEIVED', 'SHIPPED', 'QUANTITY_CORRECTED', 'LOCATION_CORRECTED', 'EXPIRY_CORRECTED')),
    CONSTRAINT ck_stock_records_correction_reason CHECK (
        type IN ('RECEIVED', 'SHIPPED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT fk_stock_records_owner FOREIGN KEY (owner_id) REFERENCES owners(id),
    CONSTRAINT fk_stock_records_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

CREATE INDEX idx_stock_records_facility
    ON stock_records (facility_id, id);

-- 這次動作改到哪幾列庫存、改前與改後的現有數量。
CREATE TABLE stock_record_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    stock_quant_id UUID NOT NULL,
    on_hand_before INTEGER NOT NULL,
    on_hand_after INTEGER NOT NULL,
    CONSTRAINT stock_record_changes_pkey PRIMARY KEY (id),
    CONSTRAINT ck_stock_record_changes_quantities CHECK (
        on_hand_before >= 0 AND on_hand_after >= 0 AND on_hand_before <> on_hand_after),
    CONSTRAINT fk_stock_record_changes_record FOREIGN KEY (record_id) REFERENCES stock_records(id),
    -- 新開的庫存列在同一交易內稍後才寫入，因此交易結束時才檢查。
    CONSTRAINT fk_stock_record_changes_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)
        DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_stock_record_changes_record
    ON stock_record_changes (record_id, id);
CREATE INDEX idx_stock_record_changes_quant
    ON stock_record_changes (stock_quant_id);

CREATE TRIGGER trg_stock_records_append_only
    BEFORE UPDATE OR DELETE ON stock_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_stock_record_changes_append_only
    BEFORE UPDATE OR DELETE ON stock_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
