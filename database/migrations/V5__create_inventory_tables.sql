-- 儲位、庫存餘額、配貨政策、StockOperation／Move 模型，以及庫存的操作紀錄。

CREATE TABLE stock_locations (
    id UUID NOT NULL,
    facility_id UUID,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    usage VARCHAR(32) NOT NULL,
    CONSTRAINT ck_stock_locations_facility_by_usage CHECK (
            (usage =  'INTERNAL' AND facility_id IS NOT NULL)
         OR (usage <> 'INTERNAL' AND facility_id IS NULL)
        ),
    CONSTRAINT ck_stock_locations_usage CHECK (usage IN ('INTERNAL', 'SUPPLIER', 'CUSTOMER', 'INVENTORY')),
    CONSTRAINT stock_locations_pkey PRIMARY KEY (id),
    -- 儲位代碼只需要在同一座倉庫內不重複，例如每座倉庫都可以有 A-01。
    CONSTRAINT uq_stock_locations_facility_code UNIQUE NULLS NOT DISTINCT (facility_id, code),
    CONSTRAINT uq_stock_locations_id_facility UNIQUE (id, facility_id),
    CONSTRAINT uq_stock_locations_id_usage UNIQUE (id, usage),
    CONSTRAINT fk_stock_locations_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

-- 儲位的操作紀錄，做法與貨主、倉庫的相同。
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
    CONSTRAINT ck_stock_location_records_before CHECK ((code_before IS NULL) = (name_before IS NULL)),
    CONSTRAINT ck_stock_location_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT stock_location_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_location_records_location FOREIGN KEY (location_id) REFERENCES stock_locations(id)
);

CREATE INDEX idx_stock_location_records_location
    ON stock_location_records (location_id, id);

-- 一列是一個貨主、儲位、SKU、入庫日與效期的餘額，不是總池。
CREATE TABLE stock_quants (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    location_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    in_date DATE NOT NULL,
    -- 沒有效期的商品，效期是空的；同一天入庫的仍視為同一批。
    expiry_date DATE,
    location_usage VARCHAR(32) DEFAULT 'INTERNAL' NOT NULL,
    on_hand_quantity INTEGER NOT NULL,
    reserved_quantity INTEGER DEFAULT 0 NOT NULL,
    version BIGINT DEFAULT 0 NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    CONSTRAINT ck_stock_quants_location_usage_internal CHECK (location_usage = 'INTERNAL'),
    CONSTRAINT ck_stock_quants_on_hand_non_negative CHECK (on_hand_quantity >= 0),
    CONSTRAINT ck_stock_quants_reserved_non_negative CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_stock_quants_reserved_not_above_on_hand CHECK (reserved_quantity <= on_hand_quantity),
    CONSTRAINT stock_quants_pkey PRIMARY KEY (id),
    CONSTRAINT uq_stock_quants_batch UNIQUE NULLS NOT DISTINCT (owner_id, location_id, sku_code, in_date, expiry_date),
    CONSTRAINT fk_stock_quants_internal_location FOREIGN KEY (location_id, location_usage) REFERENCES stock_locations(id, usage),
    CONSTRAINT fk_stock_quants_sku FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)
);

-- 配貨一次比對整座倉庫的庫存，儲位不是篩選條件；單一儲位的查詢由 uq_stock_quants_batch 支援。
CREATE INDEX idx_stock_quants_fefo
    ON stock_quants (owner_id, sku_code, expiry_date, in_date, id);

-- 等複查的儲位：揀貨時找不到、發現壞掉，或有人回報數量不對，那一格的那個商品就不再配給別張單，複查完才解開。
-- 一格一個商品同時只有一筆還沒複查的。
CREATE TABLE stock_recounts (
    id UUID NOT NULL,
    owner_id UUID NOT NULL,
    location_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    opened_at TIMESTAMPTZ NOT NULL,
    -- 還沒複查完是空的。
    closed_at TIMESTAMPTZ,
    CONSTRAINT stock_recounts_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_recounts_location FOREIGN KEY (location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_recounts_sku FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)
);

CREATE UNIQUE INDEX ux_stock_recounts_open ON stock_recounts (owner_id, location_id, sku_code)
    WHERE closed_at IS NULL;

