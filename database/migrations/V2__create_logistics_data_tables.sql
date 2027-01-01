-- 貨主、商品、規格與倉庫主檔，以及它們的操作紀錄。複合外鍵維持貨主與 SKU 的參照完整性。

CREATE TABLE owners (
    id UUID NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    CONSTRAINT owners_pkey PRIMARY KEY (id),
    CONSTRAINT uq_owners_code UNIQUE (code)
);

CREATE TABLE facilities (
    id UUID NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    CONSTRAINT facilities_pkey PRIMARY KEY (id),
    CONSTRAINT uq_facilities_code UNIQUE (code)
);

CREATE TABLE owner_facilities (
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    CONSTRAINT owner_facilities_pkey PRIMARY KEY (owner_id, facility_id),
    CONSTRAINT fk_owner_facilities_facility FOREIGN KEY (facility_id) REFERENCES facilities(id),
    CONSTRAINT fk_owner_facilities_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);

-- 貨主與倉庫的操作紀錄：誰在何時新增或修改、改前與改後、原因。新增時沒有改前的內容。
CREATE TABLE owner_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    owner_id UUID NOT NULL,
    code_before VARCHAR(64),
    name_before VARCHAR(255),
    facility_ids_before UUID[],
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    facility_ids UUID[] NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_owner_records_before CHECK (
        (code_before IS NULL) = (name_before IS NULL)
        AND (code_before IS NULL) = (facility_ids_before IS NULL)),
    CONSTRAINT ck_owner_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT owner_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_owner_records_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);

CREATE INDEX idx_owner_records_owner
    ON owner_records (owner_id, id);

CREATE TABLE facility_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    facility_id UUID NOT NULL,
    code_before VARCHAR(64),
    name_before VARCHAR(255),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_facility_records_before CHECK ((code_before IS NULL) = (name_before IS NULL)),
    CONSTRAINT ck_facility_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT facility_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_facility_records_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

CREATE INDEX idx_facility_records_facility
    ON facility_records (facility_id, id);

-- 物流商：貨交給誰送。重量是否必填、多箱能不能共用一個物流單號是各家的規定，包裝時照這裡檢查。
-- 停用之後新訂單不能再指定它；已經指定的訂單不受影響。
CREATE TABLE carriers (
    id UUID NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    weight_required BOOLEAN NOT NULL,
    shared_tracking_no_allowed BOOLEAN NOT NULL,
    disabled BOOLEAN NOT NULL,
    CONSTRAINT carriers_pkey PRIMARY KEY (id),
    CONSTRAINT uq_carriers_code UNIQUE (code)
);

-- 物流商的操作紀錄，做法與貨主、倉庫的相同。
CREATE TABLE carrier_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    carrier_id UUID NOT NULL,
    code_before VARCHAR(64),
    name_before VARCHAR(255),
    weight_required_before BOOLEAN,
    shared_tracking_no_allowed_before BOOLEAN,
    disabled_before BOOLEAN,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    weight_required BOOLEAN NOT NULL,
    shared_tracking_no_allowed BOOLEAN NOT NULL,
    disabled BOOLEAN NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_carrier_records_before CHECK (
        (code_before IS NULL) = (name_before IS NULL)
        AND (code_before IS NULL) = (weight_required_before IS NULL)
        AND (code_before IS NULL) = (shared_tracking_no_allowed_before IS NULL)
        AND (code_before IS NULL) = (disabled_before IS NULL)),
    CONSTRAINT ck_carrier_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT carrier_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_carrier_records_carrier FOREIGN KEY (carrier_id) REFERENCES carriers(id)
);

CREATE INDEX idx_carrier_records_carrier
    ON carrier_records (carrier_id, id);

CREATE TABLE products (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    product_code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    temperature_zone VARCHAR(32) NOT NULL,
    -- 是否有效期屬於「款」，底下的規格共用。
    has_expiry_date BOOLEAN DEFAULT true NOT NULL,
    -- 複查時差幾件以內，數的人自己就能確認；空的表示用系統預設，貴重品可以設 0。
    recount_difference_limit INTEGER,
    -- 出貨時至少還要剩幾天才到期；訂單可以另外指定。沒有效期的商品只能是 0。
    min_remaining_days INTEGER DEFAULT 0 NOT NULL,
    CONSTRAINT ck_products_min_remaining_days CHECK (min_remaining_days BETWEEN 0 AND 3650),
    CONSTRAINT ck_products_min_remaining_days_expiry CHECK (has_expiry_date OR min_remaining_days = 0),
    CONSTRAINT ck_products_recount_difference_limit CHECK (recount_difference_limit >= 0),
    CONSTRAINT ck_products_temperature_zone CHECK (temperature_zone IN ('AMBIENT', 'CHILLED', 'FROZEN')),
    CONSTRAINT products_pkey PRIMARY KEY (id),
    CONSTRAINT uq_products_owner_code UNIQUE (owner_id, product_code),
    CONSTRAINT fk_products_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);

