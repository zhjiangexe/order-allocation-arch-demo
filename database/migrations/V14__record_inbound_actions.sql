-- 狀態仍由已發生的事實推算；這裡存一份推算結果，只供清單篩選與計數。
ALTER TABLE inbound_orders ADD COLUMN status VARCHAR(32);
ALTER TABLE inbound_arrivals ADD COLUMN status VARCHAR(32);

UPDATE inbound_arrivals arrival SET status = CASE
    WHEN withdrawn_at IS NOT NULL THEN 'WITHDRAWN'
    WHEN inspected_at IS NULL THEN 'AWAITING_INSPECTION'
    WHEN putaway_closed_at IS NULL AND EXISTS (
        SELECT 1 FROM inbound_arrival_lines line
         WHERE line.arrival_id = arrival.id
           AND line.accepted_quantity <> (
               SELECT COALESCE(SUM(putaway.quantity), 0) FROM inbound_putaways putaway
                WHERE putaway.arrival_id = arrival.id AND putaway.sku_code = line.sku_code))
        THEN CASE WHEN EXISTS (SELECT 1 FROM inbound_putaways putaway WHERE putaway.arrival_id = arrival.id)
                  THEN 'PUTTING_AWAY' ELSE 'AWAITING_PUTAWAY' END
    WHEN NOT EXISTS (SELECT 1 FROM inbound_putaways putaway WHERE putaway.arrival_id = arrival.id)
        THEN 'CLOSED_WITHOUT_STOCK'
    WHEN EXISTS (SELECT 1 FROM inbound_putaways putaway
                  WHERE putaway.arrival_id = arrival.id AND putaway.status <> 'STOCKED')
        THEN 'STOCK_UPDATING'
    ELSE 'STOCKED' END;

UPDATE inbound_orders inbound_order SET status = CASE
    WHEN cancelled_at IS NOT NULL THEN 'CANCELLED'
    WHEN NOT EXISTS (SELECT 1 FROM inbound_arrivals arrival
                      WHERE arrival.inbound_order_id = inbound_order.id AND arrival.status <> 'WITHDRAWN')
        THEN 'AWAITING_ARRIVAL'
    WHEN receiving_closed_at IS NULL
        THEN CASE WHEN EXISTS (SELECT 1 FROM inbound_arrivals arrival
                                WHERE arrival.inbound_order_id = inbound_order.id AND arrival.inspected_at IS NOT NULL)
                  THEN 'PARTIALLY_ARRIVED' ELSE 'RECEIVING' END
    WHEN EXISTS (SELECT 1 FROM inbound_arrivals arrival
                  WHERE arrival.inbound_order_id = inbound_order.id
                    AND arrival.status NOT IN ('WITHDRAWN', 'STOCKED', 'CLOSED_WITHOUT_STOCK'))
        THEN 'RECEIVING'
    WHEN EXISTS (SELECT 1 FROM inbound_arrivals arrival
                  WHERE arrival.inbound_order_id = inbound_order.id AND arrival.status = 'STOCKED')
        THEN 'COMPLETED'
    ELSE 'CLOSED_WITHOUT_STOCK' END;

ALTER TABLE inbound_orders ALTER COLUMN status SET NOT NULL;
ALTER TABLE inbound_arrivals ALTER COLUMN status SET NOT NULL;
ALTER TABLE inbound_orders ADD CONSTRAINT ck_inbound_orders_status CHECK (
    status IN ('AWAITING_ARRIVAL', 'RECEIVING', 'PARTIALLY_ARRIVED', 'COMPLETED', 'CLOSED_WITHOUT_STOCK', 'CANCELLED'));
ALTER TABLE inbound_arrivals ADD CONSTRAINT ck_inbound_arrivals_status CHECK (
    status IN ('AWAITING_INSPECTION', 'AWAITING_PUTAWAY', 'PUTTING_AWAY', 'STOCK_UPDATING', 'STOCKED',
               'CLOSED_WITHOUT_STOCK', 'WITHDRAWN'));

CREATE INDEX idx_inbound_orders_status
    ON inbound_orders (status, expected_arrival_date);
CREATE INDEX idx_inbound_putaways_needs_attention
    ON inbound_putaways (arrival_id)
    WHERE status = 'NEEDS_ATTENTION';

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
    CONSTRAINT fk_inbound_order_records_order FOREIGN KEY (inbound_order_id) REFERENCES inbound_orders(id),
    CONSTRAINT fk_inbound_order_records_arrival FOREIGN KEY (arrival_id) REFERENCES inbound_arrivals(id),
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

-- 紀錄只能新增；寫錯時再新增一筆更正，不改舊的。
CREATE FUNCTION reject_record_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% only accepts new rows', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER trg_inbound_order_records_append_only
    BEFORE UPDATE OR DELETE ON inbound_order_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_inbound_order_record_changes_append_only
    BEFORE UPDATE OR DELETE ON inbound_order_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