-- 為什麼要複查；同一格還沒複查完之前，可能有好幾個人回報。
CREATE TABLE stock_recount_reports (
    -- 揀貨時的回報用那一筆揀貨任務的編號，取消後沒放回的用倉庫那一筆回報的編號，其他由畫面產生；重送時認得出是同一筆。
    id UUID NOT NULL,
    recount_id UUID NOT NULL,
    cause VARCHAR(32) NOT NULL,
    -- 揀貨時缺幾件，或取消後幾件沒放回；只是說數量不對時是空的。
    quantity INTEGER,
    reason VARCHAR(512),
    reported_at TIMESTAMPTZ NOT NULL,
    reported_by UUID,
    CONSTRAINT ck_stock_recount_reports_cause CHECK (cause IN ('NOT_FOUND', 'DAMAGED', 'UNRETURNED', 'REQUESTED')),
    CONSTRAINT ck_stock_recount_reports_quantity CHECK (
        CASE WHEN cause = 'REQUESTED' THEN quantity IS NULL ELSE COALESCE(quantity, 0) > 0 END),
    CONSTRAINT ck_stock_recount_reports_reason CHECK (
        cause NOT IN ('UNRETURNED', 'REQUESTED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT stock_recount_reports_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_recount_reports_recount FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)
);

CREATE INDEX idx_stock_recount_reports_recount ON stock_recount_reports (recount_id, reported_at);

-- 每一次數到的結果。差太多時要由別人確認；別人也可以退回重數，所以一次複查可能數好幾次。
CREATE TABLE stock_counts (
    id UUID NOT NULL,
    recount_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    confirmation_required BOOLEAN NOT NULL,
    note VARCHAR(512),
    counted_at TIMESTAMPTZ NOT NULL,
    counted_by UUID,
    -- 由別人確認或退回時才有。
    decided_at TIMESTAMPTZ,
    decided_by UUID,
    rejection_reason VARCHAR(512),
    CONSTRAINT ck_stock_counts_decided CHECK (
        (decided_at IS NOT NULL) = (confirmation_required AND status <> 'AWAITING_CONFIRMATION')),
    CONSTRAINT ck_stock_counts_another_person CHECK (status <> 'APPLIED' OR decided_by IS NULL OR decided_by <> counted_by),
    CONSTRAINT ck_stock_counts_rejection_reason CHECK (
        (status = 'REJECTED') = (COALESCE(btrim(rejection_reason), '') <> '')),
    CONSTRAINT ck_stock_counts_status CHECK (
        status = 'APPLIED' OR (confirmation_required AND status IN ('AWAITING_CONFIRMATION', 'REJECTED'))),
    CONSTRAINT stock_counts_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_counts_recount FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)
);

CREATE INDEX idx_stock_counts_recount ON stock_counts (recount_id, counted_at);
CREATE INDEX idx_stock_counts_self_confirmed ON stock_counts (counted_by, counted_at)
    WHERE NOT confirmation_required;
CREATE UNIQUE INDEX ux_stock_counts_undecided ON stock_counts (recount_id)
    WHERE status <> 'REJECTED';

-- 一種效期一行。帳上的數量已經扣掉揀走、還沒出貨的，所以可以直接和架上數到的比。
CREATE TABLE stock_count_lines (
    count_id UUID NOT NULL,
    expiry_date DATE,
    shelf_quantity INTEGER NOT NULL,
    -- 可以出的幾件；壞的不算在內，確認後從庫存扣掉。
    good_quantity INTEGER NOT NULL,
    damaged_quantity INTEGER NOT NULL,
    CONSTRAINT ck_stock_count_lines_quantities CHECK (
        shelf_quantity >= 0 AND good_quantity >= 0 AND damaged_quantity >= 0),
    CONSTRAINT uq_stock_count_lines_expiry UNIQUE NULLS NOT DISTINCT (count_id, expiry_date),
    CONSTRAINT fk_stock_count_lines_count FOREIGN KEY (count_id) REFERENCES stock_counts(id)
);

-- Logistics Data → Inventory 的唯讀來源 View：複查要用的商品設定，也就是是否有效期與另外設定的門檻。
CREATE VIEW recount_product_sources AS
SELECT sku.owner_id, sku.sku_code, product.has_expiry_date, product.recount_difference_limit
  FROM skus sku
  JOIN products product ON product.owner_id = sku.owner_id AND product.product_code = sku.product_code;

-- Logistics Data → Inventory 的唯讀來源 View：列出快到期的貨時，查商品設定的出貨時至少剩幾天。
CREATE VIEW short_dated_product_sources AS
SELECT sku.owner_id, sku.sku_code, product.min_remaining_days
  FROM skus sku
  JOIN products product ON product.owner_id = sku.owner_id AND product.product_code = sku.product_code
 WHERE product.has_expiry_date;

-- 可以配給訂單的庫存：等複查的那幾格不算。效期由查詢的人依當天日期判斷。
CREATE VIEW allocatable_stock_quants AS
SELECT quant.id, quant.owner_id, location.facility_id, quant.location_id, quant.sku_code, quant.in_date,
       quant.expiry_date, quant.on_hand_quantity, quant.reserved_quantity
  FROM stock_quants quant
  JOIN stock_locations location ON location.id = quant.location_id
 WHERE NOT EXISTS (
       SELECT 1
         FROM stock_recounts recount
        WHERE recount.owner_id = quant.owner_id
          AND recount.location_id = quant.location_id
          AND recount.sku_code = quant.sku_code
          AND recount.closed_at IS NULL);

-- 可選的覆寫；沒有資料時沿用 application 的 DISPATCH_DATE_FIRST。
CREATE TABLE owner_allocation_policies (
    owner_id UUID NOT NULL,
    sequence_policy VARCHAR(32) DEFAULT 'DISPATCH_DATE_FIRST' NOT NULL,
    CONSTRAINT owner_allocation_policies_sequence_policy_check CHECK (sequence_policy IN ('FIFO', 'DISPATCH_DATE_FIRST')),
    CONSTRAINT owner_allocation_policies_pkey PRIMARY KEY (owner_id),
    CONSTRAINT owner_allocation_policies_owner_id_fkey FOREIGN KEY (owner_id) REFERENCES owners(id)
);

CREATE TABLE stock_operation_types (
    id UUID NOT NULL,
    facility_id UUID NOT NULL,
    code VARCHAR(32) NOT NULL,
    name VARCHAR(255) NOT NULL,
    default_from_location_id UUID NOT NULL,
    default_to_location_id UUID NOT NULL,
    CONSTRAINT ck_stock_operation_types_code CHECK (code IN ('INBOUND', 'OUTBOUND', 'INTERNAL')),
    CONSTRAINT stock_operation_types_pkey PRIMARY KEY (id),
    CONSTRAINT uq_stock_operation_types_facility_code UNIQUE (facility_id, code),
    CONSTRAINT fk_stock_operation_types_facility FOREIGN KEY (facility_id) REFERENCES facilities(id),
    CONSTRAINT fk_stock_operation_types_from_location FOREIGN KEY (default_from_location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_operation_types_to_location FOREIGN KEY (default_to_location_id) REFERENCES stock_locations(id)
);

CREATE TABLE stock_operations (
    id UUID NOT NULL,
    stock_operation_type_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    from_location_id UUID NOT NULL,
    to_location_id UUID NOT NULL,
    dispatch_by TIMESTAMPTZ,
    release_priority INTEGER,
    state VARCHAR(32) DEFAULT 'CONFIRMED' NOT NULL,
    version BIGINT DEFAULT 0 NOT NULL,
    direction VARCHAR(32),
    source_type VARCHAR(32),
    source_id VARCHAR(255),
    allocation_unit_key VARCHAR(128),
    policy_code VARCHAR(64),
    enqueued_at TIMESTAMPTZ,
    CONSTRAINT ck_stock_operations_direction CHECK (direction IS NULL OR direction IN ('INBOUND', 'OUTBOUND', 'INTERNAL')),
    CONSTRAINT ck_stock_operations_scheduling_by_direction CHECK (
            direction IS NULL
         OR (direction = 'INBOUND' AND dispatch_by IS NULL AND release_priority IS NULL)
         OR (direction IN ('OUTBOUND', 'INTERNAL') AND dispatch_by IS NOT NULL
             AND release_priority BETWEEN 0 AND 100)
        ),
    CONSTRAINT ck_stock_operations_source_identity CHECK (
            (direction = 'OUTBOUND'
             AND source_type IS NOT NULL
             AND btrim(source_id) <> ''
             AND btrim(allocation_unit_key) <> ''
             AND policy_code = 'SHIP_COMPLETE'
             AND enqueued_at IS NOT NULL)
            OR
            (direction IS DISTINCT FROM 'OUTBOUND'
             AND source_type IS NULL
             AND source_id IS NULL
             AND allocation_unit_key IS NULL
             AND policy_code IS NULL
             AND enqueued_at IS NULL)
        ),
    CONSTRAINT ck_stock_operations_source_type CHECK (
            source_type IS NULL
            OR source_type IN ('ORDER', 'TRANSFER', 'REPLENISHMENT', 'PRODUCTION', 'MANUAL')
        ),
    -- 配貨分成兩步：RESERVED 只保留數量，ASSIGNED 才決定從哪個儲位拿哪一批。
    CONSTRAINT ck_stock_operations_state CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED')),
    CONSTRAINT stock_operations_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_operations_from_location FOREIGN KEY (from_location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_operations_owner FOREIGN KEY (owner_id) REFERENCES owners(id),
    CONSTRAINT fk_stock_operations_to_location FOREIGN KEY (to_location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_operations_type FOREIGN KEY (stock_operation_type_id) REFERENCES stock_operation_types(id)
);

-- 等待配貨的佇列以倉庫區分。每座倉庫只有一種出貨作業，因此以作業類型代表倉庫。
CREATE INDEX idx_stock_operations_confirmed_scope_queue
    ON stock_operations (owner_id, stock_operation_type_id, enqueued_at, id)
    WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';

CREATE INDEX idx_stock_operations_dispatch_sequence
    ON stock_operations (owner_id, stock_operation_type_id, dispatch_by, enqueued_at, id)
    WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';

CREATE UNIQUE INDEX uq_stock_operations_source_unit
    ON stock_operations (source_type, source_id, allocation_unit_key)
    WHERE source_type IS NOT NULL;

CREATE TABLE stock_moves (
    id UUID NOT NULL,
    stock_operation_id UUID,
    owner_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    from_location_id UUID NOT NULL,
    to_location_id UUID NOT NULL,
    demand_quantity INTEGER NOT NULL,
    state VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP NOT NULL,
    assigned_at TIMESTAMPTZ,
    version BIGINT DEFAULT 0 NOT NULL,
    source_line_id VARCHAR(255),
    line_sequence INTEGER,
    -- 更正與放回到別的儲位不屬於任何作業單，改記那次動作的編號（與 stock_records.reference_id 相同）；建立時就已完成。
    reference_id UUID,
    -- 出貨時至少還要剩幾天，以及照出貨期限算出來的最早效期，建立時固定；逾期才出的單再從當天往後算。
    -- 沒有效期的商品，以及不是出貨的搬運為空。
    min_remaining_days INTEGER,
    min_expiry_date DATE,
    CONSTRAINT ck_stock_moves_expiry_requirement CHECK (
        num_nonnulls(min_remaining_days, min_expiry_date) IN (0, 2) AND min_remaining_days >= 0),
    CONSTRAINT ck_stock_moves_assigned_at CHECK (
            (state IN ('CONFIRMED', 'RESERVED') AND assigned_at IS NULL)
            OR (state IN ('ASSIGNED', 'DONE') AND assigned_at IS NOT NULL)
            OR state = 'CANCELLED'
        ),
    CONSTRAINT ck_stock_moves_reference_done CHECK (
        reference_id IS NULL OR state = 'DONE'),
    CONSTRAINT ck_stock_moves_demand_quantity_positive CHECK (demand_quantity > 0),
    CONSTRAINT ck_stock_moves_origin CHECK (
        num_nonnulls(stock_operation_id, reference_id) = 1),
    CONSTRAINT ck_stock_moves_source_line_identity CHECK (
            (source_line_id IS NULL AND line_sequence IS NULL)
            OR (btrim(source_line_id) <> '' AND line_sequence > 0)
        ),
    CONSTRAINT ck_stock_moves_state CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED')),
    CONSTRAINT stock_moves_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_moves_from_location FOREIGN KEY (from_location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_moves_sku FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code),
    CONSTRAINT fk_stock_moves_stock_operation FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id),
    CONSTRAINT fk_stock_moves_to_location FOREIGN KEY (to_location_id) REFERENCES stock_locations(id)
);

-- 這一筆現在可以拿的最早效期。沒有另外要求時，只要還沒過期。
CREATE FUNCTION earliest_acceptable_expiry(min_expiry_date date, min_remaining_days integer, today date)
RETURNS date LANGUAGE sql IMMUTABLE
RETURN GREATEST(min_expiry_date, today + COALESCE(min_remaining_days, 0));

CREATE INDEX idx_stock_moves_confirmed_operation_sku
    ON stock_moves (stock_operation_id, sku_code)
    WHERE state = 'CONFIRMED';

CREATE INDEX idx_stock_moves_reference
    ON stock_moves (reference_id)
    WHERE reference_id IS NOT NULL;

CREATE INDEX idx_stock_moves_operation_ordered
    ON stock_moves (stock_operation_id, line_sequence, id);

-- 加總某商品「已保留、還沒指定儲位」的數量。
CREATE INDEX idx_stock_moves_reserved_sku
    ON stock_moves (owner_id, sku_code, stock_operation_id)
    WHERE state = 'RESERVED';

CREATE UNIQUE INDEX uq_stock_moves_operation_line_sequence
    ON stock_moves (stock_operation_id, line_sequence)
    WHERE line_sequence IS NOT NULL;

CREATE UNIQUE INDEX uq_stock_moves_operation_source_line
    ON stock_moves (stock_operation_id, source_line_id)
    WHERE source_line_id IS NOT NULL;

CREATE TABLE stock_move_lines (
    id UUID NOT NULL,
    move_id UUID NOT NULL,
    stock_quant_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT ck_stock_move_lines_quantity_positive CHECK (quantity > 0),
    CONSTRAINT stock_move_lines_pkey PRIMARY KEY (id),
    CONSTRAINT uq_stock_move_lines_move_quant UNIQUE (move_id, stock_quant_id),
    CONSTRAINT fk_stock_move_lines_move FOREIGN KEY (move_id) REFERENCES stock_moves(id),
    CONSTRAINT fk_stock_move_lines_stock_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)
);

CREATE INDEX idx_stock_move_lines_stock_quant
    ON stock_move_lines (stock_quant_id);

-- 訂單取消時已經揀走的貨：放回儲位之前繼續占住，不能賣；找不到或放不回去的不再占住，改由複查處理。
-- 一筆揀貨任務可能橫跨同效期、不同入庫日的庫存列，因此每列一筆。
CREATE TABLE stock_putback_holds (
    pick_task_id UUID NOT NULL,
    stock_quant_id UUID NOT NULL,
    stock_operation_id UUID NOT NULL,
    held_quantity INTEGER NOT NULL,
    put_back_quantity INTEGER DEFAULT 0 NOT NULL,
    unreturned_quantity INTEGER DEFAULT 0 NOT NULL,
    held_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_stock_putback_holds_quantities CHECK (
        held_quantity > 0 AND put_back_quantity >= 0 AND unreturned_quantity >= 0
        AND put_back_quantity + unreturned_quantity <= held_quantity),
    CONSTRAINT stock_putback_holds_pkey PRIMARY KEY (pick_task_id, stock_quant_id),
    CONSTRAINT fk_stock_putback_holds_operation FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id),
    CONSTRAINT fk_stock_putback_holds_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)
);

