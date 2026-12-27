-- 儲位代碼只需要在同一座倉庫內不重複，例如每座倉庫都可以有 A-01。
ALTER TABLE stock_locations DROP CONSTRAINT uq_stock_locations_code;
ALTER TABLE stock_locations ADD CONSTRAINT uq_stock_locations_facility_code
    UNIQUE NULLS NOT DISTINCT (facility_id, code);

-- 沒有儲位的倉庫不能收貨也不能出貨，分配給貨主後收到的訂單會無法處理。
CREATE FUNCTION require_facility_location() RETURNS trigger
    LANGUAGE plpgsql AS $$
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

-- 倉庫、貨主與儲位的操作紀錄：誰在何時新增或修改、改前與改後、原因。新增時沒有改前的內容。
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
    CONSTRAINT facility_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_facility_records_before CHECK ((code_before IS NULL) = (name_before IS NULL)),
    CONSTRAINT ck_facility_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT fk_facility_records_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

CREATE INDEX idx_facility_records_facility
    ON facility_records (facility_id, id);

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
    CONSTRAINT owner_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_owner_records_before CHECK (
        (code_before IS NULL) = (name_before IS NULL)
        AND (code_before IS NULL) = (facility_ids_before IS NULL)),
    CONSTRAINT ck_owner_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT fk_owner_records_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);

CREATE INDEX idx_owner_records_owner
    ON owner_records (owner_id, id);

CREATE TABLE stock_location_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    location_id UUID NOT NULL,
    code_before VARCHAR(64),
    name_before VARCHAR(255),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT stock_location_records_pkey PRIMARY KEY (id),
    CONSTRAINT ck_stock_location_records_before CHECK ((code_before IS NULL) = (name_before IS NULL)),
    CONSTRAINT ck_stock_location_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT fk_stock_location_records_location FOREIGN KEY (location_id) REFERENCES stock_locations(id)
);

CREATE INDEX idx_stock_location_records_location
    ON stock_location_records (location_id, id);

CREATE TRIGGER trg_facility_records_append_only
    BEFORE UPDATE OR DELETE ON facility_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_owner_records_append_only
    BEFORE UPDATE OR DELETE ON owner_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
CREATE TRIGGER trg_stock_location_records_append_only
    BEFORE UPDATE OR DELETE ON stock_location_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();
