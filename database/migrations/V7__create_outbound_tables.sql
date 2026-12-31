-- 出貨單、波次、揀貨、交運，以及出貨單的操作紀錄。

-- 出貨單只記要出什麼、多少；從哪個儲位拿由揀貨任務記錄。
CREATE TABLE outbound_shipments (
    id UUID NOT NULL,
    order_id UUID NOT NULL,
    owner_id UUID NOT NULL,
    facility_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    dispatch_by TIMESTAMPTZ NOT NULL,
    release_priority INTEGER NOT NULL,
    status VARCHAR(32) NOT NULL,
    wave_id UUID,
    cancellation_state VARCHAR(32),
    cancellation_request_id UUID,
    version BIGINT DEFAULT 0 NOT NULL,
    cancellation_requested_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(512),
    cancelled_at TIMESTAMPTZ,
    stock_operation_id UUID NOT NULL,
    -- 調到最前面的時間；沒有調過是空的。排隊時先看這一欄。
    expedited_at TIMESTAMPTZ,
    -- 貨主單號與怎麼送；建立時從 shipment_order_sources 讀一次並記下。
    external_order_no VARCHAR(128) NOT NULL,
    delivery_method VARCHAR(32) NOT NULL,
    carrier_id UUID,
    CONSTRAINT ck_outbound_shipments_cancellation_matches_status CHECK (
        cancellation_state IS NULL
        OR (cancellation_state = 'REQUESTED' AND status = 'CANCELLING')
        OR (cancellation_state = 'COMPLETED' AND status = 'CANCELLED')
        OR (cancellation_state = 'REJECTED' AND status = 'HANDED_OVER_TO_CARRIER')),
    CONSTRAINT ck_outbound_shipments_cancellation_metadata CHECK (
        (cancellation_state IS NULL
            AND cancellation_request_id IS NULL
            AND cancellation_requested_at IS NULL
            AND cancellation_reason IS NULL
            AND cancelled_at IS NULL)
        OR
        (cancellation_state IN ('REQUESTED', 'REJECTED')
            AND cancellation_request_id IS NOT NULL
            AND cancellation_requested_at IS NOT NULL
            AND cancellation_reason IS NOT NULL
            AND cancelled_at IS NULL)
        OR
        (cancellation_state = 'COMPLETED'
            AND cancellation_request_id IS NOT NULL
            AND cancellation_requested_at IS NOT NULL
            AND cancellation_reason IS NOT NULL
            AND cancelled_at IS NOT NULL)),
    CONSTRAINT ck_outbound_shipments_cancellation_state CHECK (
        cancellation_state IS NULL OR cancellation_state IN ('REQUESTED', 'COMPLETED', 'REJECTED')),
    CONSTRAINT ck_outbound_shipments_delivery_carrier CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL)),
    CONSTRAINT ck_outbound_shipments_delivery_method CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP')),
    CONSTRAINT ck_outbound_shipments_external_order_no CHECK (btrim(external_order_no) <> ''),
    CONSTRAINT ck_outbound_shipments_release_priority CHECK (release_priority BETWEEN 0 AND 100),
    -- 放行後才發現貨不夠時，出貨單退回 WAITING_FOR_STOCK，重新保留後可以再放行。
    CONSTRAINT ck_outbound_shipments_status CHECK (status IN (
        'CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKED',
        'READY_FOR_DISPATCH', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED')),
    CONSTRAINT outbound_shipments_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_shipments_stock_operation UNIQUE (stock_operation_id)
);

CREATE INDEX idx_outbound_shipments_due_simulation
    ON outbound_shipments (created_at, id)
    WHERE status = 'CREATED';

CREATE INDEX idx_outbound_shipments_order
    ON outbound_shipments (order_id, created_at, id);

-- 待放行與已放行、還沒開始揀的出貨單，依排隊順序列出。
CREATE INDEX idx_outbound_shipments_release_queue
    ON outbound_shipments (facility_id, status, expedited_at, release_priority DESC, dispatch_by, created_at, id)
    WHERE status IN ('CREATED', 'WAITING_FOR_STOCK', 'RELEASED');

CREATE TABLE outbound_shipment_lines (
    move_id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    order_line_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT ck_outbound_shipment_lines_quantity CHECK (quantity > 0),
    CONSTRAINT outbound_shipment_lines_pkey PRIMARY KEY (move_id),
    CONSTRAINT fk_outbound_shipment_lines_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id) ON DELETE CASCADE
);

