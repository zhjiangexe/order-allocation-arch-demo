-- 出貨單只記要出什麼、多少；從哪個儲位拿由揀貨任務記錄。
CREATE TEMPORARY TABLE merged_shipment_lines ON COMMIT DROP AS
SELECT move_id, shipment_id, order_line_id, sku_code, SUM(quantity)::INTEGER AS quantity
  FROM outbound_shipment_lines
 GROUP BY move_id, shipment_id, order_line_id, sku_code;

DELETE FROM outbound_shipment_lines;
ALTER TABLE outbound_shipment_lines DROP CONSTRAINT outbound_shipment_lines_pkey;
ALTER TABLE outbound_shipment_lines DROP COLUMN source_location_id;
ALTER TABLE outbound_shipment_lines ADD CONSTRAINT outbound_shipment_lines_pkey PRIMARY KEY (move_id);
INSERT INTO outbound_shipment_lines (move_id, shipment_id, order_line_id, sku_code, quantity)
SELECT move_id, shipment_id, order_line_id, sku_code, quantity FROM merged_shipment_lines;

-- 放行後才發現貨不夠時，出貨單退回等待，重新保留後可以排進另一個波次。
ALTER TABLE outbound_shipments DROP CONSTRAINT ck_outbound_shipments_status;
ALTER TABLE outbound_shipments ADD CONSTRAINT ck_outbound_shipments_status CHECK (status IN (
    'CREATED', 'WAITING_FOR_STOCK', 'WAVE_PLANNED', 'RELEASED', 'PICKING', 'PICKED', 'PACKED',
    'READY_FOR_DISPATCH', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED'));

ALTER TABLE outbound_wave_assignments DROP CONSTRAINT outbound_wave_assignments_pkey;
ALTER TABLE outbound_wave_assignments ADD CONSTRAINT outbound_wave_assignments_pkey PRIMARY KEY (wave_id, shipment_id);
DROP INDEX idx_outbound_wave_assignments_wave;

-- 放行時還不知道會有幾個揀貨任務；需要時由揀貨工作計算。
ALTER TABLE outbound_waves DROP CONSTRAINT ck_outbound_waves_counts;
ALTER TABLE outbound_waves DROP COLUMN picking_work_count, DROP COLUMN pick_task_count;

-- 模擬作業找出可以開始揀的工作。
CREATE INDEX idx_outbound_picking_works_open ON outbound_picking_works (id) WHERE status = 'OPEN';