CREATE INDEX idx_stock_putback_holds_operation
    ON stock_putback_holds (stock_operation_id);

CREATE INDEX idx_stock_putback_holds_quant
    ON stock_putback_holds (stock_quant_id);

-- 揀貨時缺的數量，以回報的那一筆揀貨任務編號識別。
-- 從原本的儲位拿掉後，改從別格拿（REASSIGNED）；別格也沒有就等補貨（WAITING），訂單取消時一起取消（CANCELLED）。
CREATE TABLE stock_pick_shortages (
    pick_task_id UUID NOT NULL,
    stock_operation_id UUID NOT NULL,
    move_id UUID NOT NULL,
    location_id UUID NOT NULL,
    recount_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    reason VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    reported_at TIMESTAMPTZ NOT NULL,
    reported_by UUID,
    CONSTRAINT ck_stock_pick_shortages_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_stock_pick_shortages_reason CHECK (reason IN ('NOT_FOUND', 'DAMAGED')),
    CONSTRAINT ck_stock_pick_shortages_status CHECK (status IN ('WAITING', 'REASSIGNED', 'CANCELLED')),
    CONSTRAINT stock_pick_shortages_pkey PRIMARY KEY (pick_task_id),
    CONSTRAINT fk_stock_pick_shortages_location FOREIGN KEY (location_id) REFERENCES stock_locations(id),
    CONSTRAINT fk_stock_pick_shortages_move FOREIGN KEY (move_id) REFERENCES stock_moves(id),
    CONSTRAINT fk_stock_pick_shortages_operation FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id),
    CONSTRAINT fk_stock_pick_shortages_recount FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)
);

