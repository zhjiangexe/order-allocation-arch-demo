# 03｜資料模型、儲存與並行控制

## 1 實體關係

### 1-1 訂單與庫存

```mermaid
erDiagram
    owners ||--o{ owner_facilities : authorizes
    facilities ||--o{ owner_facilities : belongs_to
    owners ||--o{ products : owns
    products ||--o{ skus : composite_owner_product
    owner_facilities ||--o{ orders : composite_owner_facility
    orders ||--o{ order_lines : contains
    skus ||--o{ order_lines : composite_owner_sku
    facilities |o--o{ stock_locations : internal_location
    stock_locations ||--o{ stock_quants : internal_usage
    skus ||--o{ stock_quants : composite_owner_sku
    stock_operation_types ||--o{ stock_operations : classifies
    stock_operations |o--o{ stock_moves : groups
    stock_moves ||--o{ stock_move_lines : assigned_batches
    stock_quants ||--o{ stock_move_lines : references
    stock_operations ||--o{ stock_putback_holds : waiting_putback
    stock_quants ||--o{ stock_putback_holds : held_from
    stock_operations ||--o{ stock_pick_shortages : short_when_picked
    stock_recounts ||--o{ stock_pick_shortages : opened_by
    stock_recounts ||--|{ stock_recount_reports : reported
    stock_recounts ||--o{ stock_counts : counted
    stock_counts ||--o{ stock_count_lines : per_expiry
    stock_records ||--|{ stock_record_changes : changed
    orders ||--o{ order_records : recorded
    stock_operations ||--o{ stock_operation_records : recorded
    stock_operation_records ||--o{ stock_operation_record_lines : assigned_from
    stock_quants ||--o{ stock_record_changes : on_hand_history
    orders {
        uuid id PK
        uuid owner_id FK
        uuid facility_id FK
        varchar external_order_no
        varchar status
        bigint version
    }
    order_lines {
        uuid id PK
        uuid order_id FK
        uuid owner_id FK
        varchar sku_code FK
        integer quantity
    }
    stock_operations {
        uuid id PK
        uuid stock_operation_type_id FK
        varchar source_type
        varchar source_id
        varchar allocation_unit_key
        varchar state
        bigint version
    }
    stock_moves {
        uuid id PK
        uuid stock_operation_id FK
        varchar source_line_id
        integer demand_quantity
        varchar state
        bigint version
    }
    stock_move_lines {
        uuid id PK
        uuid move_id FK
        uuid stock_quant_id FK
        integer quantity
    }
    stock_quants {
        uuid id PK
        uuid owner_id FK
        uuid location_id FK
        varchar sku_code FK
        integer on_hand_quantity
        integer reserved_quantity
        bigint version
    }
```

| 關聯讀法 | 意義 |
| --- | --- |
| 圖中實線 | 已存在 DB FK；此圖選取核心關聯，完整 FK 見 [資料字典](04_DATA_DICTIONARY.md) 各表約束 |
| `stock_moves.stock_operation_id` | 更正，或放回到別的儲位的移動沒有作業，改記 `reference_id`；兩者恰好有一個 |
| 跨 context correlation | `stock_operations.source_id`、`outbound_shipments.order_id`、`outbound_shipments.stock_operation_id`、`orders.fulfilled_by_shipment_id`、`cancellation_processes.order_id` 沒有相應跨 context DB FK；不能在 ERD 冒稱有實體 FK |
| 批次唯一身分 | owner + location + SKU + in_date + expiry_date；相同 SKU 在不同貨主或庫位完全分開；沒有效期的商品 expiry_date 為 NULL，同一天入庫視為同一批（`NULLS NOT DISTINCT`） |
| 可承諾量 | Domain／API 的 `availableToPromise` 為 `on_hand_quantity - reserved_quantity`，過期批也保留此差額；配貨 SQL 另以 `expiry_date IS NULL OR expiry_date >= today` 排除過期批。讀取端須同看 `expired`，不存第三個可變餘額 |
| 還能答應的數量 | 以貨主＋倉庫＋SKU 即時計算：未過期的現貨 − 已指定儲位 − `RESERVED` 移動的需求量；由 `GET /committable-stock` 查詢 |

