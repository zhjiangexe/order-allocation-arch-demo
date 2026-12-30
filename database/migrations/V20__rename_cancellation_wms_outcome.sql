-- 取消流程的欄位與狀態跟著模組改名為 outbound。限制條件與索引寫死舊的狀態名稱，因此先移除，改完資料再重建。
ALTER TABLE cancellation_processes DROP CONSTRAINT ck_cancellation_process_state;
DROP INDEX ux_cancellation_process_active_order;

UPDATE cancellation_processes SET state = 'WAITING_OUTBOUND' WHERE state = 'WAITING_WMS';

ALTER TABLE cancellation_processes ADD CONSTRAINT ck_cancellation_process_state CHECK (
    state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING', 'COMPLETED', 'REJECTED', 'CONFLICT'));
CREATE UNIQUE INDEX ux_cancellation_process_active_order
    ON cancellation_processes (order_id)
    WHERE state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING');

ALTER TABLE cancellation_processes RENAME COLUMN wms_outcome TO outbound_outcome;
ALTER TABLE cancellation_processes RENAME CONSTRAINT ck_cancellation_wms_outcome TO ck_cancellation_outbound_outcome;