CREATE INDEX idx_stock_pick_shortages_waiting ON stock_pick_shortages (reported_at, pick_task_id)
    WHERE status = 'WAITING';

CREATE INDEX idx_stock_pick_shortages_operation ON stock_pick_shortages (stock_operation_id);

CREATE TABLE stock_receipt_requests (
    receipt_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    location_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    in_date DATE NOT NULL,
    expiry_date DATE,
    quantity INTEGER NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_stock_receipt_requests_quantity_positive CHECK (quantity > 0),
    CONSTRAINT stock_receipt_requests_pkey PRIMARY KEY (receipt_id)
);

-- 保留、指定儲位、取消保留與放回的紀錄。
CREATE TABLE stock_operation_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    stock_operation_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    -- 只有回報缺貨、放回儲位與回報沒放回是人做的；其他動作由系統執行，沒有操作的人。
    recorded_by UUID,
    -- 出貨單被收回時只拿掉儲位（LOCATIONS_UNASSIGNED），數量仍然保留。
    -- 訂單取消時，沒揀的放掉（UNRESERVED），已揀的等待放回（HELD_FOR_PUTBACK），放回後才空出來（PUT_BACK）；
    -- 找不到或放不回去的也不再占住（UNRETURNED），由複查處理。
    -- 揀貨時缺了幾件（PICK_SHORTAGE），找到別格的貨就改派（LOCATIONS_REASSIGNED）。
    CONSTRAINT ck_stock_operation_records_type CHECK (
        type IN ('RESERVED', 'LOCATIONS_ASSIGNED', 'LOCATIONS_UNASSIGNED', 'RESERVATION_LOST', 'UNRESERVED',
                 'HELD_FOR_PUTBACK', 'PUT_BACK', 'UNRETURNED', 'PICK_SHORTAGE', 'LOCATIONS_REASSIGNED')),
    CONSTRAINT stock_operation_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_stock_operation_records_operation FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_stock_operation_records_operation
    ON stock_operation_records (stock_operation_id, id);

