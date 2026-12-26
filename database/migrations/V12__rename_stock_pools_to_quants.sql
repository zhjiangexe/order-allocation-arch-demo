-- 資料表改用程式與詞彙表的名稱 StockQuant：一列是一個貨主、庫位、SKU、入庫日與效期的餘額，不是總池。只改名，不動資料。
-- 檢查保留數量的 function 內文寫死舊名稱，因此先移除，改名後重建。
DROP TRIGGER ck_stock_move_lines_reserved_pool ON stock_move_lines;
DROP TRIGGER ck_stock_moves_reserved_pool ON stock_moves;
DROP TRIGGER ck_stock_pools_reserved_move_lines ON stock_pools;
DROP FUNCTION enforce_stock_pool_reservation();
DROP FUNCTION assert_stock_pool_reservation(uuid);

ALTER TABLE stock_pools RENAME TO stock_quants;
ALTER TABLE stock_quants RENAME CONSTRAINT ck_stock_pools_location_usage_internal TO ck_stock_quants_location_usage_internal;
ALTER TABLE stock_quants RENAME CONSTRAINT ck_stock_pools_on_hand_non_negative TO ck_stock_quants_on_hand_non_negative;
ALTER TABLE stock_quants RENAME CONSTRAINT ck_stock_pools_reserved_non_negative TO ck_stock_quants_reserved_non_negative;
ALTER TABLE stock_quants RENAME CONSTRAINT ck_stock_pools_reserved_not_above_on_hand TO ck_stock_quants_reserved_not_above_on_hand;
ALTER TABLE stock_quants RENAME CONSTRAINT stock_pools_pkey TO stock_quants_pkey;
ALTER TABLE stock_quants RENAME CONSTRAINT uq_stock_pools_batch TO uq_stock_quants_batch;
ALTER TABLE stock_quants RENAME CONSTRAINT fk_stock_pools_internal_location TO fk_stock_quants_internal_location;
ALTER TABLE stock_quants RENAME CONSTRAINT fk_stock_pools_sku TO fk_stock_quants_sku;
ALTER INDEX idx_stock_pools_fefo RENAME TO idx_stock_quants_fefo;

ALTER TABLE stock_move_lines RENAME COLUMN stock_pool_id TO stock_quant_id;
ALTER TABLE stock_move_lines RENAME CONSTRAINT uq_stock_move_lines_move_pool TO uq_stock_move_lines_move_quant;
ALTER TABLE stock_move_lines RENAME CONSTRAINT fk_stock_move_lines_stock_pool TO fk_stock_move_lines_stock_quant;
ALTER INDEX idx_stock_move_lines_stock_pool RENAME TO idx_stock_move_lines_stock_quant;

CREATE FUNCTION assert_stock_quant_reservation(target_stock_quant_id uuid) RETURNS void
    LANGUAGE plpgsql
    AS $$
DECLARE
    stored_quantity INTEGER;
    derived_quantity BIGINT;
BEGIN
    SELECT reserved_quantity
      INTO stored_quantity
      FROM stock_quants
     WHERE id = target_stock_quant_id;

    IF NOT FOUND THEN
        RETURN;
    END IF;

    SELECT COALESCE(SUM(move_line.quantity), 0)
      INTO derived_quantity
      FROM stock_move_lines move_line
      JOIN stock_moves move ON move.id = move_line.move_id
     WHERE move_line.stock_quant_id = target_stock_quant_id
       AND move.state = 'ASSIGNED';

    IF stored_quantity <> derived_quantity THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock quant reserved quantity must equal assigned move-line quantity';
    END IF;
END $$;

CREATE FUNCTION enforce_stock_quant_reservation() RETURNS trigger
    LANGUAGE plpgsql
    AS $$
DECLARE
    quant_id UUID;
BEGIN
    IF TG_TABLE_NAME = 'stock_quants' THEN
        PERFORM assert_stock_quant_reservation(COALESCE(NEW.id, OLD.id));
    ELSIF TG_TABLE_NAME = 'stock_move_lines' THEN
        IF TG_OP <> 'INSERT' THEN
            PERFORM assert_stock_quant_reservation(OLD.stock_quant_id);
        END IF;
        IF TG_OP <> 'DELETE' AND NEW.stock_quant_id IS DISTINCT FROM OLD.stock_quant_id THEN
            PERFORM assert_stock_quant_reservation(NEW.stock_quant_id);
        ELSIF TG_OP = 'INSERT' THEN
            PERFORM assert_stock_quant_reservation(NEW.stock_quant_id);
        END IF;
    ELSE
        FOR quant_id IN
            SELECT DISTINCT stock_quant_id
              FROM stock_move_lines
             WHERE move_id = COALESCE(NEW.id, OLD.id)
        LOOP
            PERFORM assert_stock_quant_reservation(quant_id);
        END LOOP;
    END IF;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER ck_stock_move_lines_reserved_quant
    AFTER INSERT OR DELETE OR UPDATE ON stock_move_lines
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_quant_reservation();

CREATE CONSTRAINT TRIGGER ck_stock_moves_reserved_quant
    AFTER UPDATE OF state ON stock_moves
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_quant_reservation();

CREATE CONSTRAINT TRIGGER ck_stock_quants_reserved_move_lines
    AFTER INSERT OR UPDATE OF reserved_quantity ON stock_quants
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_quant_reservation();
