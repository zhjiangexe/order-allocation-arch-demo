-- 配貨範圍從單一儲位改成整座倉庫；同一行商品可以從多個儲位揀貨。

-- 一次比對整座倉庫的庫存，儲位不再是篩選條件；單一儲位的查詢由 uq_stock_quants_batch 支援。
DROP INDEX idx_stock_quants_fefo;
CREATE INDEX idx_stock_quants_fefo
    ON stock_quants (owner_id, sku_code, expiry_date, in_date, id);

-- 等待配貨的佇列以倉庫區分。每座倉庫只有一種出貨作業，因此以作業類型代表倉庫。
DROP INDEX idx_stock_operations_confirmed_scope_queue;
CREATE INDEX idx_stock_operations_confirmed_scope_queue
    ON stock_operations (owner_id, stock_operation_type_id, enqueued_at, id)
    WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';

DROP INDEX idx_stock_operations_dispatch_sequence;
CREATE INDEX idx_stock_operations_dispatch_sequence
    ON stock_operations (owner_id, stock_operation_type_id, dispatch_by, enqueued_at, id)
    WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';

DROP INDEX idx_stock_moves_confirmed_scope_sku;

-- 同一筆搬運在每個儲位各有一行，各產生一個揀貨任務。
ALTER TABLE wms_shipment_lines DROP CONSTRAINT wms_shipment_lines_pkey;
ALTER TABLE wms_shipment_lines
    ADD CONSTRAINT wms_shipment_lines_pkey PRIMARY KEY (move_id, source_location_id);

ALTER TABLE wms_pick_tasks DROP CONSTRAINT uq_wms_pick_tasks_move;
ALTER TABLE wms_pick_tasks
    ADD CONSTRAINT uq_wms_pick_tasks_move_location UNIQUE (move_id, source_location_id);
