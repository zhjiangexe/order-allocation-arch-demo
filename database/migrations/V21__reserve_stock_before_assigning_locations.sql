-- 配貨分成兩步：RESERVED 只保留數量，ASSIGNED 才決定從哪個儲位拿哪一批。

ALTER TABLE stock_operations DROP CONSTRAINT ck_stock_operations_state;
ALTER TABLE stock_operations ADD CONSTRAINT ck_stock_operations_state
    CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED'));

ALTER TABLE stock_moves DROP CONSTRAINT ck_stock_moves_state;
ALTER TABLE stock_moves ADD CONSTRAINT ck_stock_moves_state
    CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED'));

ALTER TABLE stock_moves DROP CONSTRAINT ck_stock_moves_assigned_at;
ALTER TABLE stock_moves ADD CONSTRAINT ck_stock_moves_assigned_at CHECK (
    (state IN ('CONFIRMED', 'RESERVED') AND assigned_at IS NULL)
    OR (state IN ('ASSIGNED', 'DONE') AND assigned_at IS NOT NULL)
    OR state = 'CANCELLED'
);

-- 加總某商品「已保留、還沒指定儲位」的數量。
CREATE INDEX idx_stock_moves_reserved_sku
    ON stock_moves (owner_id, sku_code, stock_operation_id)
    WHERE state = 'RESERVED';

CREATE OR REPLACE FUNCTION assert_stock_operation(target_stock_operation_id uuid) RETURNS void
    LANGUAGE plpgsql
    AS $$
DECLARE
    target_state VARCHAR(32);
BEGIN
    SELECT state
      INTO target_state
      FROM stock_operations
     WHERE id = target_stock_operation_id;

    IF NOT FOUND THEN
        RETURN;
    END IF;

    IF NOT EXISTS (
        SELECT 1
          FROM stock_moves
         WHERE stock_operation_id = target_stock_operation_id
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock operation must contain at least one move';
    END IF;

    IF EXISTS (
        SELECT 1
          FROM stock_moves
         WHERE stock_operation_id = target_stock_operation_id
           AND state <> target_state
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock operation and move states must be homogeneous';
    END IF;

    IF EXISTS (
        SELECT move.id
          FROM stock_moves move
          LEFT JOIN stock_move_lines move_line ON move_line.move_id = move.id
         WHERE move.stock_operation_id = target_stock_operation_id
         GROUP BY move.id, move.state, move.demand_quantity
        HAVING (move.state IN ('CONFIRMED', 'RESERVED', 'CANCELLED') AND COUNT(move_line.id) <> 0)
            OR (move.state IN ('ASSIGNED', 'DONE')
                AND COALESCE(SUM(move_line.quantity), 0) <> move.demand_quantity)
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock move lines must exactly match the move lifecycle and demand quantity';
    END IF;
END $$;
