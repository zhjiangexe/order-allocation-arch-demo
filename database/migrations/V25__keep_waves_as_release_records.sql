-- 波次只記錄「一次放行」：誰、何時、選了什麼條件、放行哪些出貨單。
-- 不再有「已建立、還沒放行」與「整波揀完」兩個狀態，也不限制每波的張數；揀貨怎麼分組與波次無關。

-- 只排進波次、還沒放行的出貨單回到待放行；這種波次沒有放行過，不是放行紀錄。
UPDATE outbound_shipments SET status = 'CREATED', wave_id = NULL WHERE status = 'WAVE_PLANNED';
DELETE FROM outbound_wave_assignments
 WHERE wave_id IN (SELECT id FROM outbound_waves WHERE status = 'PLANNED');
DELETE FROM outbound_waves WHERE status = 'PLANNED';

ALTER TABLE outbound_shipments DROP CONSTRAINT ck_outbound_shipments_status;
ALTER TABLE outbound_shipments ADD CONSTRAINT ck_outbound_shipments_status CHECK (status IN (
    'CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKED',
    'READY_FOR_DISPATCH', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED'));

-- 調到最前面的時間；沒有調過是空的。排隊時先看這一欄。
ALTER TABLE outbound_shipments ADD COLUMN expedited_at TIMESTAMPTZ;

DROP INDEX idx_outbound_shipments_wave_candidates;
-- 待放行與已放行、還沒開始揀的出貨單，依排隊順序列出。
CREATE INDEX idx_outbound_shipments_release_queue
    ON outbound_shipments (facility_id, status, expedited_at, release_priority DESC, dispatch_by, created_at, id)
    WHERE status IN ('CREATED', 'WAITING_FOR_STOCK', 'RELEASED');

-- 揀貨工作不再記波次：一趟揀貨可以包含不同波次放行的單。
ALTER TABLE outbound_picking_works DROP CONSTRAINT fk_outbound_picking_works_wave;
ALTER TABLE outbound_picking_works DROP COLUMN wave_id;

ALTER TABLE outbound_waves DROP CONSTRAINT ck_outbound_waves_capacities;
ALTER TABLE outbound_waves DROP CONSTRAINT ck_outbound_waves_status;
ALTER TABLE outbound_waves
    DROP COLUMN template_code,
    DROP COLUMN max_shipments,
    DROP COLUMN max_lines,
    DROP COLUMN max_units,
    DROP COLUMN status,
    DROP COLUMN version;
ALTER TABLE outbound_waves RENAME COLUMN planned_at TO released_at;
-- 放行時選的條件；沒有選就是空的。舊資料的出貨期限是模擬程式填的，照原樣保留。
ALTER TABLE outbound_waves ALTER COLUMN dispatch_by_cutoff DROP NOT NULL;
ALTER TABLE outbound_waves ADD COLUMN owner_id UUID;
-- 放行的人；系統放行（模擬程式、之後的定時派工）是空的。
ALTER TABLE outbound_waves ADD COLUMN released_by UUID;

-- 波次放行了哪些出貨單。出貨單收回後不再指向波次，曾經屬於哪一波留在這裡。
ALTER TABLE outbound_wave_assignments RENAME TO outbound_wave_shipments;
ALTER TABLE outbound_wave_shipments DROP CONSTRAINT ck_outbound_wave_assignments_counts;
ALTER TABLE outbound_wave_shipments DROP CONSTRAINT ck_outbound_wave_assignments_priority;
ALTER TABLE outbound_wave_shipments
    DROP COLUMN line_count,
    DROP COLUMN unit_count,
    DROP COLUMN release_priority,
    DROP COLUMN dispatch_by;
ALTER TABLE outbound_wave_shipments RENAME CONSTRAINT outbound_wave_assignments_pkey TO outbound_wave_shipments_pkey;
ALTER TABLE outbound_wave_shipments
    RENAME CONSTRAINT fk_outbound_wave_assignments_shipment TO fk_outbound_wave_shipments_shipment;
-- 波次不能刪除，因此不再需要跟著刪除。
ALTER TABLE outbound_wave_shipments DROP CONSTRAINT fk_outbound_wave_assignments_wave;
ALTER TABLE outbound_wave_shipments ADD CONSTRAINT fk_outbound_wave_shipments_wave
    FOREIGN KEY (wave_id) REFERENCES outbound_waves(id) DEFERRABLE INITIALLY DEFERRED;
CREATE INDEX idx_outbound_wave_shipments_shipment ON outbound_wave_shipments (shipment_id);

-- 波次寫入後不能修改或刪除，做法與操作紀錄相同。
CREATE TRIGGER trg_outbound_waves_append_only
    BEFORE UPDATE OR DELETE ON outbound_waves
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_outbound_wave_shipments_append_only
    BEFORE UPDATE OR DELETE ON outbound_wave_shipments
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- 出貨單紀錄加上操作的人與原因；系統做的不填人。收回與調到最前面一定要有原因。
ALTER TABLE outbound_shipment_records ADD COLUMN recorded_by UUID;
ALTER TABLE outbound_shipment_records ADD COLUMN reason VARCHAR(512);
ALTER TABLE outbound_shipment_records DROP CONSTRAINT ck_outbound_shipment_records_type;
ALTER TABLE outbound_shipment_records ADD CONSTRAINT ck_outbound_shipment_records_type CHECK (
    type IN ('CREATED', 'RELEASED', 'UNRELEASED', 'EXPEDITED', 'PICKED', 'PACKED', 'STAGED', 'HANDED_OVER',
             'CANCELLED', 'CANCELLATION_REJECTED'));
ALTER TABLE outbound_shipment_records ADD CONSTRAINT ck_outbound_shipment_records_reason CHECK (
    type NOT IN ('UNRELEASED', 'EXPEDITED') OR (reason IS NOT NULL AND btrim(reason) <> ''));
-- 收回後可以再放行、再收回，所以放行與收回都可能不只一筆；其他動作每張出貨單仍然只有一筆。
DROP INDEX ux_outbound_shipment_records_once;
CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type)
    WHERE type NOT IN ('RELEASED', 'UNRELEASED');

-- 收回時只拿掉儲位，數量仍然保留。
ALTER TABLE stock_operation_records DROP CONSTRAINT ck_stock_operation_records_type;
ALTER TABLE stock_operation_records ADD CONSTRAINT ck_stock_operation_records_type CHECK (
    type IN ('RESERVED', 'LOCATIONS_ASSIGNED', 'LOCATIONS_UNASSIGNED', 'RESERVATION_LOST', 'UNRESERVED'));