-- 指定儲位時從哪幾列庫存各拿多少。取消保留會刪掉原本的明細，所以在這裡另外留一份。
CREATE TABLE stock_operation_record_lines (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    stock_quant_id UUID NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT ck_stock_operation_record_lines_quantity CHECK (quantity > 0),
    CONSTRAINT stock_operation_record_lines_pkey PRIMARY KEY (id),
    -- 放回到新開的庫存列時，那一列在同一交易內稍後才寫入。
    CONSTRAINT fk_stock_operation_record_lines_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_stock_operation_record_lines_record FOREIGN KEY (record_id) REFERENCES stock_operation_records(id)
);

CREATE INDEX idx_stock_operation_record_lines_record
    ON stock_operation_record_lines (record_id, id);

-- 庫存異動紀錄：現有數量每次改變時，誰在何時做了什麼、原因。編號遞增，同一時間的多筆仍分得出先後。
CREATE TABLE stock_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    type VARCHAR(32) NOT NULL,
    reference_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    inbound_order_id UUID,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_stock_records_correction_reason CHECK (
        type IN ('RECEIVED', 'SHIPPED', 'PUT_BACK', 'RECOUNTED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT ck_stock_records_type CHECK (
        type IN ('RECEIVED', 'SHIPPED', 'PUT_BACK', 'RECOUNTED', 'LOCATION_CORRECTED', 'EXPIRY_CORRECTED')),
    CONSTRAINT stock_records_pkey PRIMARY KEY (id),
    -- 收貨、出貨、放回或更正的編號；同一次動作只會有一筆紀錄。
    CONSTRAINT uq_stock_records_reference UNIQUE (reference_id),
    CONSTRAINT fk_stock_records_facility FOREIGN KEY (facility_id) REFERENCES facilities(id),
    CONSTRAINT fk_stock_records_owner FOREIGN KEY (owner_id) REFERENCES owners(id)
);

