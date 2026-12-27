-- 是否有效期屬於「款」，底下的規格共用；既有商品都有效期。
ALTER TABLE products ADD COLUMN has_expiry_date BOOLEAN NOT NULL DEFAULT TRUE;

-- 沒有效期的商品，效期是空的；同一天入庫的仍視為同一批。
ALTER TABLE stock_quants ALTER COLUMN expiry_date DROP NOT NULL;
ALTER TABLE stock_quants DROP CONSTRAINT uq_stock_quants_batch;
ALTER TABLE stock_quants ADD CONSTRAINT uq_stock_quants_batch
    UNIQUE NULLS NOT DISTINCT (owner_id, location_id, sku_code, in_date, expiry_date);
ALTER TABLE stock_receipt_requests ALTER COLUMN expiry_date DROP NOT NULL;
ALTER TABLE inbound_putaways ALTER COLUMN expiry_date DROP NOT NULL;

-- 上架與庫存的效期必須符合商品的設定。鎖住商品，避免同時有人修改這個設定。
CREATE FUNCTION assert_expiry_date(target_owner_id UUID, target_sku_code VARCHAR, target_expiry_date DATE) RETURNS void
    LANGUAGE plpgsql AS $$
DECLARE
    expiry_date_required BOOLEAN;
BEGIN
    SELECT product.has_expiry_date
      INTO expiry_date_required
      FROM skus sku
      JOIN products product ON product.owner_id = sku.owner_id AND product.product_code = sku.product_code
     WHERE sku.owner_id = target_owner_id
       AND sku.sku_code = target_sku_code
       FOR SHARE OF product;

    IF expiry_date_required <> (target_expiry_date IS NOT NULL) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            CONSTRAINT = 'ck_expiry_date_matches_product',
            MESSAGE = 'ck_expiry_date_matches_product: expiry date must match the product setting';
    END IF;
END $$;

CREATE FUNCTION enforce_stock_quant_expiry_date() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    PERFORM assert_expiry_date(NEW.owner_id, NEW.sku_code, NEW.expiry_date);
    RETURN NULL;
END $$;

CREATE FUNCTION enforce_inbound_putaway_expiry_date() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    PERFORM assert_expiry_date(inbound_order.owner_id, NEW.sku_code, NEW.expiry_date)
       FROM inbound_arrivals arrival
       JOIN inbound_orders inbound_order ON inbound_order.id = arrival.inbound_order_id
      WHERE arrival.id = NEW.arrival_id;
    RETURN NULL;
END $$;

-- 商品與效期在寫入後不會再變，因此只檢查新增。
CREATE TRIGGER ck_stock_quants_expiry_date
    AFTER INSERT ON stock_quants
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_quant_expiry_date();
CREATE TRIGGER ck_inbound_putaways_expiry_date
    AFTER INSERT ON inbound_putaways
    FOR EACH ROW EXECUTE FUNCTION enforce_inbound_putaway_expiry_date();

-- 已經上架或有過庫存的商品，改變這個設定會讓既有資料互相矛盾。
CREATE FUNCTION reject_expiry_setting_change() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1
          FROM skus sku
          JOIN stock_quants quant ON quant.owner_id = sku.owner_id AND quant.sku_code = sku.sku_code
         WHERE sku.owner_id = NEW.owner_id AND sku.product_code = NEW.product_code
    ) OR EXISTS (
        SELECT 1
          FROM skus sku
          JOIN inbound_orders inbound_order ON inbound_order.owner_id = sku.owner_id
          JOIN inbound_arrivals arrival ON arrival.inbound_order_id = inbound_order.id
          JOIN inbound_putaways putaway ON putaway.arrival_id = arrival.id AND putaway.sku_code = sku.sku_code
         WHERE sku.owner_id = NEW.owner_id AND sku.product_code = NEW.product_code
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            CONSTRAINT = 'ck_products_expiry_setting_unused',
            MESSAGE = 'ck_products_expiry_setting_unused: the product has already been put away';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER ck_products_expiry_setting_unused
    BEFORE UPDATE ON products
    FOR EACH ROW
    WHEN (OLD.has_expiry_date <> NEW.has_expiry_date)
    EXECUTE FUNCTION reject_expiry_setting_change();

-- 商品的操作紀錄：誰在何時新增或修改、改前與改後、原因。
CREATE TABLE product_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    product_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    sku_code VARCHAR(64),
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT product_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_product_records_type CHECK (
        type IN ('PRODUCT_CREATED', 'PRODUCT_UPDATED', 'SKU_ADDED', 'SKU_UPDATED')),
    CONSTRAINT ck_product_records_sku CHECK ((type LIKE 'SKU%') = (sku_code IS NOT NULL)),
    CONSTRAINT ck_product_records_update_reason CHECK (
        type IN ('PRODUCT_CREATED', 'SKU_ADDED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT fk_product_records_product FOREIGN KEY (product_id) REFERENCES products(id)
);

CREATE INDEX idx_product_records_product
    ON product_records (product_id, id);

CREATE TABLE product_record_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    field VARCHAR(32) NOT NULL,
    value_before VARCHAR(255),
    value_after VARCHAR(255) NOT NULL,
    CONSTRAINT product_record_changes_pkey PRIMARY KEY (id),
    CONSTRAINT fk_product_record_changes_record FOREIGN KEY (record_id) REFERENCES product_records(id)
);

CREATE INDEX idx_product_record_changes_record
    ON product_record_changes (record_id, id);

CREATE TRIGGER trg_product_records_append_only
    BEFORE UPDATE OR DELETE ON product_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_product_record_changes_append_only
    BEFORE UPDATE OR DELETE ON product_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
