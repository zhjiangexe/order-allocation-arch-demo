-- 出貨單、波次、揀貨、包裝、班車、交運、倉庫的門口與出貨設定，以及出貨單、箱子與班車的操作紀錄。

-- 箱子的「同一個物流單號不能用在兩張出貨單」要用 EXCLUDE 限制條件才擋得住同時送出的兩筆，
-- 混用等於與不等於需要這個 PostgreSQL 內建的延伸模組。
CREATE EXTENSION IF NOT EXISTS btree_gist;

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
    -- 放行當下倉庫的集貨設定；之後修改設定不影響這張單。
    staging_required BOOLEAN,
    cancellation_state VARCHAR(32),
    cancellation_request_id UUID,
    version BIGINT DEFAULT 0 NOT NULL,
    cancellation_requested_at TIMESTAMPTZ,
    cancellation_reason VARCHAR(512),
    cancelled_at TIMESTAMPTZ,
    stock_operation_id UUID NOT NULL,
    -- 調到最前面的時間；沒有調過是空的。排隊時先看這一欄。
    expedited_at TIMESTAMPTZ,
    -- 貨主單號、怎麼送與收件資料；建立時從 shipment_order_sources 讀一次並記下，箱號標籤印的就是這一份。
    external_order_no VARCHAR(128) NOT NULL,
    delivery_method VARCHAR(32) NOT NULL,
    carrier_id UUID,
    ship_to_zone VARCHAR(32) NOT NULL,
    ship_to_address VARCHAR(512) NOT NULL,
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
        'CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKING', 'PACKED',
        'STAGED', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED')),
    CONSTRAINT ck_outbound_shipments_staging_required CHECK ((wave_id IS NULL) = (staging_required IS NULL)),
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
    -- 出貨時至少要剩幾天；建立時從 shipment_order_line_sources 讀一次並記下。沒有效期的商品是空的。
    min_remaining_days INTEGER,
    CONSTRAINT ck_outbound_shipment_lines_min_remaining_days CHECK (min_remaining_days BETWEEN 0 AND 3650),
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
    -- 缺貨停下來時，已揀的貨放在哪裡；沒有揀到貨或沒有停過是空的。
    holding_place VARCHAR(128),
    CONSTRAINT ck_outbound_picking_works_holding_place CHECK (holding_place IS NULL OR btrim(holding_place) <> ''),
    -- 停下來等貨的工作不在任何人手上。
    CONSTRAINT ck_outbound_picking_works_paused CHECK (status <> 'PAUSED' OR picker_id IS NULL),
    CONSTRAINT ck_outbound_picking_works_started CHECK (
        (status <> 'OPEN' OR started_at IS NULL)
        AND (status NOT IN ('IN_PROGRESS', 'PAUSED', 'COMPLETED') OR started_at IS NOT NULL)
        AND (picker_id IS NULL OR started_at IS NOT NULL)),
    CONSTRAINT ck_outbound_picking_works_status CHECK (
        status IN ('OPEN', 'IN_PROGRESS', 'PAUSED', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT outbound_picking_works_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_picking_works_shipment UNIQUE (shipment_id),
    CONSTRAINT fk_outbound_picking_works_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

-- 找出可以開始揀的工作，以及停下來等貨的工作。
CREATE INDEX idx_outbound_picking_works_open
    ON outbound_picking_works (id)
    WHERE status IN ('OPEN', 'PAUSED');

-- 一個人手上同時只有一張還沒揀完的工作。
CREATE UNIQUE INDEX ux_outbound_picking_works_picker ON outbound_picking_works (picker_id)
    WHERE picker_id IS NOT NULL AND status = 'IN_PROGRESS';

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
    -- 拿到的比要拿的少時才有：找不到或壞了，以及缺的數量怎麼辦。
    -- FINDING 正在找別格的貨、REASSIGNED 已改從別格拿（另有一筆新的任務）、WAITING_FOR_STOCK 別格也沒有，等補貨。
    shortage_reason VARCHAR(32),
    shortage_status VARCHAR(32),
    CONSTRAINT ck_outbound_pick_tasks_confirmation CHECK (
           (status IN ('PICKED', 'SHORT_PICKED') AND confirmed_at IS NOT NULL)
        OR (status IN ('PENDING', 'CANCELLED') AND confirmed_at IS NULL)),
    CONSTRAINT ck_outbound_pick_tasks_picked_by CHECK (
        status IN ('PICKED', 'SHORT_PICKED') OR (picked_by IS NULL AND unscannable_reason IS NULL)),
    CONSTRAINT ck_outbound_pick_tasks_quantities CHECK (
        requested_quantity > 0
        AND picked_quantity BETWEEN 0 AND requested_quantity),
    CONSTRAINT ck_outbound_pick_tasks_shortage CHECK (
        (status = 'SHORT_PICKED') = (shortage_reason IS NOT NULL)
        AND (status = 'SHORT_PICKED') = (shortage_status IS NOT NULL)
        AND (status <> 'SHORT_PICKED' OR picked_quantity < requested_quantity)),
    CONSTRAINT ck_outbound_pick_tasks_shortage_reason CHECK (shortage_reason IN ('NOT_FOUND', 'DAMAGED')),
    CONSTRAINT ck_outbound_pick_tasks_shortage_status CHECK (
        shortage_status IN ('FINDING', 'REASSIGNED', 'WAITING_FOR_STOCK')),
    CONSTRAINT ck_outbound_pick_tasks_status CHECK (status IN ('PENDING', 'PICKED', 'SHORT_PICKED', 'CANCELLED')),
    CONSTRAINT ck_outbound_pick_tasks_unscannable_reason CHECK (
        unscannable_reason IS NULL OR btrim(unscannable_reason) <> ''),
    CONSTRAINT outbound_pick_tasks_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_pick_tasks_work FOREIGN KEY (work_id) REFERENCES outbound_picking_works(id) ON DELETE CASCADE
);

-- 同一筆搬運可以有好幾筆任務去同一格：缺的數量改派時，可能剛好是這張單本來就要去的另一格。
CREATE INDEX idx_outbound_pick_tasks_work
    ON outbound_pick_tasks (work_id, id);

-- 包裝工作：一張出貨單一份，按「開始包裝」時建立，並記下要裝的內容（揀到的數量）。
CREATE TABLE outbound_packing_works (
    id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL,
    started_by UUID,
    completed_at TIMESTAMPTZ,
    completed_by UUID,
    version BIGINT DEFAULT 0 NOT NULL,
    CONSTRAINT ck_outbound_packing_works_completed CHECK (
           (status = 'COMPLETED' AND completed_at IS NOT NULL)
        OR (status = 'IN_PROGRESS' AND completed_at IS NULL AND completed_by IS NULL)
        OR (status = 'CANCELLED' AND (completed_at IS NOT NULL OR completed_by IS NULL))),
    CONSTRAINT ck_outbound_packing_works_status CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT outbound_packing_works_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_packing_works_shipment UNIQUE (shipment_id),
    CONSTRAINT fk_outbound_packing_works_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

-- 要裝的內容：每個商品揀到多少。完成包裝時，各箱加起來必須等於這裡的數量。
CREATE TABLE outbound_packing_lines (
    work_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT ck_outbound_packing_lines_quantity CHECK (quantity > 0),
    CONSTRAINT outbound_packing_lines_pkey PRIMARY KEY (work_id, sku_code),
    CONSTRAINT fk_outbound_packing_lines_work FOREIGN KEY (work_id) REFERENCES outbound_packing_works(id) ON DELETE CASCADE
);

-- 倉庫的門口：班車停靠、箱子上車前集中的地方。貼在門口的條碼就是 code。
-- 停用之後新的班車不能再使用。
CREATE TABLE outbound_dock_doors (
    id UUID NOT NULL,
    facility_id UUID NOT NULL,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    disabled BOOLEAN NOT NULL,
    CONSTRAINT outbound_dock_doors_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_dock_doors_facility_code UNIQUE (facility_id, code),
    CONSTRAINT fk_outbound_dock_doors_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

-- 班車：一輛車載走哪些出貨單、停哪個門口、預計幾點離開，以及最後交給誰。
-- OPEN 可以加單與上車；LOADING_CLOSED 停止加箱，等交接；HANDED_OVER 已交接；CANCELLED 沒有用到。
CREATE TABLE outbound_loads (
    id UUID NOT NULL,
    facility_id UUID NOT NULL,
    delivery_method VARCHAR(32) NOT NULL,
    -- 物流商的車才有；自己的車與貨主自取是空的。
    carrier_id UUID,
    dock_door_id UUID NOT NULL,
    planned_departure_at TIMESTAMPTZ NOT NULL,
    opened_at TIMESTAMPTZ NOT NULL,
    opened_by UUID,
    status VARCHAR(32) NOT NULL,
    loading_closed_at TIMESTAMPTZ,
    handed_over_at TIMESTAMPTZ,
    -- 簽收的司機或取貨人；自己的車與貨主自取一定要記。
    receiver_name VARCHAR(64),
    CONSTRAINT ck_outbound_loads_delivery_carrier CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL)),
    CONSTRAINT ck_outbound_loads_delivery_method CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP')),
    CONSTRAINT ck_outbound_loads_status CHECK (status IN ('OPEN', 'LOADING_CLOSED', 'HANDED_OVER', 'CANCELLED')),
    CONSTRAINT ck_outbound_loads_timestamps CHECK (
           (status = 'OPEN' AND loading_closed_at IS NULL AND handed_over_at IS NULL)
        OR (status = 'LOADING_CLOSED' AND loading_closed_at IS NOT NULL AND handed_over_at IS NULL)
        OR (status = 'HANDED_OVER' AND loading_closed_at IS NOT NULL AND handed_over_at IS NOT NULL)
        OR (status = 'CANCELLED' AND handed_over_at IS NULL)),
    CONSTRAINT ck_outbound_loads_receiver CHECK (
        CASE WHEN status = 'HANDED_OVER'
             THEN delivery_method = 'CARRIER' OR COALESCE(btrim(receiver_name), '') <> ''
             ELSE receiver_name IS NULL END),
    CONSTRAINT outbound_loads_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_loads_facility FOREIGN KEY (facility_id) REFERENCES facilities(id),
    CONSTRAINT fk_outbound_loads_carrier FOREIGN KEY (carrier_id) REFERENCES carriers(id),
    CONSTRAINT fk_outbound_loads_dock_door FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)
);