CREATE INDEX idx_stock_records_facility
    ON stock_records (facility_id, id);

-- 這次動作改到哪幾列庫存、改前與改後的現有數量。
CREATE TABLE stock_record_changes (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    record_id BIGINT NOT NULL,
    stock_quant_id UUID NOT NULL,
    on_hand_before INTEGER NOT NULL,
    on_hand_after INTEGER NOT NULL,
    CONSTRAINT ck_stock_record_changes_quantities CHECK (
        on_hand_before >= 0 AND on_hand_after >= 0 AND on_hand_before <> on_hand_after),
    CONSTRAINT stock_record_changes_pkey PRIMARY KEY (id),
    -- 新開的庫存列在同一交易內稍後才寫入，因此交易結束時才檢查。
    CONSTRAINT fk_stock_record_changes_quant FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT fk_stock_record_changes_record FOREIGN KEY (record_id) REFERENCES stock_records(id)
);

CREATE INDEX idx_stock_record_changes_quant
    ON stock_record_changes (stock_quant_id);

CREATE INDEX idx_stock_record_changes_record
    ON stock_record_changes (record_id, id);

-- 跨表一致性在 transaction 結束時驗證，允許同一交易內依序寫入 operation、move 與批次。
CREATE FUNCTION assert_stock_operation(target_stock_operation_id uuid)
    RETURNS void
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
                -- 揀貨時缺、還在等補貨的數量沒有儲位。
                AND COALESCE(SUM(move_line.quantity), 0) + COALESCE((
                        SELECT SUM(shortage.quantity)
                          FROM stock_pick_shortages shortage
                         WHERE shortage.move_id = move.id
                           AND shortage.status = 'WAITING'), 0) <> move.demand_quantity)
    ) THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock move lines must exactly match the move lifecycle and demand quantity';
    END IF;