### 1-2 倉內作業

```mermaid
erDiagram
    outbound_shipments ||--o{ outbound_shipment_lines : lines
    outbound_shipments ||--o{ outbound_wave_shipments : released_in
    outbound_waves ||--o{ outbound_wave_shipments : released
    outbound_shipments ||--o| outbound_picking_works : work
    outbound_picking_works ||--o{ outbound_pick_tasks : tasks
    outbound_shipments ||--o| outbound_packing_works : packing
    outbound_packing_works ||--o{ outbound_packing_lines : to_pack
    outbound_shipments ||--o{ outbound_cartons : cartons
    outbound_cartons ||--|{ outbound_carton_lines : contents
    outbound_cartons ||--o{ outbound_carton_records : records
    outbound_dock_doors ||--o{ outbound_dock_door_records : records
    outbound_dock_doors ||--o{ outbound_loads : parked_at
    outbound_dock_doors |o--o{ outbound_cartons : staged_at
    outbound_loads |o--o{ outbound_cartons : loaded_on
    outbound_loads ||--o{ outbound_load_shipments : carries
    outbound_shipments ||--o| outbound_load_shipments : on_load
    outbound_loads ||--o{ outbound_load_records : records
    inbound_orders ||--|{ inbound_order_lines : expected
    inbound_orders ||--o{ inbound_arrivals : arrives
    inbound_arrivals ||--o{ inbound_arrival_lines : inspected
    inbound_arrival_lines ||--o{ inbound_putaways : puts_away
    inbound_arrival_lines ||--o{ inbound_quantity_adjustments : adjusted
    outbound_shipments ||--o{ outbound_shipment_records : recorded
    outbound_shipments ||--o{ outbound_short_dated_acceptances : accepted
    inbound_orders ||--o{ inbound_order_records : recorded
    inbound_order_records ||--o{ inbound_order_record_changes : changed
    outbound_shipments {
        uuid id PK
        uuid order_id
        varchar external_order_no
        uuid stock_operation_id UK
        varchar status
        varchar cancellation_state
        bigint version
    }
    outbound_wave_shipments {
        uuid wave_id PK,FK
        uuid shipment_id PK,FK
    }
    outbound_pick_tasks {
        uuid id PK
        uuid work_id FK
        uuid move_id
        date expiry_date
        boolean mixed_expiry
        integer requested_quantity
        integer picked_quantity
        string shortage_reason
        string shortage_status
    }
```

| Outbound 資料責任 | 說明 |
| --- | --- |
| 實體外鍵 | wave shipments、works、tasks、cartons、load shipments 有 Outbound 內部 FK；`outbound_shipments.wave_id` 本身未定義 FK |
| 波次 | `outbound_waves` 與 `outbound_wave_shipments` 只能新增；出貨單收回後 `wave_id` 清空，曾經屬於哪一波留在 `outbound_wave_shipments` |
| 門口與出貨設定 | `outbound_dock_doors`、`outbound_facility_settings` 以 FK 指向 `facilities`，每次修改都留在只能新增的 `*_records`；集貨設定在放行時記到出貨單上，之後修改不影響已經放行的單 |
| 班車與集貨 | `outbound_load_shipments` 以出貨單為主鍵，一張單同時只在一班車上；箱子在哪個門口記在 `outbound_cartons.dock_door_id`，「到齊了沒」由箱子的門口和班車現在的門口比對得出，不另外存。上車後記在 `outbound_cartons.load_id`，交接後保留，交接清單就是依它列出 |
| Outbound 與 Inventory | Shipment 保存 move／order line correlation，實際庫存餘額由 Inventory 管理 |
| Inbound 模型 | `inbound_*` 由 `inbound` 模組負責，記錄到倉、驗收與上架；上架後由 Inventory 增加庫存；`POST /stock-receipts` 仍是直接增加庫存的收貨流程 |

## 2 資料責任與命名對照