-- 還沒結束的班車，依預計離開時間列出。
CREATE INDEX idx_outbound_loads_facility
    ON outbound_loads (facility_id, planned_departure_at, id)
    WHERE status IN ('OPEN', 'LOADING_CLOSED');

-- 箱號由這個序號產生，整個系統不重複。
CREATE SEQUENCE outbound_carton_no_seq;

-- 箱子：裝了什麼、物流單號、重量。移除與取消只改狀態，資料留著。
CREATE TABLE outbound_cartons (
    id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    carton_no VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    -- 出貨單的物流商；自己的車與貨主自取是空的，也就沒有物流單號。
    carrier_id UUID,
    tracking_no VARCHAR(64),
    weight_grams INTEGER,
    -- 箱子在哪個門口，集貨掃描時記下；還沒集貨是空的。上車後保留，搬下車就是回到這個門口。
    dock_door_id UUID,
    -- 箱子在哪班車上；還沒上車是空的。
    load_id UUID,
    -- 同一次「建箱」送出的箱子共用一個編號；重送時不會再建一次。
    pack_request_id UUID NOT NULL,
    packed_at TIMESTAMPTZ NOT NULL,
    packed_by UUID,
    version BIGINT DEFAULT 0 NOT NULL,
    CONSTRAINT ck_outbound_cartons_carton_no CHECK (btrim(carton_no) <> ''),
    CONSTRAINT ck_outbound_cartons_status CHECK (status IN ('PACKED', 'REMOVED', 'CANCELLED')),
    CONSTRAINT ck_outbound_cartons_tracking_no CHECK (
        tracking_no IS NULL OR (carrier_id IS NOT NULL AND btrim(tracking_no) <> '')),
    CONSTRAINT ck_outbound_cartons_weight CHECK (weight_grams IS NULL OR weight_grams > 0),
    CONSTRAINT outbound_cartons_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_cartons_carton_no UNIQUE (carton_no),
    CONSTRAINT fk_outbound_cartons_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id),
    CONSTRAINT fk_outbound_cartons_dock_door FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id),
    CONSTRAINT fk_outbound_cartons_load FOREIGN KEY (load_id) REFERENCES outbound_loads(id),
    -- 同一家物流商的同一個物流單號只能出現在一張出貨單；同一張單的箱子能不能共用由物流商決定，完成包裝時檢查。
    -- 已移除與已取消的箱子不算。
    CONSTRAINT ex_outbound_cartons_tracking_no_one_shipment EXCLUDE USING gist (
        carrier_id WITH =, tracking_no WITH =, shipment_id WITH <>)
        WHERE (tracking_no IS NOT NULL AND status = 'PACKED')
);