CREATE INDEX idx_outbound_shipment_lines_shipment
    ON outbound_shipment_lines (shipment_id, order_line_id);

-- 波次只記錄「一次放行」：誰、何時、選了什麼條件、放行哪些出貨單。寫入後不能修改或刪除，做法與操作紀錄相同。
CREATE TABLE outbound_waves (
    id UUID NOT NULL,
    facility_id UUID NOT NULL,
    -- 放行時選的條件（出貨期限、貨主）；沒有選就是空的。
    dispatch_by_cutoff TIMESTAMPTZ,
    released_at TIMESTAMPTZ NOT NULL,
    owner_id UUID,
    -- 放行的人；系統放行（模擬程式、之後的定時派工）是空的。
    released_by UUID,
    CONSTRAINT outbound_waves_pkey PRIMARY KEY (id)
);

-- 波次放行了哪些出貨單。出貨單收回後不再指向波次，曾經屬於哪一波留在這裡。
CREATE TABLE outbound_wave_shipments (
    shipment_id UUID NOT NULL,
    wave_id UUID NOT NULL,
    CONSTRAINT outbound_wave_shipments_pkey PRIMARY KEY (wave_id, shipment_id),
    CONSTRAINT fk_outbound_wave_shipments_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id),
    CONSTRAINT fk_outbound_wave_shipments_wave FOREIGN KEY (wave_id) REFERENCES outbound_waves(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_outbound_wave_shipments_shipment
    ON outbound_wave_shipments (shipment_id);

-- 一張出貨單一個揀貨工作，不記波次：揀貨怎麼分組與波次無關。
CREATE TABLE outbound_picking_works (
    id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    version BIGINT DEFAULT 0 NOT NULL,
    -- 由誰揀、何時開始。
    picker_id UUID,
    started_at TIMESTAMPTZ,
    CONSTRAINT ck_outbound_picking_works_started CHECK (
        (status <> 'OPEN' OR started_at IS NULL)
        AND (status NOT IN ('IN_PROGRESS', 'EXCEPTION', 'COMPLETED') OR started_at IS NOT NULL)
        AND (picker_id IS NULL OR started_at IS NOT NULL)),
    CONSTRAINT ck_outbound_picking_works_status CHECK (
        status IN ('OPEN', 'IN_PROGRESS', 'EXCEPTION', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT outbound_picking_works_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_picking_works_shipment UNIQUE (shipment_id),
    CONSTRAINT fk_outbound_picking_works_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

-- 找出可以開始揀的工作。
CREATE INDEX idx_outbound_picking_works_open
    ON outbound_picking_works (id)
    WHERE status = 'OPEN';

-- 一個人手上同時只有一張還沒揀完的工作。
CREATE UNIQUE INDEX ux_outbound_picking_works_picker ON outbound_picking_works (picker_id)
    WHERE picker_id IS NOT NULL AND status IN ('IN_PROGRESS', 'EXCEPTION');

-- 揀貨任務記下要拿的效期，以及那個儲位同一個商品是不是還有別的效期（有的話拿的時候要確認）。
CREATE TABLE outbound_pick_tasks (
    id UUID NOT NULL,
    order_line_id UUID NOT NULL,
    move_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    source_location_id UUID NOT NULL,
    requested_quantity INTEGER NOT NULL,
    picked_quantity INTEGER DEFAULT 0 NOT NULL,
    status VARCHAR(32) NOT NULL,
    confirmed_at TIMESTAMPTZ,
    work_id UUID NOT NULL,
    expiry_date DATE,
    mixed_expiry BOOLEAN DEFAULT false NOT NULL,
    -- 每一筆揀貨記下是誰確認的；掃不過改用手動確認時要寫原因。
    picked_by UUID,
    unscannable_reason VARCHAR(512),
    CONSTRAINT ck_outbound_pick_tasks_confirmation CHECK (
           (status IN ('PICKED', 'SHORT_PICKED') AND confirmed_at IS NOT NULL)
        OR (status IN ('PENDING', 'CANCELLED') AND confirmed_at IS NULL)),
    CONSTRAINT ck_outbound_pick_tasks_picked_by CHECK (
        status IN ('PICKED', 'SHORT_PICKED') OR (picked_by IS NULL AND unscannable_reason IS NULL)),
    CONSTRAINT ck_outbound_pick_tasks_quantities CHECK (
        requested_quantity > 0
        AND picked_quantity BETWEEN 0 AND requested_quantity),
    CONSTRAINT ck_outbound_pick_tasks_status CHECK (status IN ('PENDING', 'PICKED', 'SHORT_PICKED', 'CANCELLED')),
    CONSTRAINT ck_outbound_pick_tasks_unscannable_reason CHECK (
        unscannable_reason IS NULL OR btrim(unscannable_reason) <> ''),
    CONSTRAINT outbound_pick_tasks_pkey PRIMARY KEY (id),
    -- 同一筆搬運在同一個儲位拿兩種效期時各一筆任務。
    CONSTRAINT uq_outbound_pick_tasks_move_location_expiry UNIQUE NULLS NOT DISTINCT (move_id, source_location_id, expiry_date),
    CONSTRAINT fk_outbound_pick_tasks_work FOREIGN KEY (work_id) REFERENCES outbound_picking_works(id) ON DELETE CASCADE
);

CREATE INDEX idx_outbound_pick_tasks_work
    ON outbound_pick_tasks (work_id, id);

CREATE TABLE outbound_dispatches (
    id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    packed_at TIMESTAMPTZ NOT NULL,
    staged_at TIMESTAMPTZ,
    handed_over_at TIMESTAMPTZ,
    version BIGINT DEFAULT 0 NOT NULL,
    CONSTRAINT ck_outbound_dispatches_status CHECK (status IN ('PACKED', 'STAGED', 'HANDED_OVER', 'CANCELLED')),
    CONSTRAINT ck_outbound_dispatches_timestamps CHECK (
           (status = 'PACKED' AND staged_at IS NULL AND handed_over_at IS NULL)
        OR (status = 'STAGED' AND staged_at IS NOT NULL AND handed_over_at IS NULL)
        OR (status = 'HANDED_OVER' AND staged_at IS NOT NULL AND handed_over_at IS NOT NULL)
        OR (status = 'CANCELLED' AND handed_over_at IS NULL)),
    CONSTRAINT outbound_dispatches_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_dispatches_shipment UNIQUE (shipment_id),
    CONSTRAINT fk_outbound_dispatches_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

-- 出貨單的操作紀錄；系統做的不填人。收回、調到最前面與換人接手一定要有原因。
CREATE TABLE outbound_shipment_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    shipment_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    cancellation_request_id UUID,
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    recorded_by UUID,
    reason VARCHAR(512),
    CONSTRAINT ck_outbound_shipment_records_cancellation_request CHECK (
        (type IN ('CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL)),
    CONSTRAINT ck_outbound_shipment_records_reason CHECK (
        type NOT IN ('UNRELEASED', 'EXPEDITED', 'PICKING_TAKEN_OVER') OR (reason IS NOT NULL AND btrim(reason) <> '')),
    CONSTRAINT ck_outbound_shipment_records_type CHECK (
        type IN ('CREATED', 'RELEASED', 'UNRELEASED', 'EXPEDITED', 'PICKING_STARTED', 'PICKING_TAKEN_OVER', 'PICKED',
                 'PACKED', 'STAGED', 'HANDED_OVER', 'CANCELLED', 'CANCELLATION_REJECTED')),
    CONSTRAINT outbound_shipment_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_shipment_records_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_outbound_shipment_records_shipment
    ON outbound_shipment_records (shipment_id, id);

-- 收回後可以再放行、再收回，換人接手也可以不只一次；其他動作每張出貨單只有一筆。
CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type)
    WHERE type NOT IN ('RELEASED', 'UNRELEASED', 'PICKING_TAKEN_OVER');

-- 紀錄只能新增，做法見 V2 的 reject_record_change。
CREATE TRIGGER trg_outbound_shipment_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_shipment_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_waves_append_only
    BEFORE DELETE OR UPDATE ON outbound_waves
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_wave_shipments_append_only
    BEFORE DELETE OR UPDATE ON outbound_wave_shipments
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- Ordering → Outbound 的唯讀來源 View；出貨單建立時讀一次並記下，之後不再回頭查訂單。
CREATE VIEW shipment_order_sources AS
SELECT o.id AS order_id, o.external_order_no, o.delivery_method, o.carrier_id
  FROM orders o;