| 資料群 | 資料維護責任 | 跨系統來源 |
| --- | --- | --- |
| owners、products、skus、facilities、owner_facilities | Logistics Data 主檔，可由 API 新增與修改；倉庫要先有儲位才能寫入 owner_facilities | 貨主與商品識別資料，不包含本次未實作的 ERP 同步 |
| product_records、product_record_changes | Logistics Data 商品異動紀錄，只能新增 | 由倉庫人員或貨主人員提出 |
| facility_records、owner_records | Logistics Data 倉庫與貨主的異動紀錄，只能新增 | 由倉庫人員提出 |
| carriers、carrier_records | Logistics Data 物流商主檔與它的異動紀錄；紀錄只能新增，停用也是一次修改 | 由倉庫人員提出 |
| stock_locations、stock_operation_types | Inventory 庫位與作業配置；倉庫的第一個庫位建立時，同時建立收貨與出貨的作業類型 | facility 身分引用主檔 |
| stock_location_records | Inventory 庫位的異動紀錄，只能新增 | 由倉庫人員提出 |
| orders、order_lines | Ordering | externalOrderNo、shipTo、promisedDeliveryDate、dispatchBy、releasePriority、deliveryMethod、carrierId、placedAt 由上游提供；receivedAt 由系統產生；指定的物流商由 `order_carrier_sources` view 檢查是否可用；每一行「出貨時至少剩幾天」收單時固定，沒指定就取 `order_product_sources` view 的商品設定 |
| stock_quants、stock_operations、stock_moves、stock_move_lines | Inventory | 訂單需求由 `stock_order_movement_sources` view 讀取；收貨由 receipt command 提供 |
| owner_allocation_policies | Inventory 配貨設定 | 缺省使用 `DISPATCH_DATE_FIRST` |
| stock_records、stock_record_changes | Inventory 庫存異動紀錄，只能新增 | 收貨帶入入庫單與上架的人；更正由倉庫人員提出 |
| order_records、stock_operation_records、stock_operation_record_lines、outbound_shipment_records、order_cancellation_records | 訂單從建立到交運的操作紀錄，只能新增；Ordering、Inventory、Outbound、Fulfillment 各記自己的事，查詢時由 Fulfillment 合併 | 建立訂單與申請取消的人來自登入身分；事件觸發的動作沒有操作的人 |
| stock_receipt_requests | Inventory 收貨冪等紀錄 | receiptId 由呼叫端或流程傳入 |
| stock_putback_holds | Inventory 訂單取消後還沒放回儲位的貨，繼續占住不能賣 | 揀走的數量由 Outbound 的取消事件帶來；放回後由放回事件扣掉；找不到或放不回去的由回報事件扣掉，並把原來的儲位列入複查 |
| stock_recounts、stock_pick_shortages | Inventory 揀貨時貨少了的儲位與數量：那一格停用等複查，缺的改從別格拿或等補貨 | 缺幾件、原因與回報的人由 Outbound 的回報事件帶來；配貨改讀 `allocatable_stock_quants` view，等複查的儲位不在內 |
| stock_recount_reports、stock_counts、stock_count_lines | Inventory 為什麼要複查，以及每一次數到的結果；回報與數到的內容只能新增 | 商品另設的門檻讀 `recount_product_sources` view；已揀走、還沒出貨的數量讀 `picked_stock_sources` view，比較前先扣掉 |
| outbound_* | Outbound 倉內執行 | 已保留事實建立 Shipment，已指定儲位後建立揀貨工作，揀完後由人員包裝、集貨、上車並確認交接 |
| outbound_carton_records | Outbound 箱子的紀錄，只能新增 | 建箱、修改物流單號或重量、放到門口、上車、搬下車、移除的人來自登入身分；訂單取消後的作廢沒有操作的人 |
| outbound_load_records | Outbound 班車的紀錄，只能新增 | 開班車、換門口或改時間、加入與移出出貨單、停止加箱、確認交接與取消的人來自登入身分 |
| outbound_putback_works、outbound_putback_lines、outbound_putback_records | Outbound 取消後的放回工作、每一筆貨與紀錄；紀錄只能新增 | 找到與放回的人來自登入身分；掃到的儲位由 `putback_location_sources` view 檢查是否屬於這座倉庫 |
| cancellation_processes | Fulfillment（Events 模式） | 外部不可變 request、Outbound 與 Ordering outcome |
| event_outbox、event_inbox | 共用 messaging infrastructure | publication／subscriber 消費事實；不是另一份可人工編輯的業務狀態 |