CREATE INDEX idx_outbound_cartons_shipment
    ON outbound_cartons (shipment_id, carton_no);

CREATE TABLE outbound_carton_lines (
    carton_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    quantity INTEGER NOT NULL,
    CONSTRAINT ck_outbound_carton_lines_quantity CHECK (quantity > 0),
    CONSTRAINT outbound_carton_lines_pkey PRIMARY KEY (carton_id, sku_code),
    CONSTRAINT fk_outbound_carton_lines_carton FOREIGN KEY (carton_id) REFERENCES outbound_cartons(id) ON DELETE CASCADE
);

-- 箱子的異動紀錄：建箱、改物流單號或重量、放到門口（都記下改前與改後）、
-- 上車、搬下車與移除（後兩種一定要有原因）、訂單取消。系統做的不填人。
CREATE TABLE outbound_carton_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    carton_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    tracking_no_before VARCHAR(64),
    weight_grams_before INTEGER,
    tracking_no VARCHAR(64),
    weight_grams INTEGER,
    dock_door_id_before UUID,
    dock_door_id UUID,
    -- 上了或搬下哪班車；其他動作是空的。
    load_id UUID,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_outbound_carton_records_reason CHECK (
        type NOT IN ('REMOVED', 'UNLOADED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT ck_outbound_carton_records_load CHECK ((type IN ('LOADED', 'UNLOADED')) = (load_id IS NOT NULL)),
    CONSTRAINT ck_outbound_carton_records_type CHECK (
        type IN ('PACKED', 'SHIPPING_DETAILS_CHANGED', 'STAGED', 'LOADED', 'UNLOADED', 'REMOVED', 'CANCELLED')),
    CONSTRAINT ck_outbound_carton_records_staged_door CHECK (type <> 'STAGED' OR dock_door_id IS NOT NULL),
    CONSTRAINT outbound_carton_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_carton_records_carton FOREIGN KEY (carton_id) REFERENCES outbound_cartons(id),
    CONSTRAINT fk_outbound_carton_records_dock_door FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id),
    CONSTRAINT fk_outbound_carton_records_dock_door_before FOREIGN KEY (dock_door_id_before) REFERENCES outbound_dock_doors(id),
    CONSTRAINT fk_outbound_carton_records_load FOREIGN KEY (load_id) REFERENCES outbound_loads(id)
);

