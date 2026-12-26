-- 上架後等待庫存增加：記錄從何時開始等，超過期限標示需要處理。
-- 這次更新前已上架的紀錄從現在起算，讓排程自動補送，而不是一更新就全部變成需要處理。
ALTER TABLE inbound_putaways ADD COLUMN stock_update_started_at TIMESTAMPTZ;
UPDATE inbound_putaways SET stock_update_started_at = CURRENT_TIMESTAMP;
ALTER TABLE inbound_putaways ALTER COLUMN stock_update_started_at SET NOT NULL;

ALTER TABLE inbound_putaways DROP CONSTRAINT ck_inbound_putaways_status;
ALTER TABLE inbound_putaways ADD CONSTRAINT ck_inbound_putaways_status CHECK (
    status IN ('STOCK_UPDATING', 'NEEDS_ATTENTION', 'STOCKED'));

CREATE INDEX idx_inbound_putaways_stock_updating
    ON inbound_putaways (stock_update_started_at, id)
    WHERE status = 'STOCK_UPDATING';