## 3 View、跨表規則與狀態防呆

```mermaid
flowchart LR
    O[orders + order_lines] --> V[stock_order_movement_sources]
    T[stock_operation_types OUTBOUND] --> V
    V --> A[Inventory 註冊需求]
    Write[operation／moves／move_lines／pools 寫入] --> Commit[COMMIT 時 deferred constraint triggers]
    Commit -->|一致| OK[提交]
    Commit -->|不一致| Rollback[整筆回滾]
```

View 的逐欄型別與來源見 [資料字典：stock_order_movement_sources](04_DATA_DICTIONARY.md#stock_order_movement_sources)。

`stock_order_movement_sources` 是普通 view，僅排除 `orders.cancelled_at IS NOT NULL` 的訂單，不是另一個儲存的需求狀態，也沒有自帶 PK／索引。

`shipment_order_sources` 是 Ordering → Outbound 的唯讀來源 view：Outbound 建立出貨單時讀一次貨主單號、怎麼送與物流商，記在 `outbound_shipments` 的 `external_order_no`、`delivery_method`、`carrier_id`、`ship_to_zone`、`ship_to_address`，之後畫面、揀貨與箱號標籤都用出貨單自己的這幾欄，不再向訂單查。每一行「出貨時至少剩幾天」同時從 `shipment_order_line_sources` 讀一次，記在 `outbound_shipment_lines.min_remaining_days`，上車與交接前用它檢查貨夠不夠新鮮；貨主同意照出的批次記在只能新增的 `outbound_short_dated_acceptances`。`short_dated_product_sources` 是 Logistics Data → Inventory 的唯讀來源 view，列出快到期的貨時讀商品設定的天數。`packing_carrier_sources` 是 Logistics Data → Outbound 的唯讀來源 view，列出每一家物流商對包裝的要求（要不要填重量、能不能共用物流單號），包裝時用它檢查，見 [資料字典：packing_carrier_sources](04_DATA_DICTIONARY.md#packing_carrier_sources)。`order_carrier_sources` 是 Logistics Data → Ordering 的唯讀來源 view，只列沒有停用的物流商；Ordering 收單時用它檢查訂單指定的物流商，見 [資料字典：order_carrier_sources](04_DATA_DICTIONARY.md#order_carrier_sources)。逐欄來源見 [資料字典：shipment_order_sources](04_DATA_DICTIONARY.md#shipment_order_sources)。

| 防呆條件 | 實作位置 | 失敗處置 |
| --- | --- | --- |
| operation 至少一個 move，所有 move state 與 operation 一致 | 作業一致性延遲約束 | deferred constraint trigger 在交易結束時拋 `check_violation` |
| CONFIRMED／RESERVED／CANCELLED 不可有 move lines；ASSIGNED／DONE 的 line 總量加上等補貨的 `stock_pick_shortages` 數量等於 demand | 同上 | 整筆交易回滾 |
| pool.reserved = 引用該批的 ASSIGNED move lines 數量加總，加上還沒放回的 `stock_putback_holds` 數量 | 預留守恆延遲約束 | 整筆回滾，不能只改 pool 數字 |
| reserved 介於 0 與 on-hand | 庫存批次 CHECK 與餘額規則 | DB CHECK 或領域檢核拒絕 |
| 取消／履約時間與 correlation 合法 | 訂單狀態規則與部分資料庫關聯 CHECK | Domain 拒絕；不可假設 DB 已限制 orders.status 全部列舉 |
| Outbound state 與取消 metadata 一致 | 資料庫 CHECK 與出貨單狀態規則 | 無效 status／timestamps 回滾 |
| SQL nullable 與 CHECK | PostgreSQL CHECK 允許 UNKNOWN | 字典保持實際 NULL 宣告；有語意限制的欄位不因此變成 NOT NULL |

## 4 既有索引與查詢對齊

下表列出資料庫顯式索引；主鍵（PK）與唯一約束（UNIQUE）也會建立索引。

| 索引定義 | 所屬資料表 |
| --- | --- |
| `CREATE INDEX idx_skus_product ON skus (owner_id, product_code);` | `skus` |
| `CREATE UNIQUE INDEX ux_skus_owner_barcode ON skus (owner_id, barcode) WHERE (barcode IS NOT NULL);` | `skus` |
| `CREATE INDEX idx_orders_recent ON orders (received_at DESC, id DESC);` | `orders` |
| `CREATE UNIQUE INDEX uq_orders_cancellation_request ON orders (cancellation_request_id) WHERE (cancellation_request_id IS NOT NULL);` | `orders` |
| `CREATE UNIQUE INDEX uq_orders_fulfilled_shipment ON orders (fulfilled_by_shipment_id) WHERE (fulfilled_by_shipment_id IS NOT NULL);` | `orders` |
| `CREATE INDEX idx_order_lines_demand_fifo ON order_lines (owner_id, sku_code, order_id);` | `order_lines` |
| `CREATE INDEX idx_stock_quants_fefo ON stock_quants (owner_id, sku_code, expiry_date, in_date, id);` | `stock_quants` |
| `CREATE INDEX idx_stock_operations_confirmed_scope_queue ON stock_operations (owner_id, stock_operation_type_id, enqueued_at, id) WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';` | `stock_operations` |
| `CREATE INDEX idx_stock_operations_dispatch_sequence ON stock_operations (owner_id, stock_operation_type_id, dispatch_by, enqueued_at, id) WHERE state = 'CONFIRMED' AND direction = 'OUTBOUND';` | `stock_operations` |
| `CREATE UNIQUE INDEX uq_stock_operations_source_unit ON stock_operations (source_type, source_id, allocation_unit_key) WHERE (source_type IS NOT NULL);` | `stock_operations` |
| `CREATE INDEX idx_stock_moves_confirmed_operation_sku ON stock_moves (stock_operation_id, sku_code) WHERE ((state)::TEXT = 'CONFIRMED'::TEXT);` | `stock_moves` |
| `CREATE INDEX idx_stock_moves_operation_ordered ON stock_moves (stock_operation_id, line_sequence, id);` | `stock_moves` |
| `CREATE INDEX idx_stock_moves_reserved_sku ON stock_moves (owner_id, sku_code, stock_operation_id) WHERE state = 'RESERVED';` | `stock_moves` |
| `CREATE UNIQUE INDEX uq_stock_moves_operation_line_sequence ON stock_moves (stock_operation_id, line_sequence) WHERE (line_sequence IS NOT NULL);` | `stock_moves` |
| `CREATE UNIQUE INDEX uq_stock_moves_operation_source_line ON stock_moves (stock_operation_id, source_line_id) WHERE (source_line_id IS NOT NULL);` | `stock_moves` |
| `CREATE INDEX idx_stock_moves_reference ON stock_moves (reference_id) WHERE reference_id IS NOT NULL;` | `stock_moves` |
| `CREATE INDEX idx_stock_putback_holds_operation ON stock_putback_holds (stock_operation_id);` | `stock_putback_holds` |
| `CREATE INDEX idx_stock_putback_holds_quant ON stock_putback_holds (stock_quant_id);` | `stock_putback_holds` |
| `CREATE INDEX idx_stock_pick_shortages_waiting ON stock_pick_shortages (reported_at, pick_task_id) WHERE status = 'WAITING';` | `stock_pick_shortages` |
| `CREATE INDEX idx_stock_pick_shortages_operation ON stock_pick_shortages (stock_operation_id);` | `stock_pick_shortages` |
| `CREATE INDEX idx_stock_records_facility ON stock_records (facility_id, id);` | `stock_records` |
| `CREATE INDEX idx_stock_record_changes_record ON stock_record_changes (record_id, id);` | `stock_record_changes` |
| `CREATE INDEX idx_stock_record_changes_quant ON stock_record_changes (stock_quant_id);` | `stock_record_changes` |
| `CREATE INDEX idx_stock_move_lines_stock_quant ON stock_move_lines (stock_quant_id);` | `stock_move_lines` |
| `CREATE INDEX idx_event_inbox_event_id ON event_inbox (event_id);` | `event_inbox` |
| `CREATE INDEX idx_event_outbox_timestamp ON event_outbox ("timestamp");` | `event_outbox` |
| `CREATE INDEX idx_outbound_shipments_due_simulation ON outbound_shipments (created_at, id) WHERE ((status)::TEXT = 'CREATED'::TEXT);` | `outbound_shipments` |
| `CREATE INDEX idx_outbound_shipments_order ON outbound_shipments (order_id, created_at, id);` | `outbound_shipments` |
| `CREATE INDEX idx_outbound_shipments_release_queue ON outbound_shipments (facility_id, status, expedited_at, release_priority DESC, dispatch_by, created_at, id) WHERE status IN ('CREATED', 'WAITING_FOR_STOCK', 'RELEASED');` | `outbound_shipments` |
| `CREATE INDEX idx_outbound_wave_shipments_shipment ON outbound_wave_shipments (shipment_id);` | `outbound_wave_shipments` |
| `CREATE INDEX idx_outbound_shipment_lines_shipment ON outbound_shipment_lines (shipment_id, order_line_id);` | `outbound_shipment_lines` |
| `CREATE INDEX idx_outbound_putback_works_unfinished ON outbound_putback_works (created_at, id) WHERE status <> 'COMPLETED';` | `outbound_putback_works` |
| `CREATE INDEX idx_outbound_putback_lines_work ON outbound_putback_lines (work_id);` | `outbound_putback_lines` |
| `CREATE INDEX idx_outbound_putback_records_line ON outbound_putback_records (pick_task_id, recorded_at);` | `outbound_putback_records` |
| `CREATE INDEX idx_outbound_picking_works_open ON outbound_picking_works (id) WHERE status IN ('OPEN', 'PAUSED');` | `outbound_picking_works` |
| `CREATE INDEX idx_outbound_pick_tasks_work ON outbound_pick_tasks (work_id, id);` | `outbound_pick_tasks` |
| `CREATE INDEX idx_inbound_orders_recent ON inbound_orders (created_at DESC, id DESC);` | `inbound_orders` |
| `CREATE INDEX idx_inbound_orders_external_order_no ON inbound_orders (owner_id, external_order_no);` | `inbound_orders` |
| `CREATE INDEX idx_inbound_putaways_arrival ON inbound_putaways (arrival_id, sku_code);` | `inbound_putaways` |
| `CREATE INDEX idx_inbound_putaways_stock_updating ON inbound_putaways (stock_update_started_at, id) WHERE status = 'STOCK_UPDATING';` | `inbound_putaways` |
| `CREATE INDEX idx_inbound_quantity_adjustments_arrival ON inbound_quantity_adjustments (arrival_id, sku_code);` | `inbound_quantity_adjustments` |
| `CREATE INDEX idx_inbound_orders_status ON inbound_orders (status, expected_arrival_date);` | `inbound_orders` |
| `CREATE INDEX idx_inbound_putaways_needs_attention ON inbound_putaways (arrival_id) WHERE status = 'NEEDS_ATTENTION';` | `inbound_putaways` |
| `CREATE INDEX idx_inbound_order_records_order ON inbound_order_records (inbound_order_id, id);` | `inbound_order_records` |
| `CREATE INDEX idx_order_records_order ON order_records (order_id, id);` | `order_records` |
| `CREATE UNIQUE INDEX ux_order_records_once ON order_records (order_id, type) WHERE type <> 'CANCELLATION_REJECTED';` | `order_records` |
| `CREATE UNIQUE INDEX ux_order_records_rejected_request ON order_records (order_id, cancellation_request_id) WHERE type = 'CANCELLATION_REJECTED';` | `order_records` |
| `CREATE INDEX idx_stock_operation_records_operation ON stock_operation_records (stock_operation_id, id);` | `stock_operation_records` |
| `CREATE INDEX idx_stock_operation_record_lines_record ON stock_operation_record_lines (record_id, id);` | `stock_operation_record_lines` |
| `CREATE INDEX idx_outbound_shipment_records_shipment ON outbound_shipment_records (shipment_id, id);` | `outbound_shipment_records` |
| `CREATE UNIQUE INDEX ux_outbound_shipment_records_once ON outbound_shipment_records (shipment_id, type) WHERE type NOT IN ('RELEASED', 'UNRELEASED', 'PICKING_TAKEN_OVER', 'PICK_NOT_FOUND', 'PICK_DAMAGED', 'PICKING_PAUSED', 'PICKING_RESUMED', 'SHORT_DATED_ACCEPTED');` | `outbound_shipment_records` |
| `CREATE INDEX idx_order_cancellation_records_order ON order_cancellation_records (order_id, id);` | `order_cancellation_records` |
| `CREATE INDEX idx_inbound_order_record_changes_record ON inbound_order_record_changes (record_id, id);` | `inbound_order_record_changes` |
| `CREATE UNIQUE INDEX ux_cancellation_process_active_order ON cancellation_processes (order_id) WHERE state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING');` | `cancellation_processes` |

| 高頻查詢／用途 | 已有支援與分析 | 規劃狀態 |
| --- | --- | --- |
| 一座倉庫內 owner + sku 的有效批 FEFO | `idx_stock_quants_fefo` 支援 owner／sku 與 expiry_date／in_date／id；供給 SQL 另濾 `expiry_date IS NULL OR expiry_date >= today` 與可用數量 | 已存在 |
| 待配貨 FIFO／dispatch deadline queue | `idx_stock_operations_confirmed_scope_queue` 與 `idx_stock_operations_dispatch_sequence`；partial predicate 限 CONFIRMED OUTBOUND | 已存在 |
| 候選單是否包含 SKU、同 operation 行序 | `idx_stock_moves_confirmed_operation_sku`、`idx_stock_moves_operation_ordered` | 已存在 |
| Outbound 派工清單 | `idx_outbound_shipments_release_queue` 的 facility、status、expedited_at、priority DESC、dispatch_by、created_at、id | 已存在 |
| 最近訂單的 owner 篩選 | 現有 `idx_orders_recent(received_at DESC,id DESC)` 未以 owner 開頭 | 建議先 EXPLAIN ANALYZE；必要時新增 `(owner_id, received_at DESC, id DESC)`，尚未實作 |
| Inbox 保留清理 | 現有 PK 與 event_id index，沒有 processed_at index | 若啟用大量時間窗清理，再評估 `(processed_at)`；不是現有自動清理功能 |

## 5 並行寫入與隔離

```mermaid
flowchart LR
    Read[讀候選與供給快照] --> Plan[完整配置計畫]
    Plan --> Tx[交易內再驗證與寫入]
    Tx --> Version[operation／move／quant version]
    Tx --> Locks[必要路徑以固定順序取得悲觀寫鎖]
    Version --> Guard[DB Unique／Check／Deferred Trigger]
    Locks --> Guard
    Guard -->|成功| Commit[業務 + Outbox 同交易]
    Guard -->|衝突| Retry[回滾；依呼叫路徑重試或回報]
```

| 機制 | 控制方式 | 目的／界線 |
| --- | --- | --- |
| 樂觀鎖 | 訂單、庫存作業、庫存移動、庫存批次及倉內資料使用 `version` 欄位 | 偵測 stale update；SQL DEFAULT 0 不等於所有寫入都能跳過版本檢查 |
| operation／move 悲觀鎖 | 依作業識別碼鎖定資料；明細按識別碼排序取得寫鎖 | 取消、釋放與完成等需序列化的路徑；不是所有 SELECT 都 FOR UPDATE |
| 批次全域寫入順序 | 按 SKU、效期、入庫日及批次識別碼排序取得寫鎖 | 使用 `PESSIMISTIC_WRITE`；降低多批次鎖競爭／死鎖風險 |
| 取消 process | `SELECT ... FOR UPDATE` 搭配條件更新；每次須恰好更新一筆 | 防 Outbound／Ordering 重播與矛盾結果覆寫 |
| 唯一冪等 claim | receipt_id PK、process request_id PK、Inbox composite PK | 與業務 transaction 一起提交；失敗不保留半筆 claim |
| 事件 retry | 本地 optimistic + Kafka 分類重投；詳見 [整合與交易時序](06_INTEGRATION_AND_SEQUENCE.md) | 不能推論一般 HTTP request 也自動套用同一 retry policy |