CREATE TABLE skus (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    product_code VARCHAR(64) NOT NULL,
    spec_name VARCHAR(255) NOT NULL,
    weight_gram INTEGER NOT NULL,
    -- 規格可以有條碼，現場用它掃描；沒有條碼時改掃規格編碼。同一個貨主的條碼不能重複。
    barcode VARCHAR(64),
    CONSTRAINT ck_skus_barcode CHECK (barcode IS NULL OR (barcode <> '' AND barcode = btrim(barcode))),
    CONSTRAINT ck_skus_weight_positive CHECK (weight_gram > 0),
    CONSTRAINT skus_pkey PRIMARY KEY (id),
    CONSTRAINT uq_skus_owner_code UNIQUE (owner_id, sku_code),
    CONSTRAINT fk_skus_product FOREIGN KEY (owner_id, product_code) REFERENCES products(owner_id, product_code)
);

CREATE INDEX idx_skus_product
    ON skus (owner_id, product_code);

CREATE UNIQUE INDEX ux_skus_owner_barcode
    ON skus (owner_id, barcode)
    WHERE barcode IS NOT NULL;

-- 商品的操作紀錄：誰在何時新增或修改、改前與改後、原因。
CREATE TABLE product_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    product_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    sku_code VARCHAR(64),
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_product_records_sku CHECK ((type LIKE 'SKU%') = (sku_code IS NOT NULL)),
    CONSTRAINT ck_product_records_type CHECK (
        type IN ('PRODUCT_CREATED', 'PRODUCT_UPDATED', 'SKU_ADDED', 'SKU_UPDATED')),
    CONSTRAINT ck_product_records_update_reason CHECK (
        type IN ('PRODUCT_CREATED', 'SKU_ADDED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT product_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_product_records_product FOREIGN KEY (product_id) REFERENCES products(id)
);

CREATE INDEX idx_product_records_product
    ON product_records (product_id, id);

CREATE TABLE product_record_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    field VARCHAR(32) NOT NULL,
    value_before VARCHAR(255),
    value_after VARCHAR(255),
    -- 條碼可以清除，所以「改後」可以沒有內容；改前與改後不會同時沒有。
    CONSTRAINT ck_product_record_changes_value CHECK (value_before IS NOT NULL OR value_after IS NOT NULL),
    CONSTRAINT product_record_changes_pkey PRIMARY KEY (id),
    CONSTRAINT fk_product_record_changes_record FOREIGN KEY (record_id) REFERENCES product_records(id)
);

CREATE INDEX idx_product_record_changes_record
    ON product_record_changes (record_id, id);

-- 紀錄只能新增；寫錯時再新增一筆更正，不改舊的。其他模組的紀錄表也用這個 function。
CREATE FUNCTION reject_record_change()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION '% only accepts new rows', TG_TABLE_NAME USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER trg_facility_records_append_only
    BEFORE DELETE OR UPDATE ON facility_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_carrier_records_append_only
    BEFORE DELETE OR UPDATE ON carrier_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_owner_records_append_only
    BEFORE DELETE OR UPDATE ON owner_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_product_record_changes_append_only
    BEFORE DELETE OR UPDATE ON product_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_product_records_append_only
    BEFORE DELETE OR UPDATE ON product_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- 已經上架或有過庫存的商品，改變「是否有效期」會讓既有資料互相矛盾。
CREATE FUNCTION reject_expiry_setting_change()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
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
    FOR EACH ROW WHEN (OLD.has_expiry_date <> NEW.has_expiry_date)
    EXECUTE FUNCTION reject_expiry_setting_change();

-- 沒有儲位的倉庫不能收貨也不能出貨，分配給貨主後收到的訂單會無法處理。
CREATE FUNCTION require_facility_location()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM stock_locations WHERE facility_id = NEW.facility_id AND usage = 'INTERNAL'
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            CONSTRAINT = 'ck_owner_facilities_facility_has_location',
            MESSAGE = 'ck_owner_facilities_facility_has_location: the facility has no location yet';
    END IF;
    RETURN NEW;
END $$;

CREATE TRIGGER ck_owner_facilities_facility_has_location
    BEFORE INSERT ON owner_facilities
    FOR EACH ROW EXECUTE FUNCTION require_facility_location();
