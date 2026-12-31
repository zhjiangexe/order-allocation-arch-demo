-- 揀貨工作記下由誰揀、何時開始；一個人手上同時只有一張還沒揀完的工作。
ALTER TABLE outbound_picking_works ADD COLUMN picker_id UUID;
ALTER TABLE outbound_picking_works ADD COLUMN started_at TIMESTAMPTZ;
-- 升級前已經開始的工作沒有記開始時間，用第一筆確認的時間補上。
UPDATE outbound_picking_works work
   SET started_at = COALESCE(
       (SELECT min(task.confirmed_at) FROM outbound_pick_tasks task WHERE task.work_id = work.id),
       CURRENT_TIMESTAMP)
 WHERE work.status IN ('IN_PROGRESS', 'EXCEPTION', 'COMPLETED');
ALTER TABLE outbound_picking_works ADD CONSTRAINT ck_outbound_picking_works_started CHECK (
    (status <> 'OPEN' OR started_at IS NULL)
    AND (status NOT IN ('IN_PROGRESS', 'EXCEPTION', 'COMPLETED') OR started_at IS NOT NULL)
    AND (picker_id IS NULL OR started_at IS NOT NULL));
CREATE UNIQUE INDEX ux_outbound_picking_works_picker ON outbound_picking_works (picker_id)
    WHERE picker_id IS NOT NULL AND status IN ('IN_PROGRESS', 'EXCEPTION');

-- 每一筆揀貨記下是誰確認的；掃不過改用手動確認時要寫原因。
ALTER TABLE outbound_pick_tasks ADD COLUMN picked_by UUID;
ALTER TABLE outbound_pick_tasks ADD COLUMN unscannable_reason VARCHAR(512);
ALTER TABLE outbound_pick_tasks ADD CONSTRAINT ck_outbound_pick_tasks_picked_by CHECK (
    status IN ('PICKED', 'SHORT_PICKED') OR (picked_by IS NULL AND unscannable_reason IS NULL));
ALTER TABLE outbound_pick_tasks ADD CONSTRAINT ck_outbound_pick_tasks_unscannable_reason CHECK (
    unscannable_reason IS NULL OR btrim(unscannable_reason) <> '');

-- 出貨單紀錄多兩種：開始揀貨、換人接手（要寫原因，可以不只一次）。
ALTER TABLE outbound_shipment_records DROP CONSTRAINT ck_outbound_shipment_records_type;
ALTER TABLE outbound_shipment_records ADD CONSTRAINT ck_outbound_shipment_records_type CHECK (
    type IN ('CREATED', 'RELEASED', 'UNRELEASED', 'EXPEDITED', 'PICKING_STARTED', 'PICKING_TAKEN_OVER', 'PICKED',
             'PACKED', 'STAGED', 'HANDED_OVER', 'CANCELLED', 'CANCELLATION_REJECTED'));
ALTER TABLE outbound_shipment_records DROP CONSTRAINT ck_outbound_shipment_records_reason;
ALTER TABLE outbound_shipment_records ADD CONSTRAINT ck_outbound_shipment_records_reason CHECK (
    type NOT IN ('UNRELEASED', 'EXPEDITED', 'PICKING_TAKEN_OVER') OR (reason IS NOT NULL AND btrim(reason) <> ''));
DROP INDEX ux_outbound_shipment_records_once;
CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type)
    WHERE type NOT IN ('RELEASED', 'UNRELEASED', 'PICKING_TAKEN_OVER');