END $$;

CREATE FUNCTION enforce_stock_operation_group()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
DECLARE
    old_stock_operation_id UUID;
    new_stock_operation_id UUID;
BEGIN
    IF TG_TABLE_NAME = 'stock_operations' THEN
        IF TG_OP <> 'INSERT' THEN
            old_stock_operation_id := OLD.id;
        END IF;
        IF TG_OP <> 'DELETE' THEN
            new_stock_operation_id := NEW.id;
        END IF;
    ELSIF TG_TABLE_NAME = 'stock_moves' THEN
        IF TG_OP <> 'INSERT' THEN
            old_stock_operation_id := OLD.stock_operation_id;
        END IF;
        IF TG_OP <> 'DELETE' THEN
            new_stock_operation_id := NEW.stock_operation_id;
        END IF;
    ELSE
        IF TG_OP <> 'INSERT' THEN
            SELECT stock_operation_id
              INTO old_stock_operation_id
              FROM stock_moves
             WHERE id = OLD.move_id;
        END IF;
        IF TG_OP <> 'DELETE' THEN
            SELECT stock_operation_id
              INTO new_stock_operation_id
              FROM stock_moves
             WHERE id = NEW.move_id;
        END IF;
    END IF;

    IF old_stock_operation_id IS NOT NULL THEN
        PERFORM assert_stock_operation(old_stock_operation_id);
    END IF;
    IF new_stock_operation_id IS NOT NULL
       AND new_stock_operation_id IS DISTINCT FROM old_stock_operation_id THEN
        PERFORM assert_stock_operation(new_stock_operation_id);
    END IF;
    RETURN NULL;
END $$;

CREATE CONSTRAINT TRIGGER ck_stock_move_lines_operation_group
    AFTER INSERT OR DELETE OR UPDATE ON stock_move_lines
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_operation_group();