CREATE INDEX idx_outbound_carton_records_carton
    ON outbound_carton_records (carton_id, id);

-- 倉庫的出貨設定；沒有資料列的倉庫使用預設值。
-- staging_required：包裝完成後要不要先把箱子集中到門口，預設要。
CREATE TABLE outbound_facility_settings (
    facility_id UUID NOT NULL,
    staging_required BOOLEAN NOT NULL,
    CONSTRAINT outbound_facility_settings_pkey PRIMARY KEY (facility_id),
    CONSTRAINT fk_outbound_facility_settings_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

CREATE TABLE outbound_facility_settings_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    facility_id UUID NOT NULL,
    staging_required_before BOOLEAN NOT NULL,
    staging_required BOOLEAN NOT NULL,
    reason VARCHAR(512) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_outbound_facility_settings_records_reason CHECK (btrim(reason) <> ''),
    CONSTRAINT outbound_facility_settings_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_facility_settings_records_facility FOREIGN KEY (facility_id) REFERENCES facilities(id)
);

CREATE INDEX idx_outbound_facility_settings_records_facility
    ON outbound_facility_settings_records (facility_id, id);

-- 門口的操作紀錄，做法與倉庫、儲位的相同。
CREATE TABLE outbound_dock_door_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    dock_door_id UUID NOT NULL,
    code_before VARCHAR(64),
    name_before VARCHAR(255),
    disabled_before BOOLEAN,
    code VARCHAR(64) NOT NULL,
    name VARCHAR(255) NOT NULL,
    disabled BOOLEAN NOT NULL,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_outbound_dock_door_records_before CHECK (
        (code_before IS NULL) = (name_before IS NULL)
        AND (code_before IS NULL) = (disabled_before IS NULL)),
    CONSTRAINT ck_outbound_dock_door_records_update_reason CHECK (
        code_before IS NULL OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT outbound_dock_door_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_dock_door_records_dock_door FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)
);

