-- 庫存紀錄的「釋放庫存」從 RELEASED 改名為 UNRESERVED，與 RESERVED 成對。
-- release 在整個系統只留給出貨單的「放行」，不再有兩個意思。
--
-- 紀錄表只能新增。這裡改的是代碼名稱，不是紀錄的內容：
-- 在同一個交易內暫時關閉保護，只改這一個值，改完立刻恢復。
ALTER TABLE stock_operation_records DROP CONSTRAINT ck_stock_operation_records_type;

ALTER TABLE stock_operation_records DISABLE TRIGGER trg_stock_operation_records_append_only;
UPDATE stock_operation_records SET type = 'UNRESERVED' WHERE type = 'RELEASED';
ALTER TABLE stock_operation_records ENABLE TRIGGER trg_stock_operation_records_append_only;

ALTER TABLE stock_operation_records ADD CONSTRAINT ck_stock_operation_records_type CHECK (
    type IN ('RESERVED', 'LOCATIONS_ASSIGNED', 'RESERVATION_LOST', 'UNRESERVED'));