CREATE CONSTRAINT TRIGGER ck_stock_pick_shortages_operation_group
    AFTER INSERT OR DELETE OR UPDATE ON stock_pick_shortages
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_operation_group();

CREATE CONSTRAINT TRIGGER ck_stock_moves_operation_group
    AFTER INSERT OR DELETE OR UPDATE ON stock_moves
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_operation_group();

CREATE CONSTRAINT TRIGGER ck_stock_operations_move_group
    AFTER INSERT OR DELETE OR UPDATE ON stock_operations
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_operation_group();

CREATE FUNCTION assert_stock_quant_reservation(target_stock_quant_id uuid)
    RETURNS void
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

    SELECT derived_quantity + COALESCE(SUM(held_quantity - put_back_quantity - unreturned_quantity), 0)
      INTO derived_quantity
      FROM stock_putback_holds
     WHERE stock_quant_id = target_stock_quant_id;

    IF stored_quantity <> derived_quantity THEN
        RAISE EXCEPTION USING
            ERRCODE = 'check_violation',
            MESSAGE = 'stock quant reserved quantity must equal assigned move-line and putback-hold quantity';
    END IF;
END $$;

CREATE FUNCTION enforce_stock_quant_reservation()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
DECLARE
    quant_id UUID;
BEGIN
    IF TG_TABLE_NAME = 'stock_quants' THEN
        PERFORM assert_stock_quant_reservation(COALESCE(NEW.id, OLD.id));
    ELSIF TG_TABLE_NAME IN ('stock_move_lines', 'stock_putback_holds') THEN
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

CREATE CONSTRAINT TRIGGER ck_stock_putback_holds_reserved_quant
    AFTER INSERT OR DELETE OR UPDATE ON stock_putback_holds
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

-- 紀錄只能新增，做法見 V2 的 reject_record_change。
CREATE TRIGGER trg_stock_location_records_append_only
    BEFORE DELETE OR UPDATE ON stock_location_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_operation_record_lines_append_only
    BEFORE DELETE OR UPDATE ON stock_operation_record_lines
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_operation_records_append_only
    BEFORE DELETE OR UPDATE ON stock_operation_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_recount_reports_append_only
    BEFORE DELETE OR UPDATE ON stock_recount_reports
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_count_lines_append_only
    BEFORE DELETE OR UPDATE ON stock_count_lines
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_record_changes_append_only
    BEFORE DELETE OR UPDATE ON stock_record_changes
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_stock_records_append_only
    BEFORE DELETE OR UPDATE ON stock_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- 上架與庫存的效期必須符合商品的設定。鎖住商品，避免同時有人修改這個設定。
CREATE FUNCTION assert_expiry_date(target_owner_id uuid, target_sku_code character varying, target_expiry_date date)
    RETURNS void
    LANGUAGE plpgsql
AS $$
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

CREATE FUNCTION enforce_stock_quant_expiry_date()
    RETURNS trigger
    LANGUAGE plpgsql
AS $$
BEGIN
    PERFORM assert_expiry_date(NEW.owner_id, NEW.sku_code, NEW.expiry_date);
    RETURN NULL;
END $$;

-- 商品與效期在寫入後不會再變，因此只檢查新增。
CREATE TRIGGER ck_stock_quants_expiry_date
    AFTER INSERT ON stock_quants
    FOR EACH ROW EXECUTE FUNCTION enforce_stock_quant_expiry_date();

-- Ordering → Inventory 的唯讀來源 View；不保存第二份需求狀態。
CREATE VIEW stock_order_movement_sources AS
 SELECT o.id AS source_id,
    o.owner_id,
    o.facility_id,
    operation_type.id AS stock_operation_type_id,
    operation_type.default_from_location_id AS source_location_id,
    operation_type.default_to_location_id AS destination_location_id,
    o.dispatch_by AS required_by,
    o.release_priority,
    o.received_at AS enqueued_at,
    ol.id AS source_line_reference_id,
    ol.id::text AS source_line_id,
    ol.sku_code,
    ol.quantity,
    ol.min_remaining_days
   FROM orders o
     JOIN order_lines ol ON ol.order_id = o.id
     LEFT JOIN stock_operation_types operation_type ON operation_type.facility_id = o.facility_id AND operation_type.code::text = 'OUTBOUND'::text
  WHERE o.cancelled_at IS NULL;