CREATE INDEX idx_outbound_dock_door_records_dock_door
    ON outbound_dock_door_records (dock_door_id, id);

-- 班車上的出貨單。一張出貨單同一時間只在一班車上，所以它的箱子不會分到兩班車。
CREATE TABLE outbound_load_shipments (
    shipment_id UUID NOT NULL,
    load_id UUID NOT NULL,
    CONSTRAINT outbound_load_shipments_pkey PRIMARY KEY (shipment_id),
    CONSTRAINT fk_outbound_load_shipments_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id),
    CONSTRAINT fk_outbound_load_shipments_load FOREIGN KEY (load_id) REFERENCES outbound_loads(id)
);

CREATE INDEX idx_outbound_load_shipments_load
    ON outbound_load_shipments (load_id, shipment_id);

-- 班車的操作紀錄：開班車、改門口或時間（記下改前與改後）、加入與移出出貨單、
-- 停止加箱、交接、取消。改班車、移出與取消一定要有原因。
CREATE TABLE outbound_load_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    load_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    dock_door_id_before UUID,
    planned_departure_at_before TIMESTAMPTZ,
    dock_door_id UUID NOT NULL,
    planned_departure_at TIMESTAMPTZ NOT NULL,
    shipment_id UUID,
    reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_outbound_load_records_before CHECK (
        (type = 'CHANGED') = (dock_door_id_before IS NOT NULL)
        AND (type = 'CHANGED') = (planned_departure_at_before IS NOT NULL)),
    CONSTRAINT ck_outbound_load_records_reason CHECK (
        type NOT IN ('CHANGED', 'SHIPMENT_REMOVED', 'CANCELLED') OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT ck_outbound_load_records_shipment CHECK (
        (type IN ('SHIPMENT_ADDED', 'SHIPMENT_REMOVED')) = (shipment_id IS NOT NULL)),
    CONSTRAINT ck_outbound_load_records_type CHECK (
        type IN ('OPENED', 'CHANGED', 'SHIPMENT_ADDED', 'SHIPMENT_REMOVED', 'LOADING_CLOSED', 'HANDED_OVER',
                 'CANCELLED')),
    CONSTRAINT outbound_load_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_load_records_load FOREIGN KEY (load_id) REFERENCES outbound_loads(id),
    CONSTRAINT fk_outbound_load_records_dock_door FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id),
    CONSTRAINT fk_outbound_load_records_dock_door_before FOREIGN KEY (dock_door_id_before) REFERENCES outbound_dock_doors(id),
    CONSTRAINT fk_outbound_load_records_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

CREATE INDEX idx_outbound_load_records_load
    ON outbound_load_records (load_id, id);

