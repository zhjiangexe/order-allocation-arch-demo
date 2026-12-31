-- 揀貨前的準備：出貨單記下貨主單號。

-- Ordering → Outbound 的唯讀來源 View；出貨單建立時讀一次並記下，之後不再回頭查訂單。
CREATE VIEW shipment_order_sources AS
 SELECT o.id AS order_id,
    o.external_order_no
   FROM orders o;

ALTER TABLE outbound_shipments ADD COLUMN external_order_no VARCHAR(128);

-- 已經存在的出貨單補上單號；找不到訂單的舊資料以訂單代號代替，避免升級中斷。
UPDATE outbound_shipments shipment
   SET external_order_no = COALESCE(
       (SELECT source.external_order_no FROM shipment_order_sources source WHERE source.order_id = shipment.order_id),
       shipment.order_id::text);

ALTER TABLE outbound_shipments ALTER COLUMN external_order_no SET NOT NULL;
ALTER TABLE outbound_shipments ADD CONSTRAINT ck_outbound_shipments_external_order_no
    CHECK (btrim(external_order_no) <> '');

-- 規格可以有條碼，現場用它掃描；沒有條碼時改掃規格編碼。同一個貨主的條碼不能重複。
ALTER TABLE skus ADD COLUMN barcode VARCHAR(64);
ALTER TABLE skus ADD CONSTRAINT ck_skus_barcode CHECK (barcode IS NULL OR (barcode <> '' AND barcode = btrim(barcode)));
CREATE UNIQUE INDEX ux_skus_owner_barcode ON skus (owner_id, barcode) WHERE barcode IS NOT NULL;

-- 條碼可以清除，所以紀錄的「改後」可以沒有內容；改前與改後不會同時沒有。
ALTER TABLE product_record_changes ALTER COLUMN value_after DROP NOT NULL;
ALTER TABLE product_record_changes ADD CONSTRAINT ck_product_record_changes_value
    CHECK (value_before IS NOT NULL OR value_after IS NOT NULL);

-- 揀貨任務記下要拿的效期，以及那個儲位同一個商品是不是還有別的效期（有的話拿的時候要確認）。
-- 同一筆搬運在同一個儲位拿兩種效期時各一筆任務。
ALTER TABLE outbound_pick_tasks ADD COLUMN expiry_date DATE;
ALTER TABLE outbound_pick_tasks ADD COLUMN mixed_expiry BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE outbound_pick_tasks DROP CONSTRAINT uq_outbound_pick_tasks_move_location;
ALTER TABLE outbound_pick_tasks
    ADD CONSTRAINT uq_outbound_pick_tasks_move_location_expiry
    UNIQUE NULLS NOT DISTINCT (move_id, source_location_id, expiry_date);