-- 出貨單的操作紀錄；系統做的不填人。收回、調到最前面與換人接手一定要有原因。
-- 訂單取消時已經拿了貨的出貨單：先找到貨，再放回儲位。
CREATE TABLE outbound_putback_works (
    id UUID NOT NULL,
    shipment_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT ck_outbound_putback_works_status CHECK (status IN ('FINDING', 'PUTTING_BACK', 'COMPLETED')),
    CONSTRAINT outbound_putback_works_pkey PRIMARY KEY (id),
    CONSTRAINT uq_outbound_putback_works_shipment UNIQUE (shipment_id),
    CONSTRAINT fk_outbound_putback_works_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

CREATE INDEX idx_outbound_putback_works_unfinished
    ON outbound_putback_works (created_at, id)
    WHERE status <> 'COMPLETED';

-- 一筆揀貨任務一行。找到的比揀走的少、或有貨放不回去時，差額交給庫存複查。
CREATE TABLE outbound_putback_lines (
    pick_task_id UUID NOT NULL,
    work_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    source_location_id UUID NOT NULL,
    expiry_date DATE,
    picked_quantity INTEGER NOT NULL,
    -- 還沒回報「找到貨」之前是空的。
    found_quantity INTEGER,
    put_back_quantity INTEGER DEFAULT 0 NOT NULL,
    unreturned_quantity INTEGER DEFAULT 0 NOT NULL,
    CONSTRAINT ck_outbound_putback_lines_quantities CHECK (
        picked_quantity > 0
        AND (found_quantity IS NULL OR found_quantity BETWEEN 0 AND picked_quantity)
        AND put_back_quantity >= 0
        AND unreturned_quantity >= 0
        AND put_back_quantity + unreturned_quantity <= COALESCE(found_quantity, 0)),
    CONSTRAINT outbound_putback_lines_pkey PRIMARY KEY (pick_task_id),
    CONSTRAINT fk_outbound_putback_lines_work FOREIGN KEY (work_id) REFERENCES outbound_putback_works(id)
);

CREATE INDEX idx_outbound_putback_lines_work
    ON outbound_putback_lines (work_id);

-- 找到幾件、放回哪裡幾件、幾件放不回去，各記一筆；編號由畫面產生，重送時認得出是同一筆。
CREATE TABLE outbound_putback_records (
    id UUID NOT NULL,
    pick_task_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    quantity INTEGER NOT NULL,
    location_id UUID,
    reason VARCHAR(512),
    unscannable_reason VARCHAR(512),
    recorded_at TIMESTAMPTZ NOT NULL,
    recorded_by UUID,
    CONSTRAINT ck_outbound_putback_records_location CHECK ((type = 'PUT_BACK') = (location_id IS NOT NULL)),
    CONSTRAINT ck_outbound_putback_records_quantity CHECK (quantity > 0 OR (type = 'FOUND' AND quantity = 0)),
    CONSTRAINT ck_outbound_putback_records_reason CHECK (
        type <> 'UNRETURNED' OR COALESCE(btrim(reason), '') <> ''),
    CONSTRAINT ck_outbound_putback_records_type CHECK (type IN ('FOUND', 'PUT_BACK', 'UNRETURNED')),
    CONSTRAINT outbound_putback_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_putback_records_line FOREIGN KEY (pick_task_id) REFERENCES outbound_putback_lines(pick_task_id)
);

CREATE INDEX idx_outbound_putback_records_line
    ON outbound_putback_records (pick_task_id, recorded_at);

CREATE TABLE outbound_shipment_records (
    id BIGINT GENERATED ALWAYS AS IDENTITY,
    shipment_id UUID NOT NULL,
    type VARCHAR(32) NOT NULL,
    cancellation_request_id UUID,
    recorded_at TIMESTAMPTZ DEFAULT clock_timestamp() NOT NULL,
    recorded_by UUID,
    -- 缺貨停下來（PICKING_PAUSED）時，這裡記的是已揀的貨放在哪裡。
    reason VARCHAR(512),
    CONSTRAINT ck_outbound_shipment_records_cancellation_request CHECK (
        (type IN ('CANCELLATION_STARTED', 'CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL)),
    CONSTRAINT ck_outbound_shipment_records_reason CHECK (
        type NOT IN ('UNRELEASED', 'EXPEDITED', 'PICKING_TAKEN_OVER', 'SHORT_DATED_ACCEPTED')
        OR (reason IS NOT NULL AND btrim(reason) <> '')),
    CONSTRAINT ck_outbound_shipment_records_type CHECK (
        type IN ('CREATED', 'RELEASED', 'UNRELEASED', 'EXPEDITED', 'PICKING_STARTED', 'PICKING_TAKEN_OVER', 'PICK_NOT_FOUND',
                 'PICK_DAMAGED', 'PICKING_PAUSED', 'PICKING_RESUMED', 'PICKED',
                 'PACKING_STARTED', 'PACKED', 'STAGED', 'HANDED_OVER', 'CANCELLATION_STARTED', 'GOODS_FOUND', 'CANCELLED',
                 'CANCELLATION_REJECTED', 'GOODS_PUT_BACK', 'SHORT_DATED_ACCEPTED')),
    CONSTRAINT outbound_shipment_records_pkey PRIMARY KEY (id),
    CONSTRAINT fk_outbound_shipment_records_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX idx_outbound_shipment_records_shipment
    ON outbound_shipment_records (shipment_id, id);

-- 收回後可以再放行、再收回，換人接手、缺貨停下與接著揀、貨主同意照出也可以不只一次；其他動作每張出貨單只有一筆。
CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type)
    WHERE type NOT IN ('RELEASED', 'UNRELEASED', 'PICKING_TAKEN_OVER', 'PICK_NOT_FOUND', 'PICK_DAMAGED',
                       'PICKING_PAUSED', 'PICKING_RESUMED', 'SHORT_DATED_ACCEPTED');

-- 貨主同意照出的不夠新鮮的貨：哪一種商品、哪一個效期、當時要求到哪一天。同意以後，這張單的這一批到過期以前都可以出。
CREATE TABLE outbound_short_dated_acceptances (
    shipment_id UUID NOT NULL,
    sku_code VARCHAR(64) NOT NULL,
    expiry_date DATE NOT NULL,
    quantity INTEGER NOT NULL,
    required_expiry_date DATE NOT NULL,
    accepted_at TIMESTAMPTZ NOT NULL,
    -- 沒有登入功能的部署是空的。
    accepted_by UUID,
    CONSTRAINT ck_outbound_short_dated_acceptances_expiry CHECK (expiry_date < required_expiry_date),
    CONSTRAINT ck_outbound_short_dated_acceptances_quantity CHECK (quantity > 0),
    CONSTRAINT outbound_short_dated_acceptances_pkey PRIMARY KEY (shipment_id, sku_code, expiry_date),
    CONSTRAINT fk_outbound_short_dated_acceptances_shipment FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)
);

-- 紀錄只能新增，做法見 V2 的 reject_record_change。
CREATE TRIGGER trg_outbound_shipment_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_shipment_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_short_dated_acceptances_append_only
    BEFORE DELETE OR UPDATE ON outbound_short_dated_acceptances
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_carton_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_carton_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_facility_settings_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_facility_settings_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_dock_door_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_dock_door_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_load_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_load_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_putback_records_append_only
    BEFORE DELETE OR UPDATE ON outbound_putback_records
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_waves_append_only
    BEFORE DELETE OR UPDATE ON outbound_waves
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

CREATE TRIGGER trg_outbound_wave_shipments_append_only
    BEFORE DELETE OR UPDATE ON outbound_wave_shipments
    FOR EACH ROW EXECUTE FUNCTION reject_record_change();

-- Ordering → Outbound 的唯讀來源 View；出貨單建立時讀一次並記下，之後不再回頭查訂單。
CREATE VIEW shipment_order_sources AS
SELECT o.id AS order_id, o.external_order_no, o.delivery_method, o.carrier_id, o.ship_to_zone, o.ship_to_address
  FROM orders o;

-- 每一行要求出貨時至少剩幾天；沒有效期的商品是空的。和上面一樣只在建立時讀一次。
CREATE VIEW shipment_order_line_sources AS
SELECT line.id AS order_line_id, line.order_id, line.min_remaining_days
  FROM order_lines line;

-- Logistics Data → Outbound 的唯讀來源 View：包裝時查物流商對重量與物流單號的要求。
-- 停用的物流商也在裡面，因為停用前收下的訂單還是要出貨。
CREATE VIEW packing_carrier_sources AS
SELECT c.id AS carrier_id, c.weight_required, c.shared_tracking_no_allowed
  FROM carriers c;

-- Inventory → Outbound 的唯讀來源 View：放回時確認掃到的儲位屬於這座倉庫。
CREATE VIEW putback_location_sources AS
SELECT location.id AS location_id, location.facility_id
  FROM stock_locations location
 WHERE location.usage = 'INTERNAL';

-- Outbound → Inventory 的唯讀來源 View：已經從儲位拿走的貨。還沒出貨前帳上仍算在原本那一格，複查時要先扣掉。
CREATE VIEW picked_stock_sources AS
SELECT task.move_id, task.source_location_id AS location_id, task.expiry_date, task.picked_quantity
  FROM outbound_pick_tasks task
 WHERE task.picked_quantity > 0;
