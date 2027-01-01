# 04｜資料字典

```mermaid
flowchart TD
    Dictionary[資料字典] --> Catalog[Logistics Data：主檔]
    Dictionary --> Ordering[Ordering：訂單]
    Dictionary --> Inventory[Inventory：庫位、庫存與移動]
    Dictionary --> Outbound[Outbound：倉內作業]
    Dictionary --> Inbound[Inbound：入庫]
    Dictionary --> Fulfillment[Fulfillment：取消協調]
    Dictionary --> Messaging[Messaging：Inbox／Outbox]
    Inventory --> SourceView[stock_order_movement_sources：訂單需求 View]
```

| 分節 | 可直接查閱的表／View |
| --- | --- |
| [Logistics Data｜主檔](#logistics-data) | [owners](#owners)、[products](#products)、[skus](#skus)、[product_records](#product_records)、[product_record_changes](#product_record_changes)、[facilities](#facilities)、[owner_facilities](#owner_facilities)、[facility_records](#facility_records)、[owner_records](#owner_records)、[carriers](#carriers)、[carrier_records](#carrier_records) |
| [Ordering｜訂單](#ordering) | [orders](#orders)、[order_lines](#order_lines)、[order_records](#order_records) |
| [Inventory｜庫位、庫存與移動](#inventory) | [stock_locations](#stock_locations)、[stock_quants](#stock_quants)、[owner_allocation_policies](#owner_allocation_policies)、[stock_operation_types](#stock_operation_types)、[stock_operations](#stock_operations)、[stock_moves](#stock_moves)、[stock_move_lines](#stock_move_lines)、[stock_putback_holds](#stock_putback_holds)、[stock_receipt_requests](#stock_receipt_requests)、[stock_records](#stock_records)、[stock_record_changes](#stock_record_changes)、[stock_location_records](#stock_location_records)、[stock_operation_records](#stock_operation_records)、[stock_operation_record_lines](#stock_operation_record_lines)、[stock_recounts](#stock_recounts)、[stock_pick_shortages](#stock_pick_shortages)、[stock_recount_reports](#stock_recount_reports)、[stock_counts](#stock_counts)、[stock_count_lines](#stock_count_lines) |
| [Outbound｜倉內作業](#outbound) | [outbound_shipments](#outbound_shipments)、[outbound_shipment_lines](#outbound_shipment_lines)、[outbound_waves](#outbound_waves)、[outbound_wave_shipments](#outbound_wave_shipments)、[outbound_picking_works](#outbound_picking_works)、[outbound_pick_tasks](#outbound_pick_tasks)、[outbound_packing_works](#outbound_packing_works)、[outbound_packing_lines](#outbound_packing_lines)、[outbound_cartons](#outbound_cartons)、[outbound_carton_lines](#outbound_carton_lines)、[outbound_carton_records](#outbound_carton_records)、[outbound_shipment_records](#outbound_shipment_records)、[outbound_short_dated_acceptances](#outbound_short_dated_acceptances)、[outbound_facility_settings](#outbound_facility_settings)、[outbound_facility_settings_records](#outbound_facility_settings_records)、[outbound_dock_doors](#outbound_dock_doors)、[outbound_dock_door_records](#outbound_dock_door_records)、[outbound_loads](#outbound_loads)、[outbound_load_shipments](#outbound_load_shipments)、[outbound_load_records](#outbound_load_records)、[outbound_putback_works](#outbound_putback_works)、[outbound_putback_lines](#outbound_putback_lines)、[outbound_putback_records](#outbound_putback_records) |
| [Inbound｜入庫](#inbound) | [inbound_orders](#inbound_orders)、[inbound_order_lines](#inbound_order_lines)、[inbound_arrivals](#inbound_arrivals)、[inbound_arrival_lines](#inbound_arrival_lines)、[inbound_putaways](#inbound_putaways)、[inbound_quantity_adjustments](#inbound_quantity_adjustments)、[inbound_order_records](#inbound_order_records)、[inbound_order_record_changes](#inbound_order_record_changes) |
| [Fulfillment｜取消協調](#fulfillment) | [cancellation_processes](#cancellation_processes)、[order_cancellation_records](#order_cancellation_records) |
| [Messaging｜事件基礎設施](#messaging) | [event_inbox](#event_inbox)、[event_outbox](#event_outbox) |
| [需求來源 View](#source-view) | [stock_order_movement_sources](#stock_order_movement_sources)、[shipment_order_sources](#shipment_order_sources)、[order_carrier_sources](#order_carrier_sources)、[packing_carrier_sources](#packing_carrier_sources)、[putback_location_sources](#putback_location_sources)、[allocatable_stock_quants](#allocatable_stock_quants)、[recount_product_sources](#recount_product_sources)、[picked_stock_sources](#picked_stock_sources)、[order_product_sources](#order_product_sources)、[shipment_order_line_sources](#shipment_order_line_sources)、[short_dated_product_sources](#short_dated_product_sources) |

每一行是一個實體欄位。「無」表示資料庫未設定預設值；PK 隱含不可為空，複合 FK 須整組解讀。各表下方另列完整約束定義。

唯一索引名稱可能出現在欄位約束欄；完整索引 SQL 與用途見 [資料模型與儲存](03_DATA_MODEL_AND_STORAGE.md)。

<a id="logistics-data"></a>

## 1 Logistics Data｜主檔

<a id="owners"></a>

### 1-1 貨主 `owners`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 貨主的唯一識別碼。 | `UUID` | PK | 否 | `無` | `owners_pkey` |
| `code` | 貨主代碼。 | `VARCHAR(64)` | — | 否 | `無` | `uq_owners_code` |
| `name` | 貨主名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `owners_pkey` | `PRIMARY KEY (id)` |
| `uq_owners_code` | `UNIQUE (code)` |

<a id="products"></a>

### 1-2 商品 `products`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 商品的唯一識別碼。 | `UUID` | PK | 否 | `無` | `products_pkey` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK | 否 | `無` | `uq_products_owner_code`<br>`fk_products_owner` |
| `product_code` | 貨主範圍內的商品代碼。 | `VARCHAR(64)` | — | 否 | `無` | `uq_products_owner_code` |
| `name` | 商品名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `temperature_zone` | 商品溫層：常溫 AMBIENT、冷藏 CHILLED、冷凍 FROZEN。 | `VARCHAR(32)` | — | 否 | `無` | `ck_products_temperature_zone` |
| `has_expiry_date` | 是否有效期；已有上架或庫存時，`ck_products_expiry_setting_unused` 會擋下修改。 | `BOOLEAN` | — | 否 | `TRUE` | — |
| `recount_difference_limit` | 複查時差幾件以內，數的人可以自己確認；空的表示用系統預設。 | `INTEGER` | — | 是 | `無` | `ck_products_recount_difference_limit` |
| `min_remaining_days` | 出貨時至少還要剩幾天才到期；訂單可以另外指定。沒有效期的商品只能是 0。 | `INTEGER` | — | 否 | `0` | `ck_products_min_remaining_days`<br>`ck_products_min_remaining_days_expiry` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_products_min_remaining_days` | `CHECK (min_remaining_days BETWEEN 0 AND 3650)` |
| `ck_products_min_remaining_days_expiry` | `CHECK (has_expiry_date OR min_remaining_days = 0)` |
| `ck_products_recount_difference_limit` | `CHECK (recount_difference_limit >= 0)` |
| `ck_products_temperature_zone` | `CHECK (temperature_zone IN ('AMBIENT', 'CHILLED', 'FROZEN'))` |
| `products_pkey` | `PRIMARY KEY (id)` |
| `uq_products_owner_code` | `UNIQUE (owner_id, product_code)` |
| `fk_products_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |

<a id="skus"></a>

### 1-3 商品規格 `skus`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 商品規格的唯一識別碼。 | `UUID` | PK | 否 | `無` | `skus_pkey` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK（複合） | 否 | `無` | `uq_skus_owner_code`<br>`fk_skus_product` |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | — | 否 | `無` | `uq_skus_owner_code` |
| `product_code` | 貨主範圍內的商品代碼。 | `VARCHAR(64)` | FK（複合） | 否 | `無` | `fk_skus_product` |
| `spec_name` | 商品規格名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `weight_gram` | 單件規格重量，單位為公克。 | `INTEGER` | — | 否 | `無` | `ck_skus_weight_positive` |
| `barcode` | 貼在貨上、現場掃描用的條碼；沒有時為空，現場改掃規格代碼。同一個貨主不能重複。 | `VARCHAR(64)` | — | 是 | `無` | `ck_skus_barcode`<br>`ux_skus_owner_barcode` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_skus_weight_positive` | `CHECK (weight_gram > 0)` |
| `ck_skus_barcode` | `CHECK (barcode IS NULL OR (barcode <> '' AND barcode = btrim(barcode)))` |
| `ux_skus_owner_barcode` | `UNIQUE INDEX (owner_id, barcode) WHERE barcode IS NOT NULL` |
| `skus_pkey` | `PRIMARY KEY (id)` |
| `uq_skus_owner_code` | `UNIQUE (owner_id, sku_code)` |
| `fk_skus_product` | `FOREIGN KEY (owner_id, product_code) REFERENCES products(owner_id, product_code)` |

<a id="facilities"></a>

### 1-4 設施 `facilities`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 設施的唯一識別碼。 | `UUID` | PK | 否 | `無` | `facilities_pkey` |
| `code` | 設施代碼。 | `VARCHAR(64)` | — | 否 | `無` | `uq_facilities_code` |
| `name` | 設施名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `facilities_pkey` | `PRIMARY KEY (id)` |
| `uq_facilities_code` | `UNIQUE (code)` |

<a id="owner_facilities"></a>

### 1-5 貨主設施授權 `owner_facilities`

新增時，`ck_owner_facilities_facility_has_location` 會擋下還沒有庫位的設施。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | PK（複合）、FK | 否 | `無` | `owner_facilities_pkey`<br>`fk_owner_facilities_owner` |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | PK（複合）、FK | 否 | `無` | `owner_facilities_pkey`<br>`fk_owner_facilities_facility` |

| 約束 | 精確定義 |
| --- | --- |
| `owner_facilities_pkey` | `PRIMARY KEY (owner_id, facility_id)` |
| `fk_owner_facilities_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |
| `fk_owner_facilities_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |

<a id="product_records"></a>

### 1-6 商品異動紀錄 `product_records`

只能新增；`trg_product_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `product_records_pkey` |
| `product_id` | 所屬商品。 | `UUID` | FK | 否 | `無` | `fk_product_records_product` |
| `type` | 新增商品 PRODUCT_CREATED、修改商品 PRODUCT_UPDATED、新增規格 SKU_ADDED、修改規格 SKU_UPDATED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_product_records_type` |
| `sku_code` | 與規格有關時的規格代碼。 | `VARCHAR(64)` | — | 是 | `無` | `ck_product_records_sku` |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_product_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `product_records_pkey` | `PRIMARY KEY (id)` |
| `ck_product_records_type` | `CHECK (type IN ('PRODUCT_CREATED', 'PRODUCT_UPDATED', 'SKU_ADDED', 'SKU_UPDATED'))` |
| `ck_product_records_sku` | `CHECK ((type LIKE 'SKU%') = (sku_code IS NOT NULL))` |
| `ck_product_records_update_reason` | `CHECK (type IN ('PRODUCT_CREATED', 'SKU_ADDED') OR COALESCE(btrim(reason), '') <> '')` |
| `fk_product_records_product` | `FOREIGN KEY (product_id) REFERENCES products(id)` |

<a id="product_record_changes"></a>

### 1-7 商品異動的改前與改後 `product_record_changes`

只能新增；`trg_product_record_changes_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `product_record_changes_pkey` |
| `record_id` | 所屬商品異動紀錄。 | `BIGINT` | FK | 否 | `無` | `fk_product_record_changes_record` |
| `field` | 改了哪一項：NAME、TEMPERATURE_ZONE、HAS_EXPIRY_DATE、SPEC_NAME、WEIGHT_GRAM。 | `VARCHAR(32)` | — | 否 | `無` | — |
| `value_before` | 改前；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | — |
| `value_after` | 改後；空值代表改成沒有內容，例如清除條碼。 | `VARCHAR(255)` | — | 是 | `無` | `ck_product_record_changes_value` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_product_record_changes_value` | `CHECK (value_before IS NOT NULL OR value_after IS NOT NULL)` |
| `product_record_changes_pkey` | `PRIMARY KEY (id)` |
| `fk_product_record_changes_record` | `FOREIGN KEY (record_id) REFERENCES product_records(id)` |

<a id="facility_records"></a>

### 1-8 倉庫異動紀錄 `facility_records`

只能新增；`trg_facility_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `facility_records_pkey` |
| `facility_id` | 所屬倉庫。 | `UUID` | FK | 否 | `無` | `fk_facility_records_facility` |
| `code_before` | 改前的代碼；新增時為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_facility_records_before`<br>`ck_facility_records_update_reason` |
| `name_before` | 改前的名稱；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | `ck_facility_records_before` |
| `code` | 改後的代碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `name` | 改後的名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_facility_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `facility_records_pkey` | `PRIMARY KEY (id)` |
| `ck_facility_records_before` | `CHECK ((code_before IS NULL) = (name_before IS NULL))` |
| `ck_facility_records_update_reason` | `CHECK (code_before IS NULL OR COALESCE(btrim(reason), '') <> '')` |
| `fk_facility_records_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |

<a id="owner_records"></a>

### 1-9 貨主異動紀錄 `owner_records`

只能新增；`trg_owner_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `owner_records_pkey` |
| `owner_id` | 所屬貨主。 | `UUID` | FK | 否 | `無` | `fk_owner_records_owner` |
| `code_before` | 改前的代碼；新增時為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_owner_records_before`<br>`ck_owner_records_update_reason` |
| `name_before` | 改前的名稱；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | `ck_owner_records_before` |
| `facility_ids_before` | 改前可使用的倉庫；新增時為空。 | `UUID[]` | — | 是 | `無` | `ck_owner_records_before` |
| `code` | 改後的代碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `name` | 改後的名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `facility_ids` | 改後可使用的倉庫。 | `UUID[]` | — | 否 | `無` | — |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_owner_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `owner_records_pkey` | `PRIMARY KEY (id)` |
| `ck_owner_records_before` | `CHECK ((code_before IS NULL) = (name_before IS NULL) AND (code_before IS NULL) = (facility_ids_before IS NULL))` |
| `ck_owner_records_update_reason` | `CHECK (code_before IS NULL OR COALESCE(btrim(reason), '') <> '')` |
| `fk_owner_records_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |

<a id="carriers"></a>

### 1-10 物流商 `carriers`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 物流商的唯一識別碼。 | `UUID` | PK | 否 | `無` | `carriers_pkey` |
| `code` | 物流商代碼。 | `VARCHAR(64)` | — | 否 | `無` | `uq_carriers_code` |
| `name` | 物流商名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `weight_required` | 包裝時每一箱是否都要填重量。 | `BOOLEAN` | — | 否 | `無` | — |
| `shared_tracking_no_allowed` | 同一張出貨單的多個箱子是否可以共用一個物流單號。 | `BOOLEAN` | — | 否 | `無` | — |
| `disabled` | 是否停用；停用後新訂單不能再指定，已經收下的訂單不受影響。 | `BOOLEAN` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `carriers_pkey` | `PRIMARY KEY (id)` |
| `uq_carriers_code` | `UNIQUE (code)` |

<a id="carrier_records"></a>

### 1-11 物流商異動紀錄 `carrier_records`

只能新增；`trg_carrier_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `carrier_records_pkey` |
| `carrier_id` | 所屬物流商。 | `UUID` | FK | 否 | `無` | `fk_carrier_records_carrier` |
| `code_before` | 改前的代碼；新增時為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_carrier_records_before`<br>`ck_carrier_records_update_reason` |
| `name_before` | 改前的名稱；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | `ck_carrier_records_before` |
| `weight_required_before` | 改前是否每一箱都要填重量；新增時為空。 | `BOOLEAN` | — | 是 | `無` | `ck_carrier_records_before` |
| `shared_tracking_no_allowed_before` | 改前是否可以共用一個物流單號；新增時為空。 | `BOOLEAN` | — | 是 | `無` | `ck_carrier_records_before` |
| `disabled_before` | 改前是否停用；新增時為空。 | `BOOLEAN` | — | 是 | `無` | `ck_carrier_records_before` |
| `code` | 改後的代碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `name` | 改後的名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `weight_required` | 改後是否每一箱都要填重量。 | `BOOLEAN` | — | 否 | `無` | — |
| `shared_tracking_no_allowed` | 改後是否可以共用一個物流單號。 | `BOOLEAN` | — | 否 | `無` | — |
| `disabled` | 改後是否停用。 | `BOOLEAN` | — | 否 | `無` | — |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_carrier_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `carrier_records_pkey` | `PRIMARY KEY (id)` |
| `ck_carrier_records_before` | `CHECK ((code_before IS NULL) = (name_before IS NULL) AND (code_before IS NULL) = (weight_required_before IS NULL) AND (code_before IS NULL) = (shared_tracking_no_allowed_before IS NULL) AND (code_before IS NULL) = (disabled_before IS NULL))` |
| `ck_carrier_records_update_reason` | `CHECK (code_before IS NULL OR COALESCE(btrim(reason), '') <> '')` |
| `fk_carrier_records_carrier` | `FOREIGN KEY (carrier_id) REFERENCES carriers(id)` |

<a id="ordering"></a>

## 2 Ordering｜訂單

<a id="orders"></a>

### 2-1 訂單 `orders`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 訂單的唯一識別碼。 | `UUID` | PK | 否 | `無` | `orders_pkey` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK、FK（複合） | 否 | `無` | `uq_orders_owner_external_no`<br>`fk_orders_owner`<br>`fk_orders_owner_facility` |
| `external_order_no` | 上游訂單編號；同一貨主內不可重複。 | `VARCHAR(128)` | — | 否 | `無` | `uq_orders_owner_external_no` |
| `ship_to_zone` | 收件區域代碼。 | `VARCHAR(32)` | — | 否 | `無` | — |
| `ship_to_address` | 收件地址。 | `VARCHAR(512)` | — | 否 | `無` | — |
| `promised_delivery_date` | 對上游承諾的交付日期。 | `DATE` | — | 否 | `無` | — |
| `dispatch_by` | 預定最晚出貨時間，供需求與波次排序使用。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `release_priority` | 出貨優先級，範圍 0–100；數值越高越優先。 | `INTEGER` | — | 否 | `無` | `ck_orders_release_priority` |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | FK（複合） | 否 | `無` | `fk_orders_owner_facility` |
| `delivery_method` | 怎麼送：交給物流商 CARRIER、倉庫自己的車送 OWN_FLEET、貨主自己來倉庫取 OWNER_PICKUP。 | `VARCHAR(32)` | — | 否 | `無` | `ck_orders_delivery_carrier`<br>`ck_orders_delivery_method` |
| `carrier_id` | 交給物流商時指定的那一家；其他方式為空。 | `UUID` | FK | 是 | `無` | `ck_orders_delivery_carrier`<br>`fk_orders_carrier` |
| `status` | 訂單狀態：PENDING、ALLOCATED、FULFILLED、CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | — |
| `received_at` | 系統受理訂單的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `placed_at` | 上游建立訂單的時間；呼叫端可省略。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `allocated_at` | 訂單整單配貨完成時間。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `cancelled_at` | 取消完成時間；未取消時為空。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |
| `fulfilled_at` | 完成出庫後確認訂單履約的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `cancellation_request_id` | 取消請求識別碼，關聯不可變的取消內容。 | `UUID` | — | 是 | `無` | `ck_orders_cancellation_correlation`<br>`uq_orders_cancellation_request` |
| `cancellation_reason` | 取消原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_orders_cancellation_correlation` |
| `fulfilled_by_shipment_id` | 完成此訂單履約的出貨單識別碼。 | `UUID` | — | 是 | `無` | `uq_orders_fulfilled_shipment` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_orders_cancellation_correlation` | `CHECK ((cancellation_request_id IS NULL) = (cancellation_reason IS NULL))` |
| `ck_orders_delivery_carrier` | `CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL))` |
| `ck_orders_delivery_method` | `CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP'))` |
| `ck_orders_release_priority` | `CHECK (release_priority BETWEEN 0 AND 100)` |
| `orders_pkey` | `PRIMARY KEY (id)` |
| `uq_orders_owner_external_no` | `UNIQUE (owner_id, external_order_no)` |
| `fk_orders_carrier` | `FOREIGN KEY (carrier_id) REFERENCES carriers(id)` |
| `fk_orders_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |
| `fk_orders_owner_facility` | `FOREIGN KEY (owner_id, facility_id) REFERENCES owner_facilities(owner_id, facility_id)` |

<a id="order_lines"></a>

### 2-2 訂單明細 `order_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 訂單明細的唯一識別碼。 | `UUID` | PK | 否 | `無` | `order_lines_pkey` |
| `order_id` | 訂單識別碼。 | `UUID` | FK | 否 | `無` | `uq_order_lines_order_line_no`<br>`fk_order_lines_order` |
| `line_no` | 訂單內的明細序號。 | `INTEGER` | — | 否 | `無` | `uq_order_lines_order_line_no` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK（複合） | 否 | `無` | `fk_order_lines_sku` |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | FK（複合） | 否 | `無` | `fk_order_lines_sku` |
| `quantity` | 此訂單明細的需求數量。 | `INTEGER` | — | 否 | `無` | `ck_order_lines_quantity_positive` |
| `min_remaining_days` | 出貨時至少還要剩幾天才到期；收單時固定，之後改商品設定不影響。沒有效期的商品為空。 | `INTEGER` | — | 是 | `無` | `ck_order_lines_min_remaining_days` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_order_lines_min_remaining_days` | `CHECK (min_remaining_days BETWEEN 0 AND 3650)` |
| `ck_order_lines_quantity_positive` | `CHECK (quantity > 0)` |
| `order_lines_pkey` | `PRIMARY KEY (id)` |
| `uq_order_lines_order_line_no` | `UNIQUE (order_id, line_no)` |
| `fk_order_lines_order` | `FOREIGN KEY (order_id) REFERENCES orders(id)` |
| `fk_order_lines_sku` | `FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)` |

<a id="order_records"></a>

### 2-3 訂單操作紀錄 `order_records`

只能新增；`trg_order_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `order_records_pkey` |
| `order_id` | 訂單識別碼；與訂單在同一次交易寫入，交易結束時才檢查。 | `UUID` | FK | 否 | `無` | `fk_order_records_order`<br>`ux_order_records_once`<br>`ux_order_records_rejected_request` |
| `type` | 建立訂單 PLACED、訂單已取消 CANCELLED、訂單無法取消 CANCELLATION_REJECTED、履約完成 FULFILLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_order_records_type`<br>`ck_order_records_cancellation_request`<br>`ux_order_records_once` |
| `cancellation_request_id` | 取消或拒絕的是哪一次申請；其他動作為空。 | `UUID` | — | 是 | `無` | `ck_order_records_cancellation_request`<br>`ux_order_records_rejected_request` |
| `recorded_at` | 寫入紀錄的時間，由資料庫填入；各模組的紀錄靠它合併出先後。 | `TIMESTAMPTZ` | — | 否 | `clock_timestamp()` | — |
| `recorded_by` | 建立訂單的使用者；由事件觸發的動作為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `order_records_pkey` | `PRIMARY KEY (id)` |
| `ck_order_records_type` | `CHECK (type IN ('PLACED', 'CANCELLED', 'CANCELLATION_REJECTED', 'FULFILLED'))` |
| `ck_order_records_cancellation_request` | `CHECK ((type IN ('CANCELLATION_STARTED', 'CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL))` |
| `fk_order_records_order` | `FOREIGN KEY (order_id) REFERENCES orders(id) DEFERRABLE INITIALLY DEFERRED` |
| `ux_order_records_once` | `UNIQUE INDEX (order_id, type) WHERE type <> 'CANCELLATION_REJECTED'` |
| `ux_order_records_rejected_request` | `UNIQUE INDEX (order_id, cancellation_request_id) WHERE type = 'CANCELLATION_REJECTED'` |

<a id="inventory"></a>

## 3 Inventory｜庫位、庫存與移動

<a id="stock_locations"></a>

### 3-1 庫位 `stock_locations`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫位的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_locations_pkey`<br>`uq_stock_locations_id_facility`<br>`uq_stock_locations_id_usage` |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | FK | 是 | `無` | `ck_stock_locations_facility_by_usage`<br>`uq_stock_locations_id_facility`<br>`fk_stock_locations_facility` |
| `code` | 庫位代碼，同一座倉庫內不重複。 | `VARCHAR(64)` | — | 否 | `無` | `uq_stock_locations_facility_code` |
| `name` | 庫位名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `usage` | 庫位用途：內部、供應商、客戶或盤點調整。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_locations_facility_by_usage`<br>`ck_stock_locations_usage`<br>`uq_stock_locations_id_usage` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_locations_facility_by_usage` | `CHECK ( (usage = 'INTERNAL' AND facility_id IS NOT NULL) OR (usage <> 'INTERNAL' AND facility_id IS NULL) )` |
| `ck_stock_locations_usage` | `CHECK (usage IN ('INTERNAL', 'SUPPLIER', 'CUSTOMER', 'INVENTORY'))` |
| `stock_locations_pkey` | `PRIMARY KEY (id)` |
| `uq_stock_locations_facility_code` | `UNIQUE NULLS NOT DISTINCT (facility_id, code)` |
| `uq_stock_locations_id_facility` | `UNIQUE (id, facility_id)` |
| `uq_stock_locations_id_usage` | `UNIQUE (id, usage)` |
| `fk_stock_locations_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |

<a id="stock_quants"></a>

### 3-2 庫存批次 `stock_quants`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫存批次的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_quants_pkey` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK（複合） | 否 | `無` | `uq_stock_quants_batch`<br>`fk_stock_quants_sku` |
| `location_id` | 庫位識別碼，指定實體庫存所在位置。 | `UUID` | FK（複合） | 否 | `無` | `uq_stock_quants_batch`<br>`fk_stock_quants_internal_location` |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | FK（複合） | 否 | `無` | `uq_stock_quants_batch`<br>`fk_stock_quants_sku` |
| `in_date` | 庫存入庫日期，參與批次識別與同效期排序。 | `DATE` | — | 否 | `無` | `uq_stock_quants_batch` |
| `expiry_date` | 批次有效期限；配貨時排除已過期批次。沒有效期的商品為空。 | `DATE` | — | 是 | `無` | `uq_stock_quants_batch` |
| `location_usage` | 庫存批次的庫位用途，固定為 INTERNAL。 | `VARCHAR(32)` | FK（複合） | 否 | `'INTERNAL'::VARCHAR` | `ck_stock_quants_location_usage_internal`<br>`fk_stock_quants_internal_location` |
| `on_hand_quantity` | 目前在手數量，包含已預留但尚未出庫的數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_quants_on_hand_non_negative`<br>`ck_stock_quants_reserved_not_above_on_hand` |
| `reserved_quantity` | 已指定給出庫需求、尚未實際扣帳的數量；不含只保留數量、還沒指定儲位的需求。 | `INTEGER` | — | 否 | `0` | `ck_stock_quants_reserved_non_negative`<br>`ck_stock_quants_reserved_not_above_on_hand` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |
| `updated_at` | 此筆資料最後更新時間。 | `TIMESTAMPTZ` | — | 否 | `CURRENT_TIMESTAMP` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_quants_location_usage_internal` | `CHECK (location_usage = 'INTERNAL')` |
| `ck_stock_quants_on_hand_non_negative` | `CHECK (on_hand_quantity >= 0)` |
| `ck_stock_quants_reserved_non_negative` | `CHECK (reserved_quantity >= 0)` |
| `ck_stock_quants_reserved_not_above_on_hand` | `CHECK (reserved_quantity <= on_hand_quantity)` |
| `stock_quants_pkey` | `PRIMARY KEY (id)` |
| `uq_stock_quants_batch` | `UNIQUE NULLS NOT DISTINCT (owner_id, location_id, sku_code, in_date, expiry_date)` |
| `fk_stock_quants_internal_location` | `FOREIGN KEY (location_id, location_usage) REFERENCES stock_locations(id, usage)` |
| `fk_stock_quants_sku` | `FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)` |

<a id="owner_allocation_policies"></a>

### 3-3 貨主配貨策略 `owner_allocation_policies`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | PK、FK | 否 | `無` | `owner_allocation_policies_pkey`<br>`owner_allocation_policies_owner_id_fkey` |
| `sequence_policy` | 需求排序策略：FIFO 或 DISPATCH_DATE_FIRST。 | `VARCHAR(32)` | — | 否 | `'DISPATCH_DATE_FIRST'::VARCHAR` | `owner_allocation_policies_sequence_policy_check` |

| 約束 | 精確定義 |
| --- | --- |
| `owner_allocation_policies_sequence_policy_check` | `CHECK (sequence_policy IN ('FIFO', 'DISPATCH_DATE_FIRST'))` |
| `owner_allocation_policies_pkey` | `PRIMARY KEY (owner_id)` |
| `owner_allocation_policies_owner_id_fkey` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |

<a id="stock_operation_types"></a>

### 3-4 庫存作業類型 `stock_operation_types`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫存作業類型的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_operation_types_pkey` |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | FK | 否 | `無` | `uq_stock_operation_types_facility_code`<br>`fk_stock_operation_types_facility` |
| `code` | 庫存作業類型代碼。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_operation_types_code`<br>`uq_stock_operation_types_facility_code` |
| `name` | 庫存作業類型名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `default_from_location_id` | 此作業類型預設的來源庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_operation_types_from_location` |
| `default_to_location_id` | 此作業類型預設的目的庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_operation_types_to_location` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_operation_types_code` | `CHECK (code IN ('INBOUND', 'OUTBOUND', 'INTERNAL'))` |
| `stock_operation_types_pkey` | `PRIMARY KEY (id)` |
| `uq_stock_operation_types_facility_code` | `UNIQUE (facility_id, code)` |
| `fk_stock_operation_types_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |
| `fk_stock_operation_types_from_location` | `FOREIGN KEY (default_from_location_id) REFERENCES stock_locations(id)` |
| `fk_stock_operation_types_to_location` | `FOREIGN KEY (default_to_location_id) REFERENCES stock_locations(id)` |

<a id="stock_operations"></a>

### 3-5 庫存作業 `stock_operations`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫存作業的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_operations_pkey` |
| `stock_operation_type_id` | 庫存作業類型識別碼。 | `UUID` | FK | 否 | `無` | `fk_stock_operations_type` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK | 否 | `無` | `fk_stock_operations_owner` |
| `from_location_id` | 庫存移動的來源庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_operations_from_location` |
| `to_location_id` | 庫存移動的目的庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_operations_to_location` |
| `dispatch_by` | 預定最晚出貨時間，供需求與波次排序使用。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_stock_operations_scheduling_by_direction` |
| `release_priority` | 出貨優先級，範圍 0–100；數值越高越優先。 | `INTEGER` | — | 是 | `無` | `ck_stock_operations_scheduling_by_direction` |
| `state` | 庫存作業狀態：CONFIRMED 等待、RESERVED 已保留數量、ASSIGNED 已指定儲位、DONE、CANCELLED。 | `VARCHAR(32)` | — | 否 | `'CONFIRMED'::VARCHAR` | `ck_stock_operations_state` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |
| `direction` | 作業方向：入庫 INBOUND 或出庫 OUTBOUND。 | `VARCHAR(32)` | — | 是 | `無` | `ck_stock_operations_direction`<br>`ck_stock_operations_scheduling_by_direction`<br>`ck_stock_operations_source_identity` |
| `source_type` | 外部需求的來源類型。 | `VARCHAR(32)` | — | 是 | `無` | `ck_stock_operations_source_identity`<br>`ck_stock_operations_source_type`<br>`uq_stock_operations_source_unit` |
| `source_id` | 來源業務單據的識別值，用於跨模組關聯。 | `VARCHAR(255)` | — | 是 | `無` | `ck_stock_operations_source_identity`<br>`uq_stock_operations_source_unit` |
| `allocation_unit_key` | 來源單據內的配貨單位識別值，用於區分配置單位。 | `VARCHAR(128)` | — | 是 | `無` | `ck_stock_operations_source_identity`<br>`uq_stock_operations_source_unit` |
| `policy_code` | 配貨政策代碼；整單履約使用 SHIP_COMPLETE。 | `VARCHAR(64)` | — | 是 | `無` | `ck_stock_operations_source_identity` |
| `enqueued_at` | 需求進入配貨佇列的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_stock_operations_source_identity` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_operations_direction` | `CHECK (direction IS NULL OR direction IN ('INBOUND', 'OUTBOUND', 'INTERNAL'))` |
| `ck_stock_operations_scheduling_by_direction` | `CHECK ( direction IS NULL OR (direction = 'INBOUND' AND dispatch_by IS NULL AND release_priority IS NULL) OR (direction IN ('OUTBOUND', 'INTERNAL') AND dispatch_by IS NOT NULL AND release_priority BETWEEN 0 AND 100) )` |
| `ck_stock_operations_source_identity` | `CHECK ( (direction = 'OUTBOUND' AND source_type IS NOT NULL AND btrim(source_id) <> '' AND btrim(allocation_unit_key) <> '' AND policy_code = 'SHIP_COMPLETE' AND enqueued_at IS NOT NULL) OR (direction IS DISTINCT FROM 'OUTBOUND' AND source_type IS NULL AND source_id IS NULL AND allocation_unit_key IS NULL AND policy_code IS NULL AND enqueued_at IS NULL) )` |
| `ck_stock_operations_source_type` | `CHECK ( source_type IS NULL OR source_type IN ('ORDER', 'TRANSFER', 'REPLENISHMENT', 'PRODUCTION', 'MANUAL') )` |
| `ck_stock_operations_state` | `CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED'))` |
| `stock_operations_pkey` | `PRIMARY KEY (id)` |
| `fk_stock_operations_from_location` | `FOREIGN KEY (from_location_id) REFERENCES stock_locations(id)` |
| `fk_stock_operations_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |
| `fk_stock_operations_to_location` | `FOREIGN KEY (to_location_id) REFERENCES stock_locations(id)` |
| `fk_stock_operations_type` | `FOREIGN KEY (stock_operation_type_id) REFERENCES stock_operation_types(id)` |

<a id="stock_moves"></a>

### 3-6 庫存移動需求 `stock_moves`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫存移動需求的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_moves_pkey` |
| `reference_id` | 更正、複查時那次數量，或放回到別的儲位的編號，與 `stock_records.reference_id` 相同；與 `stock_operation_id` 恰好有一個。 | `UUID` | — | 是 | `無` | `ck_stock_moves_origin`<br>`ck_stock_moves_reference_done` |
| `stock_operation_id` | 所屬的庫存作業識別碼；更正庫存時為空。 | `UUID` | FK | 是 | `無` | `ck_stock_moves_origin`<br>`fk_stock_moves_stock_operation`<br>`uq_stock_moves_operation_line_sequence`<br>`uq_stock_moves_operation_source_line` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | FK（複合） | 否 | `無` | `fk_stock_moves_sku` |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | FK（複合） | 否 | `無` | `fk_stock_moves_sku` |
| `from_location_id` | 庫存移動的來源庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_moves_from_location` |
| `to_location_id` | 庫存移動的目的庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_moves_to_location` |
| `demand_quantity` | 此筆庫存移動需要滿足的數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_moves_demand_quantity_positive` |
| `min_remaining_days` | 出貨時至少還要剩幾天；沒有效期的商品，以及不是出貨的搬運為空。 | `INTEGER` | — | 是 | `無` | `ck_stock_moves_expiry_requirement` |
| `min_expiry_date` | 出貨期限那天加上 `min_remaining_days`，建立時固定。過了期限才出的單再從當天往後算，由 `earliest_acceptable_expiry` 取較晚的一天。 | `DATE` | — | 是 | `無` | `ck_stock_moves_expiry_requirement` |
| `state` | 庫存移動狀態，須與所屬作業一致。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_moves_assigned_at`<br>`ck_stock_moves_state` |
| `created_at` | 資料建立時間。 | `TIMESTAMPTZ` | — | 否 | `CURRENT_TIMESTAMP` | — |
| `assigned_at` | 指定儲位與批次的時間；只保留數量時為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_stock_moves_assigned_at` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |
| `source_line_id` | 來源業務明細的識別值。 | `VARCHAR(255)` | — | 是 | `無` | `ck_stock_moves_source_line_identity`<br>`uq_stock_moves_operation_source_line` |
| `line_sequence` | 作業內的明細排序序號。 | `INTEGER` | — | 是 | `無` | `ck_stock_moves_source_line_identity`<br>`uq_stock_moves_operation_line_sequence` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_moves_assigned_at` | `CHECK ( (state IN ('CONFIRMED', 'RESERVED') AND assigned_at IS NULL) OR (state IN ('ASSIGNED', 'DONE') AND assigned_at IS NOT NULL) OR state = 'CANCELLED' )` |
| `ck_stock_moves_demand_quantity_positive` | `CHECK (demand_quantity > 0)` |
| `ck_stock_moves_expiry_requirement` | `CHECK (num_nonnulls(min_remaining_days, min_expiry_date) IN (0, 2) AND min_remaining_days >= 0)` |
| `ck_stock_moves_origin` | `CHECK (num_nonnulls(stock_operation_id, reference_id) = 1)` |
| `ck_stock_moves_reference_done` | `CHECK (reference_id IS NULL OR state = 'DONE')` |
| `ck_stock_moves_source_line_identity` | `CHECK ( (source_line_id IS NULL AND line_sequence IS NULL) OR (btrim(source_line_id) <> '' AND line_sequence > 0) )` |
| `ck_stock_moves_state` | `CHECK (state IN ('CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED'))` |
| `stock_moves_pkey` | `PRIMARY KEY (id)` |
| `fk_stock_moves_from_location` | `FOREIGN KEY (from_location_id) REFERENCES stock_locations(id)` |
| `fk_stock_moves_sku` | `FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)` |
| `fk_stock_moves_stock_operation` | `FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id)` |
| `fk_stock_moves_to_location` | `FOREIGN KEY (to_location_id) REFERENCES stock_locations(id)` |

<a id="stock_move_lines"></a>

### 3-7 庫存批次配置明細 `stock_move_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 庫存批次配置明細的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_move_lines_pkey` |
| `move_id` | 庫存移動需求識別碼。 | `UUID` | FK | 否 | `無` | `uq_stock_move_lines_move_quant`<br>`fk_stock_move_lines_move` |
| `stock_quant_id` | 被配置的庫存批次識別碼。 | `UUID` | FK | 否 | `無` | `uq_stock_move_lines_move_quant`<br>`fk_stock_move_lines_stock_quant` |
| `quantity` | 此移動需求分配至指定庫存批次的數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_move_lines_quantity_positive` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_move_lines_quantity_positive` | `CHECK (quantity > 0)` |
| `stock_move_lines_pkey` | `PRIMARY KEY (id)` |
| `uq_stock_move_lines_move_quant` | `UNIQUE (move_id, stock_quant_id)` |
| `fk_stock_move_lines_move` | `FOREIGN KEY (move_id) REFERENCES stock_moves(id)` |
| `fk_stock_move_lines_stock_quant` | `FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)` |

<a id="stock_putback_holds"></a>

### 3-8 等待放回的庫存 `stock_putback_holds`

訂單取消時已經揀走的貨。放回儲位之前繼續占住，不能賣；`held_quantity - put_back_quantity - unreturned_quantity` 計入該列庫存的 `reserved_quantity`。一筆揀貨任務可能橫跨同效期、不同入庫日的庫存列，因此每一列庫存一筆。找不到或放不回去的不再占住，原來的儲位列入 [stock_recounts](#stock_recounts)。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `pick_task_id` | 揀走這些貨的揀貨任務。跨模組參照，沒有外鍵。 | `UUID` | PK（複合） | 否 | `無` | `stock_putback_holds_pkey` |
| `stock_quant_id` | 貨原本所在的那一列庫存。 | `UUID` | PK（複合）、FK | 否 | `無` | `stock_putback_holds_pkey`<br>`fk_stock_putback_holds_quant` |
| `stock_operation_id` | 被取消的庫存作業。 | `UUID` | FK | 否 | `無` | `fk_stock_putback_holds_operation` |
| `held_quantity` | 取消時占住的數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_putback_holds_quantities` |
| `put_back_quantity` | 已經放回儲位的數量。 | `INTEGER` | — | 否 | `0` | `ck_stock_putback_holds_quantities` |
| `unreturned_quantity` | 找不到或放不回去的數量。 | `INTEGER` | — | 否 | `0` | `ck_stock_putback_holds_quantities` |
| `held_at` | 開始占住的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_putback_holds_quantities` | `CHECK (held_quantity > 0 AND put_back_quantity >= 0 AND unreturned_quantity >= 0 AND put_back_quantity + unreturned_quantity <= held_quantity)` |
| `stock_putback_holds_pkey` | `PRIMARY KEY (pick_task_id, stock_quant_id)` |
| `fk_stock_putback_holds_operation` | `FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id)` |
| `fk_stock_putback_holds_quant` | `FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id)` |
| `ck_stock_putback_holds_reserved_quant` | 交易結束時檢查：該列庫存的保留量等於移動明細加上等待放回的數量 |

<a id="stock_receipt_requests"></a>

### 3-9 收貨請求 `stock_receipt_requests`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `receipt_id` | 收貨請求識別碼；相同內容重送不重複入帳。 | `UUID` | PK | 否 | `無` | `stock_receipt_requests_pkey` |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | — | 否 | `無` | — |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | — | 否 | `無` | — |
| `location_id` | 庫位識別碼，指定實體庫存所在位置。 | `UUID` | — | 否 | `無` | — |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `in_date` | 庫存入庫日期，參與批次識別與同效期排序。 | `DATE` | — | 否 | `無` | — |
| `expiry_date` | 批次有效期限；配貨時排除已過期批次。沒有效期的商品為空。 | `DATE` | — | 是 | `無` | — |
| `quantity` | 本次收貨入帳數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_receipt_requests_quantity_positive` |
| `processed_at` | 收貨請求完成去重登記與入帳的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_receipt_requests_quantity_positive` | `CHECK (quantity > 0)` |
| `stock_receipt_requests_pkey` | `PRIMARY KEY (receipt_id)` |

<a id="stock_records"></a>

### 3-10 庫存異動紀錄 `stock_records`

只能新增；`trg_stock_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `stock_records_pkey` |
| `type` | 收貨 RECEIVED、出貨 SHIPPED、取消後放回 PUT_BACK、複查更正數量 RECOUNTED、更正儲位 LOCATION_CORRECTED、更正效期 EXPIRY_CORRECTED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_records_type`<br>`ck_stock_records_correction_reason` |
| `reference_id` | 收貨、出貨作業、放回、複查時那次數量或更正的編號。 | `UUID` | — | 否 | `無` | `uq_stock_records_reference` |
| `owner_id` | 貨主識別碼。 | `UUID` | FK | 否 | `無` | `fk_stock_records_owner` |
| `facility_id` | 設施識別碼。 | `UUID` | FK | 否 | `無` | `fk_stock_records_facility` |
| `inbound_order_id` | 由哪張入庫單上架；其他動作為空。跨模組參照，沒有外鍵。 | `UUID` | — | 是 | `無` | — |
| `reason` | 更正的原因，或複查時寫的說明；收貨、出貨與放回為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_stock_records_correction_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；系統執行時為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_records_pkey` | `PRIMARY KEY (id)` |
| `uq_stock_records_reference` | `UNIQUE (reference_id)` |
| `ck_stock_records_type` | `CHECK (type IN ('RECEIVED', 'SHIPPED', 'PUT_BACK', 'RECOUNTED', 'LOCATION_CORRECTED', 'EXPIRY_CORRECTED'))` |
| `ck_stock_records_correction_reason` | `CHECK (type IN ('RECEIVED', 'SHIPPED', 'PUT_BACK', 'RECOUNTED') OR COALESCE(btrim(reason), '') <> '')` |
| `fk_stock_records_owner` | `FOREIGN KEY (owner_id) REFERENCES owners(id)` |
| `fk_stock_records_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |

<a id="stock_record_changes"></a>

### 3-11 庫存異動的改前與改後 `stock_record_changes`

只能新增；`trg_stock_record_changes_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `stock_record_changes_pkey` |
| `record_id` | 所屬庫存異動紀錄。 | `BIGINT` | FK | 否 | `無` | `fk_stock_record_changes_record` |
| `stock_quant_id` | 改到哪一列庫存。 | `UUID` | FK | 否 | `無` | `fk_stock_record_changes_quant` |
| `on_hand_before` | 改前的現有數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_record_changes_quantities` |
| `on_hand_after` | 改後的現有數量。 | `INTEGER` | — | 否 | `無` | `ck_stock_record_changes_quantities` |

| 約束 | 精確定義 |
| --- | --- |
| `stock_record_changes_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_record_changes_quantities` | `CHECK (on_hand_before >= 0 AND on_hand_after >= 0 AND on_hand_before <> on_hand_after)` |
| `fk_stock_record_changes_record` | `FOREIGN KEY (record_id) REFERENCES stock_records(id)` |
| `fk_stock_record_changes_quant` | `FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id) DEFERRABLE INITIALLY DEFERRED` |

<a id="stock_location_records"></a>

### 3-12 庫位異動紀錄 `stock_location_records`

只能新增；`trg_stock_location_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `stock_location_records_pkey` |
| `location_id` | 所屬庫位。 | `UUID` | FK | 否 | `無` | `fk_stock_location_records_location` |
| `code_before` | 改前的代碼；新增時為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_stock_location_records_before`<br>`ck_stock_location_records_update_reason` |
| `name_before` | 改前的名稱；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | `ck_stock_location_records_before` |
| `code` | 改後的代碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `name` | 改後的名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_stock_location_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_location_records_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_location_records_before` | `CHECK ((code_before IS NULL) = (name_before IS NULL))` |
| `ck_stock_location_records_update_reason` | `CHECK (code_before IS NULL OR COALESCE(btrim(reason), '') <> '')` |
| `fk_stock_location_records_location` | `FOREIGN KEY (location_id) REFERENCES stock_locations(id)` |

<a id="stock_operation_records"></a>

### 3-13 庫存作業操作紀錄 `stock_operation_records`

只能新增；`trg_stock_operation_records_append_only` 會擋下修改與刪除。保留、指定與拿掉儲位都由系統執行，沒有操作的人；放回儲位與回報缺貨記下做的人。
出貨扣庫存記在 [stock_records](#stock_records)，這裡不重複。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `stock_operation_records_pkey` |
| `stock_operation_id` | 庫存作業識別碼；交易結束時才檢查。 | `UUID` | FK | 否 | `無` | `fk_stock_operation_records_operation` |
| `type` | 保留庫存 RESERVED、指定儲位 LOCATIONS_ASSIGNED、出貨單收回後拿掉儲位 LOCATIONS_UNASSIGNED、貨不夠退回等待 RESERVATION_LOST、訂單取消時釋放沒揀的 UNRESERVED、占住已揀的 HELD_FOR_PUTBACK、放回後空出來 PUT_BACK、找不到或放不回去 UNRETURNED、揀貨時貨少了 PICK_SHORTAGE、缺的改從別格拿 LOCATIONS_REASSIGNED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_operation_records_type` |
| `recorded_at` | 寫入紀錄的時間，由資料庫填入；各模組的紀錄靠它合併出先後。 | `TIMESTAMPTZ` | — | 否 | `clock_timestamp()` | — |
| `recorded_by` | 放回儲位或回報缺貨的使用者；其他動作由系統執行，為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_operation_records_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_operation_records_type` | `CHECK (type IN ('RESERVED', 'LOCATIONS_ASSIGNED', 'LOCATIONS_UNASSIGNED', 'RESERVATION_LOST', 'UNRESERVED', 'HELD_FOR_PUTBACK', 'PUT_BACK', 'UNRETURNED', 'PICK_SHORTAGE', 'LOCATIONS_REASSIGNED'))` |
| `fk_stock_operation_records_operation` | `FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id) DEFERRABLE INITIALLY DEFERRED` |

<a id="stock_operation_record_lines"></a>

### 3-14 指定儲位的明細 `stock_operation_record_lines`

只能新增；`trg_stock_operation_record_lines_append_only` 會擋下修改與刪除。「指定儲位」、「占住已揀的」、「放回」、「貨少了」與「改從別格拿」的紀錄有明細。
釋放庫存會刪掉 [stock_move_lines](#stock_move_lines)，當時從哪個儲位拿多少要靠這張表留下來。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `stock_operation_record_lines_pkey` |
| `record_id` | 所屬的操作紀錄。 | `BIGINT` | FK | 否 | `無` | `fk_stock_operation_record_lines_record` |
| `stock_quant_id` | 從哪一列庫存拿；儲位與商品由它得知。 | `UUID` | FK | 否 | `無` | `fk_stock_operation_record_lines_quant` |
| `quantity` | 拿多少。 | `INTEGER` | — | 否 | `無` | `ck_stock_operation_record_lines_quantity` |

| 約束 | 精確定義 |
| --- | --- |
| `stock_operation_record_lines_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_operation_record_lines_quantity` | `CHECK (quantity > 0)` |
| `fk_stock_operation_record_lines_record` | `FOREIGN KEY (record_id) REFERENCES stock_operation_records(id)` |
| `fk_stock_operation_record_lines_quant` | `FOREIGN KEY (stock_quant_id) REFERENCES stock_quants(id) DEFERRABLE INITIALLY DEFERRED` |

<a id="stock_recounts"></a>

### 3-15 等複查的儲位 `stock_recounts`

揀貨時找不到貨、發現貨壞了、取消的訂單沒放回，或有人回報數量不對，那一格的那個商品就不再配給別張單，複查完才解開。一格一個商品同時只有一筆還沒複查的。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 複查的唯一識別碼。 | `UUID` | PK | 否 | `無` | `stock_recounts_pkey` |
| `owner_id` | 貨主識別碼。 | `UUID` | FK（複合） | 否 | `無` | `fk_stock_recounts_sku`<br>`ux_stock_recounts_open` |
| `location_id` | 要複查的儲位。 | `UUID` | FK | 否 | `無` | `fk_stock_recounts_location`<br>`ux_stock_recounts_open` |
| `sku_code` | 要複查的商品規格。 | `VARCHAR(64)` | FK（複合） | 否 | `無` | `fk_stock_recounts_sku`<br>`ux_stock_recounts_open` |
| `opened_at` | 開始停用的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `closed_at` | 複查完的時間；還沒複查完為空。 | `TIMESTAMPTZ` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_recounts_pkey` | `PRIMARY KEY (id)` |
| `ux_stock_recounts_open` | `UNIQUE INDEX (owner_id, location_id, sku_code) WHERE closed_at IS NULL` |
| `fk_stock_recounts_location` | `FOREIGN KEY (location_id) REFERENCES stock_locations(id)` |
| `fk_stock_recounts_sku` | `FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)` |

<a id="stock_pick_shortages"></a>

### 3-16 揀貨時缺的數量 `stock_pick_shortages`

揀貨的人在一格拿不到要拿的數量。從原本的儲位拿掉後，改從別格拿（REASSIGNED）；別格也沒有就等補貨（WAITING），先回報的先補；訂單取消時一起取消（CANCELLED）。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `pick_task_id` | 缺貨的那一筆揀貨任務，同一筆只會回報一次。跨模組參照，沒有外鍵。 | `UUID` | PK | 否 | `無` | `stock_pick_shortages_pkey` |
| `stock_operation_id` | 所屬的庫存作業。 | `UUID` | FK | 否 | `無` | `fk_stock_pick_shortages_operation` |
| `move_id` | 所屬的庫存移動。 | `UUID` | FK | 否 | `無` | `fk_stock_pick_shortages_move` |
| `location_id` | 缺貨的那一格。 | `UUID` | FK | 否 | `無` | `fk_stock_pick_shortages_location` |
| `recount_id` | 因此要做的複查。 | `UUID` | FK | 否 | `無` | `fk_stock_pick_shortages_recount` |
| `quantity` | 缺幾件。 | `INTEGER` | — | 否 | `無` | `ck_stock_pick_shortages_quantity_positive` |
| `reason` | 儲位上找不到 NOT_FOUND、貨壞了 DAMAGED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_pick_shortages_reason` |
| `status` | 等補貨 WAITING、已改從別格拿 REASSIGNED、訂單取消 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_pick_shortages_status` |
| `reported_at` | 回報的時間，決定補貨的先後。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `reported_by` | 回報的人；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_pick_shortages_pkey` | `PRIMARY KEY (pick_task_id)` |
| `ck_stock_pick_shortages_quantity_positive` | `CHECK (quantity > 0)` |
| `ck_stock_pick_shortages_reason` | `CHECK (reason IN ('NOT_FOUND', 'DAMAGED'))` |
| `ck_stock_pick_shortages_status` | `CHECK (status IN ('WAITING', 'REASSIGNED', 'CANCELLED'))` |
| `fk_stock_pick_shortages_location` | `FOREIGN KEY (location_id) REFERENCES stock_locations(id)` |
| `fk_stock_pick_shortages_move` | `FOREIGN KEY (move_id) REFERENCES stock_moves(id)` |
| `fk_stock_pick_shortages_operation` | `FOREIGN KEY (stock_operation_id) REFERENCES stock_operations(id)` |
| `fk_stock_pick_shortages_recount` | `FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)` |
| `ck_stock_pick_shortages_operation_group` | 交易結束時檢查：每一筆移動已指定儲位的數量加上等補貨的數量，等於需求數量 |

<a id="stock_recount_reports"></a>

### 3-17 為什麼要複查 `stock_recount_reports`

同一格還沒複查完之前，可能有好幾個人回報，每次一筆。只能新增；`trg_stock_recount_reports_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 揀貨時的回報用那一筆揀貨任務的編號，取消後沒放回的用倉庫那一筆回報的編號，其他由畫面產生；重送時認得出是同一筆。 | `UUID` | PK | 否 | `無` | `stock_recount_reports_pkey` |
| `recount_id` | 所屬的複查。 | `UUID` | FK | 否 | `無` | `fk_stock_recount_reports_recount` |
| `cause` | 揀貨時找不到 NOT_FOUND、揀貨時發現壞了 DAMAGED、取消的訂單沒放回 UNRETURNED、回報數量不對 REQUESTED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_recount_reports_cause`<br>`ck_stock_recount_reports_quantity`<br>`ck_stock_recount_reports_reason` |
| `quantity` | 揀貨時缺幾件，或取消後幾件沒放回；只是說數量不對時為空。 | `INTEGER` | — | 是 | `無` | `ck_stock_recount_reports_quantity` |
| `reason` | 為什麼數量不對，或為什麼沒放回；揀貨時的回報為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_stock_recount_reports_reason` |
| `reported_at` | 回報的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `reported_by` | 回報的人；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `stock_recount_reports_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_recount_reports_cause` | `CHECK (cause IN ('NOT_FOUND', 'DAMAGED', 'UNRETURNED', 'REQUESTED'))` |
| `ck_stock_recount_reports_quantity` | `CHECK (CASE WHEN cause = 'REQUESTED' THEN quantity IS NULL ELSE COALESCE(quantity, 0) > 0 END)` |
| `ck_stock_recount_reports_reason` | `CHECK (cause NOT IN ('UNRETURNED', 'REQUESTED') OR COALESCE(btrim(reason), '') <> '')` |
| `fk_stock_recount_reports_recount` | `FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)` |

<a id="stock_counts"></a>

### 3-18 複查時每一次數到的結果 `stock_counts`

差太多時要由別人確認；別人也可以退回重數，所以一次複查可能數好幾次。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 由畫面產生；重送時相同，只更正一次。 | `UUID` | PK | 否 | `無` | `stock_counts_pkey` |
| `recount_id` | 所屬的複查。 | `UUID` | FK | 否 | `無` | `fk_stock_counts_recount`<br>`ux_stock_counts_undecided` |
| `status` | 等別人確認 AWAITING_CONFIRMATION、已更正庫存 APPLIED、退回重數 REJECTED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_stock_counts_status`<br>`ck_stock_counts_decided`<br>`ck_stock_counts_rejection_reason` |
| `confirmation_required` | 差太多，數的人不能自己確認。 | `BOOLEAN` | — | 否 | `無` | `ck_stock_counts_status`<br>`ck_stock_counts_decided` |
| `note` | 數的人寫的說明。 | `VARCHAR(512)` | — | 是 | `無` | — |
| `counted_at` | 送出的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `counted_by` | 數的人；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | `ck_stock_counts_another_person` |
| `decided_at` | 別人確認或退回的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_stock_counts_decided` |
| `decided_by` | 確認或退回的人；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | `ck_stock_counts_another_person` |
| `rejection_reason` | 退回的原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_stock_counts_rejection_reason` |

| 約束 | 精確定義 |
| --- | --- |
| `stock_counts_pkey` | `PRIMARY KEY (id)` |
| `ck_stock_counts_another_person` | `CHECK (status <> 'APPLIED' OR decided_by IS NULL OR decided_by <> counted_by)` |
| `ck_stock_counts_decided` | `CHECK ((decided_at IS NOT NULL) = (confirmation_required AND status <> 'AWAITING_CONFIRMATION'))` |
| `ck_stock_counts_rejection_reason` | `CHECK ((status = 'REJECTED') = (COALESCE(btrim(rejection_reason), '') <> ''))` |
| `ck_stock_counts_status` | `CHECK (status = 'APPLIED' OR (confirmation_required AND status IN ('AWAITING_CONFIRMATION', 'REJECTED')))` |
| `ux_stock_counts_undecided` | `UNIQUE INDEX (recount_id) WHERE status <> 'REJECTED'` |
| `fk_stock_counts_recount` | `FOREIGN KEY (recount_id) REFERENCES stock_recounts(id)` |

<a id="stock_count_lines"></a>

### 3-19 每一種效期數到幾件 `stock_count_lines`

只能新增；`trg_stock_count_lines_append_only` 會擋下修改與刪除。庫存加或減 `good_quantity - shelf_quantity` 件。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `count_id` | 所屬的那次數量。 | `UUID` | FK | 否 | `無` | `fk_stock_count_lines_count`<br>`uq_stock_count_lines_expiry` |
| `expiry_date` | 效期；沒有效期的商品為空。 | `DATE` | — | 是 | `無` | `uq_stock_count_lines_expiry` |
| `shelf_quantity` | 帳上應該在架上的數量；已揀走還沒出貨的、取消後還沒放回的不算。 | `INTEGER` | — | 否 | `無` | `ck_stock_count_lines_quantities` |
| `good_quantity` | 可以出的幾件。 | `INTEGER` | — | 否 | `無` | `ck_stock_count_lines_quantities` |
| `damaged_quantity` | 壞了的幾件；不包含在可以出的裡面，確認後從庫存扣掉。 | `INTEGER` | — | 否 | `無` | `ck_stock_count_lines_quantities` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_stock_count_lines_quantities` | `CHECK (shelf_quantity >= 0 AND good_quantity >= 0 AND damaged_quantity >= 0)` |
| `uq_stock_count_lines_expiry` | `UNIQUE NULLS NOT DISTINCT (count_id, expiry_date)` |
| `fk_stock_count_lines_count` | `FOREIGN KEY (count_id) REFERENCES stock_counts(id)` |

<a id="outbound"></a>

## 4 Outbound｜倉內作業

<a id="outbound_shipments"></a>

### 4-1 出貨單 `outbound_shipments`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 出貨單的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_shipments_pkey` |
| `order_id` | 訂單識別碼。 | `UUID` | — | 否 | `無` | — |
| `external_order_no` | 貨主單號；出貨單建立時從 [shipment_order_sources](#shipment_order_sources) 記下，之後不變。 | `VARCHAR(128)` | — | 否 | `無` | `ck_outbound_shipments_external_order_no` |
| `delivery_method` | 怎麼送：CARRIER、OWN_FLEET 或 OWNER_PICKUP；與貨主單號同時記下，之後不變。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_shipments_delivery_carrier`<br>`ck_outbound_shipments_delivery_method` |
| `carrier_id` | 訂單指定的物流商，與貨主單號同時記下，之後不變；不是交給物流商時為空。 | `UUID` | — | 是 | `無` | `ck_outbound_shipments_delivery_carrier` |
| `ship_to_zone` | 收件區域；與貨主單號同時記下，之後不變。箱號標籤印的是這一份。 | `VARCHAR(32)` | — | 否 | `無` | — |
| `ship_to_address` | 收件地址；與貨主單號同時記下，之後不變。 | `VARCHAR(512)` | — | 否 | `無` | — |
| `owner_id` | 貨主識別碼，用於區分資料與庫存歸屬。 | `UUID` | — | 否 | `無` | — |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | — | 否 | `無` | — |
| `created_at` | 資料建立時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `dispatch_by` | 預定最晚出貨時間，供派工排序使用。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `release_priority` | 出貨優先級，範圍 0–100；數值越高越優先。 | `INTEGER` | — | 否 | `無` | `ck_outbound_shipments_release_priority` |
| `expedited_at` | 調到最前面的時間；沒有調過為空。排隊時先看這一欄。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `status` | 出貨作業狀態，從建立、揀貨、包裝至交運或取消。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_shipments_cancellation_matches_status`<br>`ck_outbound_shipments_status` |
| `wave_id` | 目前由哪一個波次放行；還沒放行或已收回為空。 | `UUID` | — | 是 | `無` | `ck_outbound_shipments_staging_required` |
| `staging_required` | 放行當下倉庫的集貨設定，之後修改設定不影響這張單；還沒放行或已收回為空。 | `BOOLEAN` | — | 是 | `無` | `ck_outbound_shipments_staging_required` |
| `cancellation_state` | 出貨單的取消處理狀態，與正常出庫狀態分開記錄。 | `VARCHAR(32)` | — | 是 | `無` | `ck_outbound_shipments_cancellation_matches_status`<br>`ck_outbound_shipments_cancellation_metadata`<br>`ck_outbound_shipments_cancellation_state` |
| `cancellation_request_id` | 取消請求識別碼，關聯不可變的取消內容。 | `UUID` | — | 是 | `無` | `ck_outbound_shipments_cancellation_metadata` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |
| `cancellation_requested_at` | 提出出貨單取消請求的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_shipments_cancellation_metadata` |
| `cancellation_reason` | 取消原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_shipments_cancellation_metadata` |
| `cancelled_at` | 取消完成時間；未取消時為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_shipments_cancellation_metadata` |
| `stock_operation_id` | 所屬或關聯的庫存作業識別碼。 | `UUID` | — | 否 | `無` | `uq_outbound_shipments_stock_operation` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_shipments_cancellation_matches_status` | `CHECK ( cancellation_state IS NULL OR (cancellation_state = 'REQUESTED' AND status = 'CANCELLING') OR (cancellation_state = 'COMPLETED' AND status = 'CANCELLED') OR (cancellation_state = 'REJECTED' AND status = 'HANDED_OVER_TO_CARRIER'))` |
| `ck_outbound_shipments_cancellation_metadata` | `CHECK ( (cancellation_state IS NULL AND cancellation_request_id IS NULL AND cancellation_requested_at IS NULL AND cancellation_reason IS NULL AND cancelled_at IS NULL) OR (cancellation_state IN ('REQUESTED', 'REJECTED') AND cancellation_request_id IS NOT NULL AND cancellation_requested_at IS NOT NULL AND cancellation_reason IS NOT NULL AND cancelled_at IS NULL) OR (cancellation_state = 'COMPLETED' AND cancellation_request_id IS NOT NULL AND cancellation_requested_at IS NOT NULL AND cancellation_reason IS NOT NULL AND cancelled_at IS NOT NULL))` |
| `ck_outbound_shipments_cancellation_state` | `CHECK ( cancellation_state IS NULL OR cancellation_state IN ('REQUESTED', 'COMPLETED', 'REJECTED'))` |
| `ck_outbound_shipments_delivery_carrier` | `CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL))` |
| `ck_outbound_shipments_delivery_method` | `CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP'))` |
| `ck_outbound_shipments_external_order_no` | `CHECK (btrim(external_order_no) <> '')` |
| `ck_outbound_shipments_release_priority` | `CHECK (release_priority BETWEEN 0 AND 100)` |
| `ck_outbound_shipments_status` | `CHECK (status IN ( 'CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKING', 'PACKED', 'STAGED', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED'))` |
| `ck_outbound_shipments_staging_required` | `CHECK ((wave_id IS NULL) = (staging_required IS NULL))` |
| `uq_outbound_shipments_stock_operation` | `UNIQUE (stock_operation_id)` |
| `outbound_shipments_pkey` | `PRIMARY KEY (id)` |

<a id="outbound_shipment_lines"></a>

### 4-2 出貨明細 `outbound_shipment_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `move_id` | 庫存移動需求識別碼。 | `UUID` | PK | 否 | `無` | `outbound_shipment_lines_pkey` |
| `shipment_id` | 出貨單識別碼。 | `UUID` | FK | 否 | `無` | `fk_outbound_shipment_lines_shipment` |
| `order_line_id` | 來源訂單明細識別碼。 | `UUID` | — | 否 | `無` | — |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `quantity` | 此出貨明細的商品數量。 | `INTEGER` | — | 否 | `無` | `ck_outbound_shipment_lines_quantity` |
| `min_remaining_days` | 出貨時至少還要剩幾天；出貨單建立時從 [shipment_order_line_sources](#shipment_order_line_sources) 記下，之後不變。沒有效期的商品為空。 | `INTEGER` | — | 是 | `無` | `ck_outbound_shipment_lines_min_remaining_days` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_shipment_lines_quantity` | `CHECK (quantity > 0)` |
| `ck_outbound_shipment_lines_min_remaining_days` | `CHECK (min_remaining_days BETWEEN 0 AND 3650)` |
| `outbound_shipment_lines_pkey` | `PRIMARY KEY (move_id)` |
| `fk_outbound_shipment_lines_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id) ON DELETE CASCADE` |

<a id="outbound_waves"></a>

### 4-3 出庫波次 `outbound_waves`

一次放行的紀錄。只能新增；`trg_outbound_waves_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 波次的唯一識別碼，由放行的一方產生；重送同一個編號不會再放行一次。 | `UUID` | PK | 否 | `無` | `outbound_waves_pkey` |
| `facility_id` | 設施識別碼，指定作業所屬倉儲設施。 | `UUID` | — | 否 | `無` | — |
| `owner_id` | 放行時選的貨主條件；沒有選為空。 | `UUID` | — | 是 | `無` | — |
| `dispatch_by_cutoff` | 放行時選的出貨期限條件；沒有選為空。 | `TIMESTAMPTZ` | — | 是 | `無` | — |
| `released_at` | 放行的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `released_by` | 放行的人；系統放行為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_waves_pkey` | `PRIMARY KEY (id)` |

<a id="outbound_wave_shipments"></a>

### 4-4 波次放行的出貨單 `outbound_wave_shipments`

波次放行了哪些出貨單。只能新增；`trg_outbound_wave_shipments_append_only` 會擋下修改與刪除。出貨單收回後不再指向波次，
曾經屬於哪一波留在這裡。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `wave_id` | 波次識別碼；交易結束時才檢查。 | `UUID` | PK、FK | 否 | `無` | `outbound_wave_shipments_pkey`<br>`fk_outbound_wave_shipments_wave` |
| `shipment_id` | 出貨單識別碼。 | `UUID` | PK、FK | 否 | `無` | `outbound_wave_shipments_pkey`<br>`fk_outbound_wave_shipments_shipment` |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_wave_shipments_pkey` | `PRIMARY KEY (wave_id, shipment_id)` |
| `fk_outbound_wave_shipments_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |
| `fk_outbound_wave_shipments_wave` | `FOREIGN KEY (wave_id) REFERENCES outbound_waves(id) DEFERRABLE INITIALLY DEFERRED` |

<a id="outbound_picking_works"></a>

### 4-5 揀貨工作 `outbound_picking_works`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 揀貨工作的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_picking_works_pkey` |
| `shipment_id` | 出貨單識別碼。 | `UUID` | FK | 否 | `無` | `uq_outbound_picking_works_shipment`<br>`fk_outbound_picking_works_shipment` |
| `status` | 待揀 OPEN、揀貨中 IN_PROGRESS、缺貨停下來 PAUSED、揀完 COMPLETED、取消 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_picking_works_status`<br>`ck_outbound_picking_works_started`<br>`ux_outbound_picking_works_picker` |
| `picker_id` | 現在由誰揀；還沒有人開始、由系統模擬，或沒有登入功能的部署為空。換人接手時改成接手的人。 | `UUID` | — | 是 | `無` | `ck_outbound_picking_works_started`<br>`ux_outbound_picking_works_picker` |
| `started_at` | 開始揀的時間；還沒開始為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_picking_works_started` |
| `holding_place` | 缺貨停下來時，已揀的貨放在哪裡；沒有揀到貨、沒有停過或已經揀完為空。 | `VARCHAR(128)` | — | 是 | `無` | `ck_outbound_picking_works_holding_place` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_picking_works_status` | `CHECK ( status IN ('OPEN', 'IN_PROGRESS', 'PAUSED', 'COMPLETED', 'CANCELLED'))` |
| `ck_outbound_picking_works_started` | `CHECK ((status <> 'OPEN' OR started_at IS NULL) AND (status NOT IN ('IN_PROGRESS', 'PAUSED', 'COMPLETED') OR started_at IS NOT NULL) AND (picker_id IS NULL OR started_at IS NOT NULL))` |
| `ux_outbound_picking_works_picker` | `UNIQUE INDEX (picker_id) WHERE picker_id IS NOT NULL AND status = 'IN_PROGRESS'`；一個人手上同時只有一張還沒揀完的工作 |
| `ck_outbound_picking_works_paused` | `CHECK (status <> 'PAUSED' OR picker_id IS NULL)`；停下來的工作不在任何人手上 |
| `ck_outbound_picking_works_holding_place` | `CHECK (holding_place IS NULL OR btrim(holding_place) <> '')` |
| `uq_outbound_picking_works_shipment` | `UNIQUE (shipment_id)` |
| `outbound_picking_works_pkey` | `PRIMARY KEY (id)` |
| `fk_outbound_picking_works_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |

<a id="outbound_pick_tasks"></a>

### 4-6 揀貨任務 `outbound_pick_tasks`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 揀貨任務的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_pick_tasks_pkey` |
| `order_line_id` | 來源訂單明細識別碼。 | `UUID` | — | 否 | `無` | — |
| `move_id` | 庫存移動需求識別碼。 | `UUID` | — | 否 | `無` | — |
| `sku_code` | 貨主範圍內的商品規格代碼，用於配貨與庫存識別。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `source_location_id` | 要去揀貨的庫位；同一筆移動分散在多個庫位時各一列；缺貨改派時也可能再回到同一個庫位。 | `UUID` | — | 否 | `無` | — |
| `expiry_date` | 要拿的效期；沒有效期的商品為空。同一筆移動在同一個庫位拿兩種效期時各一列。 | `DATE` | — | 是 | `無` | — |
| `mixed_expiry` | 決定庫位的當下，這個庫位同一個商品還有別的效期；拿的時候要確認效期。 | `BOOLEAN` | — | 否 | `FALSE` | — |
| `requested_quantity` | 揀貨任務要求的數量。 | `INTEGER` | — | 否 | `無` | `ck_outbound_pick_tasks_quantities` |
| `picked_quantity` | 已確認揀取的數量。 | `INTEGER` | — | 否 | `0` | `ck_outbound_pick_tasks_quantities` |
| `status` | 待揀 PENDING、揀齊 PICKED、拿到的比較少 SHORT_PICKED、不用揀了 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_pick_tasks_confirmation`<br>`ck_outbound_pick_tasks_status` |
| `confirmed_at` | 揀貨任務確認完成的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_pick_tasks_confirmation` |
| `picked_by` | 確認這一筆的人；還沒確認、由系統模擬，或沒有登入功能的部署為空。換人接手後，已確認的仍是原本的人。 | `UUID` | — | 是 | `無` | `ck_outbound_pick_tasks_picked_by` |
| `unscannable_reason` | 掃不了改用手動確認的原因；有掃描時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_pick_tasks_picked_by`<br>`ck_outbound_pick_tasks_unscannable_reason` |
| `shortage_reason` | 拿到的比較少時，儲位上找不到 NOT_FOUND 或貨壞了 DAMAGED。 | `VARCHAR(32)` | — | 是 | `無` | `ck_outbound_pick_tasks_shortage`<br>`ck_outbound_pick_tasks_shortage_reason` |
| `shortage_status` | 缺的數量：正在找別格 FINDING、已改從別格拿 REASSIGNED（另有一筆新的任務）、等補貨 WAITING_FOR_STOCK。 | `VARCHAR(32)` | — | 是 | `無` | `ck_outbound_pick_tasks_shortage`<br>`ck_outbound_pick_tasks_shortage_status` |
| `work_id` | 所屬揀貨工作識別碼。 | `UUID` | FK | 否 | `無` | `fk_outbound_pick_tasks_work` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_pick_tasks_confirmation` | `CHECK ( (status IN ('PICKED', 'SHORT_PICKED') AND confirmed_at IS NOT NULL) OR (status IN ('PENDING', 'CANCELLED') AND confirmed_at IS NULL))` |
| `ck_outbound_pick_tasks_quantities` | `CHECK ( requested_quantity > 0 AND picked_quantity BETWEEN 0 AND requested_quantity)` |
| `ck_outbound_pick_tasks_status` | `CHECK (status IN ('PENDING', 'PICKED', 'SHORT_PICKED', 'CANCELLED'))` |
| `ck_outbound_pick_tasks_picked_by` | `CHECK (status IN ('PICKED', 'SHORT_PICKED') OR (picked_by IS NULL AND unscannable_reason IS NULL))` |
| `ck_outbound_pick_tasks_unscannable_reason` | `CHECK (unscannable_reason IS NULL OR btrim(unscannable_reason) <> '')` |
| `ck_outbound_pick_tasks_shortage` | `CHECK ((status = 'SHORT_PICKED') = (shortage_reason IS NOT NULL) AND (status = 'SHORT_PICKED') = (shortage_status IS NOT NULL) AND (status <> 'SHORT_PICKED' OR picked_quantity < requested_quantity))` |
| `ck_outbound_pick_tasks_shortage_reason` | `CHECK (shortage_reason IN ('NOT_FOUND', 'DAMAGED'))` |
| `ck_outbound_pick_tasks_shortage_status` | `CHECK (shortage_status IN ('FINDING', 'REASSIGNED', 'WAITING_FOR_STOCK'))` |
| `outbound_pick_tasks_pkey` | `PRIMARY KEY (id)` |
| `fk_outbound_pick_tasks_work` | `FOREIGN KEY (work_id) REFERENCES outbound_picking_works(id) ON DELETE CASCADE` |

<a id="outbound_packing_works"></a>

### 4-7 包裝工作 `outbound_packing_works`

一張出貨單一份，按「開始包裝」時建立。同一張出貨單的建箱、修改、移除與完成都先鎖住這一列，所以不會同時進行。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 包裝工作的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_packing_works_pkey` |
| `shipment_id` | 出貨單識別碼。 | `UUID` | FK | 否 | `無` | `uq_outbound_packing_works_shipment`<br>`fk_outbound_packing_works_shipment` |
| `status` | 包裝中 IN_PROGRESS、已完成 COMPLETED、訂單取消後作廢 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_packing_works_status`<br>`ck_outbound_packing_works_completed` |
| `started_at` | 開始包裝的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `started_by` | 按開始包裝的人；系統模擬的為空。 | `UUID` | — | 是 | `無` | — |
| `completed_at` | 完成包裝的時間；還沒完成為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_packing_works_completed` |
| `completed_by` | 按完成包裝的人；還沒完成或系統模擬的為空。 | `UUID` | — | 是 | `無` | `ck_outbound_packing_works_completed` |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_packing_works_completed` | `CHECK ( (status = 'COMPLETED' AND completed_at IS NOT NULL) OR (status = 'IN_PROGRESS' AND completed_at IS NULL AND completed_by IS NULL) OR (status = 'CANCELLED' AND (completed_at IS NOT NULL OR completed_by IS NULL)))` |
| `ck_outbound_packing_works_status` | `CHECK (status IN ('IN_PROGRESS', 'COMPLETED', 'CANCELLED'))` |
| `outbound_packing_works_pkey` | `PRIMARY KEY (id)` |
| `uq_outbound_packing_works_shipment` | `UNIQUE (shipment_id)` |
| `fk_outbound_packing_works_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |

<a id="outbound_packing_lines"></a>

### 4-8 要裝的內容 `outbound_packing_lines`

開始包裝時記下每個商品揀到多少。完成包裝時，還在的箱子加起來必須等於這裡的數量。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `work_id` | 包裝工作識別碼。 | `UUID` | PK、FK | 否 | `無` | `outbound_packing_lines_pkey`<br>`fk_outbound_packing_lines_work` |
| `sku_code` | 商品規格編碼。 | `VARCHAR(64)` | PK | 否 | `無` | `outbound_packing_lines_pkey` |
| `quantity` | 揀到的數量。 | `INTEGER` | — | 否 | `無` | `ck_outbound_packing_lines_quantity` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_packing_lines_quantity` | `CHECK (quantity > 0)` |
| `outbound_packing_lines_pkey` | `PRIMARY KEY (work_id, sku_code)` |
| `fk_outbound_packing_lines_work` | `FOREIGN KEY (work_id) REFERENCES outbound_packing_works(id) ON DELETE CASCADE` |

<a id="outbound_cartons"></a>

### 4-9 箱子 `outbound_cartons`

箱子的內容建好就不改；裝錯了移除再重新建。移除與取消只改狀態，資料留著。箱號由序號 `outbound_carton_no_seq` 產生，整個系統不重複，也不重複使用。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 箱子的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_cartons_pkey` |
| `shipment_id` | 出貨單識別碼。 | `UUID` | FK | 否 | `無` | `fk_outbound_cartons_shipment`<br>`ex_outbound_cartons_tracking_no_one_shipment` |
| `carton_no` | 箱號：CTN 加十位數的流水號。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_cartons_carton_no`<br>`uq_outbound_cartons_carton_no` |
| `status` | 已裝箱 PACKED、已移除 REMOVED、訂單取消後作廢 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_cartons_status` |
| `carrier_id` | 出貨單的物流商；自己的車與貨主自取為空，也就沒有物流單號。 | `UUID` | — | 是 | `無` | `ck_outbound_cartons_tracking_no`<br>`ex_outbound_cartons_tracking_no_one_shipment` |
| `tracking_no` | 物流單號；可以之後再填。 | `VARCHAR(64)` | — | 是 | `無` | `ck_outbound_cartons_tracking_no`<br>`ex_outbound_cartons_tracking_no_one_shipment` |
| `weight_grams` | 重量，單位是公克；物流商要求時，完成包裝前要填。 | `INTEGER` | — | 是 | `無` | `ck_outbound_cartons_weight` |
| `dock_door_id` | 箱子在哪個門口，集貨掃描時記下；還沒集貨為空。上車後保留，搬下車就是回到這個門口。 | `UUID` | FK | 是 | `無` | `fk_outbound_cartons_dock_door` |
| `load_id` | 箱子在哪班車上；還沒上車為空。 | `UUID` | FK | 是 | `無` | `fk_outbound_cartons_load` |
| `pack_request_id` | 同一次「建箱」送出的箱子共用一個編號；重送時不會再建一次。 | `UUID` | — | 否 | `無` | — |
| `packed_at` | 建箱的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `packed_by` | 建箱的人；系統模擬的為空。 | `UUID` | — | 是 | `無` | — |
| `version` | 樂觀鎖版本號，用於偵測並行更新衝突。 | `BIGINT` | — | 否 | `0` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_cartons_carton_no` | `CHECK (btrim(carton_no) <> '')` |
| `ck_outbound_cartons_status` | `CHECK (status IN ('PACKED', 'REMOVED', 'CANCELLED'))` |
| `ck_outbound_cartons_tracking_no` | `CHECK (tracking_no IS NULL OR (carrier_id IS NOT NULL AND btrim(tracking_no) <> ''))` |
| `ck_outbound_cartons_weight` | `CHECK (weight_grams IS NULL OR weight_grams > 0)` |
| `outbound_cartons_pkey` | `PRIMARY KEY (id)` |
| `uq_outbound_cartons_carton_no` | `UNIQUE (carton_no)` |
| `fk_outbound_cartons_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |
| `fk_outbound_cartons_dock_door` | `FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)` |
| `fk_outbound_cartons_load` | `FOREIGN KEY (load_id) REFERENCES outbound_loads(id)` |
| `ex_outbound_cartons_tracking_no_one_shipment` | `EXCLUDE USING gist (carrier_id WITH =, tracking_no WITH =, shipment_id WITH <>) WHERE (tracking_no IS NOT NULL AND status = 'PACKED')`；同一家物流商的同一個物流單號只能出現在一張出貨單，已移除與已取消的箱子不算。需要 `btree_gist` 擴充套件。同一張出貨單的箱子能不能共用，由物流商的設定決定，在程式裡檢查 |
| `idx_outbound_cartons_shipment` | `INDEX (shipment_id, carton_no)` |

<a id="outbound_carton_lines"></a>

### 4-10 箱子的內容 `outbound_carton_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `carton_id` | 箱子識別碼。 | `UUID` | PK、FK | 否 | `無` | `outbound_carton_lines_pkey`<br>`fk_outbound_carton_lines_carton` |
| `sku_code` | 商品規格編碼。 | `VARCHAR(64)` | PK | 否 | `無` | `outbound_carton_lines_pkey` |
| `quantity` | 這一箱裝幾件。 | `INTEGER` | — | 否 | `無` | `ck_outbound_carton_lines_quantity` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_carton_lines_quantity` | `CHECK (quantity > 0)` |
| `outbound_carton_lines_pkey` | `PRIMARY KEY (carton_id, sku_code)` |
| `fk_outbound_carton_lines_carton` | `FOREIGN KEY (carton_id) REFERENCES outbound_cartons(id) ON DELETE CASCADE` |

<a id="outbound_carton_records"></a>

### 4-11 箱子的紀錄 `outbound_carton_records`

只能新增；`trg_outbound_carton_records_append_only` 會擋下修改與刪除。人員做的有操作的人；模擬程式與訂單取消後的作廢沒有。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `outbound_carton_records_pkey` |
| `carton_id` | 箱子識別碼。 | `UUID` | FK | 否 | `無` | `fk_outbound_carton_records_carton` |
| `type` | 建箱 PACKED、修改物流單號或重量 SHIPPING_DETAILS_CHANGED、放到門口 STAGED、上車 LOADED、搬下車 UNLOADED、移除 REMOVED、訂單取消後作廢 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_carton_records_type`<br>`ck_outbound_carton_records_reason`<br>`ck_outbound_carton_records_staged_door`<br>`ck_outbound_carton_records_load` |
| `tracking_no_before` | 修改之前的物流單號；其他動作為空。 | `VARCHAR(64)` | — | 是 | `無` | — |
| `weight_grams_before` | 修改之前的重量；其他動作為空。 | `INTEGER` | — | 是 | `無` | — |
| `tracking_no` | 這一筆發生之後的物流單號。 | `VARCHAR(64)` | — | 是 | `無` | — |
| `weight_grams` | 這一筆發生之後的重量，單位是公克。 | `INTEGER` | — | 是 | `無` | — |
| `dock_door_id_before` | 放到門口之前在哪個門口；第一次放與其他動作為空。 | `UUID` | FK | 是 | `無` | `fk_outbound_carton_records_dock_door_before` |
| `dock_door_id` | 這一筆發生之後在哪個門口；還沒集貨為空。 | `UUID` | FK | 是 | `無` | `ck_outbound_carton_records_staged_door`<br>`fk_outbound_carton_records_dock_door` |
| `load_id` | 上了或搬下哪班車；其他動作為空。 | `UUID` | FK | 是 | `無` | `ck_outbound_carton_records_load`<br>`fk_outbound_carton_records_load` |
| `reason` | 移除與搬下車的原因；其他動作為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_carton_records_reason` |
| `recorded_at` | 寫入紀錄的時間，由資料庫填入。 | `TIMESTAMPTZ` | — | 否 | `clock_timestamp()` | — |
| `recorded_by` | 操作的人；系統做的為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_carton_records_reason` | `CHECK (type NOT IN ('REMOVED', 'UNLOADED') OR COALESCE(btrim(reason), '') <> '')` |
| `ck_outbound_carton_records_load` | `CHECK ((type IN ('LOADED', 'UNLOADED')) = (load_id IS NOT NULL))` |
| `ck_outbound_carton_records_type` | `CHECK (type IN ('PACKED', 'SHIPPING_DETAILS_CHANGED', 'STAGED', 'LOADED', 'UNLOADED', 'REMOVED', 'CANCELLED'))` |
| `ck_outbound_carton_records_staged_door` | `CHECK (type <> 'STAGED' OR dock_door_id IS NOT NULL)` |
| `outbound_carton_records_pkey` | `PRIMARY KEY (id)` |
| `fk_outbound_carton_records_carton` | `FOREIGN KEY (carton_id) REFERENCES outbound_cartons(id)` |
| `fk_outbound_carton_records_dock_door` | `FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)` |
| `fk_outbound_carton_records_dock_door_before` | `FOREIGN KEY (dock_door_id_before) REFERENCES outbound_dock_doors(id)` |
| `fk_outbound_carton_records_load` | `FOREIGN KEY (load_id) REFERENCES outbound_loads(id)` |
| `idx_outbound_carton_records_carton` | `INDEX (carton_id, id)` |

<a id="outbound_shipment_records"></a>

### 4-12 出貨單操作紀錄 `outbound_shipment_records`

只能新增；`trg_outbound_shipment_records_append_only` 會擋下修改與刪除。人員放行、收回、調到最前面、開始揀貨、接手揀貨、揀貨完成、開始包裝、包裝完成、找到貨與放回有操作的人；模擬程式與事件觸發的沒有。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `outbound_shipment_records_pkey` |
| `shipment_id` | 出貨單識別碼；交易結束時才檢查。 | `UUID` | FK | 否 | `無` | `fk_outbound_shipment_records_shipment`<br>`ux_outbound_shipment_records_once` |
| `type` | 建立出貨單 CREATED、放行 RELEASED、收回 UNRELEASED、調到最前面 EXPEDITED、開始揀貨 PICKING_STARTED、接手揀貨 PICKING_TAKEN_OVER、揀貨時找不到貨 PICK_NOT_FOUND、揀貨時發現貨壞了 PICK_DAMAGED、缺貨停下來 PICKING_PAUSED、補到貨接著揀 PICKING_RESUMED、揀貨完成 PICKED、開始包裝 PACKING_STARTED、包裝完成 PACKED、集貨完成 STAGED、交給物流商 HANDED_OVER、訂單取消後現場停止作業 CANCELLATION_STARTED、找到貨 GOODS_FOUND、出貨單已取消 CANCELLED、出貨單無法取消 CANCELLATION_REJECTED、貨都處理完 GOODS_PUT_BACK、貨主同意照出不夠新鮮的貨 SHORT_DATED_ACCEPTED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_shipment_records_type`<br>`ck_outbound_shipment_records_cancellation_request`<br>`ck_outbound_shipment_records_reason`<br>`ux_outbound_shipment_records_once` |
| `cancellation_request_id` | 取消或拒絕的是哪一次申請；其他動作為空。 | `UUID` | — | 是 | `無` | `ck_outbound_shipment_records_cancellation_request` |
| `recorded_by` | 操作的人；系統做的為空。 | `UUID` | — | 是 | `無` | — |
| `reason` | 收回、調到最前面、接手揀貨與同意照出的原因；缺貨停下來時記的是已揀的貨放在哪裡；其他動作為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_shipment_records_reason` |
| `recorded_at` | 寫入紀錄的時間，由資料庫填入；各模組的紀錄靠它合併出先後。 | `TIMESTAMPTZ` | — | 否 | `clock_timestamp()` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_shipment_records_pkey` | `PRIMARY KEY (id)` |
| `ck_outbound_shipment_records_type` | `CHECK (type IN ('CREATED', 'RELEASED', 'UNRELEASED', 'EXPEDITED', 'PICKING_STARTED', 'PICKING_TAKEN_OVER', 'PICK_NOT_FOUND', 'PICK_DAMAGED', 'PICKING_PAUSED', 'PICKING_RESUMED', 'PICKED', 'PACKING_STARTED', 'PACKED', 'STAGED', 'HANDED_OVER', 'CANCELLATION_STARTED', 'GOODS_FOUND', 'CANCELLED', 'CANCELLATION_REJECTED', 'GOODS_PUT_BACK', 'SHORT_DATED_ACCEPTED'))` |
| `ck_outbound_shipment_records_reason` | `CHECK (type NOT IN ('UNRELEASED', 'EXPEDITED', 'PICKING_TAKEN_OVER', 'SHORT_DATED_ACCEPTED') OR (reason IS NOT NULL AND btrim(reason) <> ''))` |
| `ck_outbound_shipment_records_cancellation_request` | `CHECK ((type IN ('CANCELLATION_STARTED', 'CANCELLED', 'CANCELLATION_REJECTED')) = (cancellation_request_id IS NOT NULL))` |
| `fk_outbound_shipment_records_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id) DEFERRABLE INITIALLY DEFERRED` |
| `ux_outbound_shipment_records_once` | `UNIQUE INDEX (shipment_id, type) WHERE type NOT IN ('RELEASED', 'UNRELEASED', 'PICKING_TAKEN_OVER', 'PICK_NOT_FOUND', 'PICK_DAMAGED', 'PICKING_PAUSED', 'PICKING_RESUMED', 'SHORT_DATED_ACCEPTED')`；收回後可以再放行、再收回，貨不夠而退回等待的出貨單也會再放行一次，同一張單也可以換人接手、缺貨與停下、同意照出不只一次，所以這幾種不在內 |

<a id="fulfillment"></a>

## 5 Fulfillment｜取消協調

<a id="cancellation_processes"></a>

### 5-1 訂單取消流程 `cancellation_processes`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `request_id` | 訂單取消請求識別碼，也是流程去重識別碼。 | `UUID` | PK | 否 | `無` | — |
| `order_id` | 訂單識別碼。 | `UUID` | — | 否 | `無` | `ux_cancellation_process_active_order` |
| `requested_at` | 取消請求提出時間，與請求內容一起保持不變。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `reason` | 取消原因，與請求識別碼綁定。 | `VARCHAR(512)` | — | 否 | `無` | — |
| `state` | 取消協調狀態：等待倉內、等待訂單、完成、拒絕或衝突。 | `VARCHAR(32)` | — | 否 | `無` | `ck_cancellation_process_state`<br>`ux_cancellation_process_active_order` |
| `created_at` | 資料建立時間。 | `TIMESTAMPTZ` | — | 否 | `CURRENT_TIMESTAMP` | — |
| `updated_at` | 此筆資料最後更新時間。 | `TIMESTAMPTZ` | — | 否 | `CURRENT_TIMESTAMP` | — |
| `outbound_outcome` | 倉內取消結果：已取消、無出貨單、拒絕或多張出貨單衝突。 | `VARCHAR(32)` | — | 是 | `無` | `ck_cancellation_outbound_outcome` |
| `ordering_outcome` | 訂單取消結果：成功或拒絕；尚未收到結果時為空。 | `VARCHAR(32)` | — | 是 | `無` | `ck_cancellation_ordering_outcome` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_cancellation_process_state` | `CHECK ( state IN ('WAITING_OUTBOUND', 'WAITING_ORDERING', 'COMPLETED', 'REJECTED', 'CONFLICT'))` |
| `ck_cancellation_outbound_outcome` | `CHECK ( outbound_outcome IS NULL OR outbound_outcome IN ('SHIPMENT_CANCELLED', 'NO_SHIPMENT', 'REJECTED', 'MULTIPLE_SHIPMENTS'))` |
| `ck_cancellation_ordering_outcome` | `CHECK ( ordering_outcome IS NULL OR ordering_outcome IN ('SUCCEEDED', 'REJECTED'))` |

<a id="order_cancellation_records"></a>

### 5-2 取消申請紀錄 `order_cancellation_records`

只能新增；`trg_order_cancellation_records_append_only` 會擋下修改與刪除。兩種模式都會寫入。
申請送到其他模組後才被拒絕時，由拒絕的模組記在 [order_records](#order_records) 或
[outbound_shipment_records](#outbound_shipment_records)；這裡的 REJECTED 是還沒送出去就被拒絕的申請。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `order_cancellation_records_pkey` |
| `order_id` | 訂單識別碼。跨模組參照，沒有外鍵。 | `UUID` | — | 否 | `無` | — |
| `cancellation_request_id` | 取消申請識別碼。 | `UUID` | — | 否 | `無` | `uq_order_cancellation_records_request` |
| `type` | 申請取消 REQUESTED、取消申請被拒絕 REJECTED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_order_cancellation_records_type`<br>`ck_order_cancellation_records_reason`<br>`uq_order_cancellation_records_request` |
| `reason` | 申請時填的原因；拒絕的紀錄為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_order_cancellation_records_reason` |
| `recorded_at` | 寫入紀錄的時間，由資料庫填入；各模組的紀錄靠它合併出先後。 | `TIMESTAMPTZ` | — | 否 | `clock_timestamp()` | — |
| `recorded_by` | 申請取消的使用者；拒絕的紀錄為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `order_cancellation_records_pkey` | `PRIMARY KEY (id)` |
| `ck_order_cancellation_records_type` | `CHECK (type IN ('REQUESTED', 'REJECTED'))` |
| `ck_order_cancellation_records_reason` | `CHECK (type <> 'REQUESTED' OR COALESCE(btrim(reason), '') <> '')` |
| `uq_order_cancellation_records_request` | `UNIQUE (cancellation_request_id, type)` |

<a id="messaging"></a>

## 6 Messaging｜事件基礎設施

<a id="event_inbox"></a>

### 6-1 事件接收紀錄 `event_inbox`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `event_id` | 已消費事件的識別碼。 | `UUID` | PK（複合） | 否 | `無` | `event_inbox_pkey` |
| `event_type` | 已消費事件的類型。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `processed_at` | 訂閱者成功提交此事件處理結果的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `subscriber_id` | 事件訂閱者識別碼；與事件識別碼組成去重鍵。 | `VARCHAR(255)` | PK（複合） | 否 | `無` | `event_inbox_pkey` |

| 約束 | 精確定義 |
| --- | --- |
| `event_inbox_pkey` | `PRIMARY KEY (subscriber_id, event_id)` |

<a id="event_outbox"></a>

### 6-2 待發布事件 `event_outbox`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 待發布事件的唯一識別碼，供訂閱者去重。 | `UUID` | PK | 否 | `無` | `event_outbox_pkey` |
| `aggregatetype` | 事件所屬聚合類型，供訊息基礎設施識別。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `aggregateid` | 事件所屬聚合的識別值。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `type` | 對外整合事件的類型。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `route` | 事件發布的路由名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `partition_key` | 訊息分區鍵，使相同業務識別的事件維持分區內順序。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `payload` | 事件內容，以 JSON 格式保存。 | `JSONB` | — | 否 | `無` | — |
| `"timestamp"` | 事件發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `headers` | 序列化的事件標頭，保存追蹤及事件附加資訊。 | `TEXT` | — | 否 | `'{}'::TEXT` | — |

| 約束 | 精確定義 |
| --- | --- |
| `event_outbox_pkey` | `PRIMARY KEY (id)` |

<a id="source-view"></a>

## 7 需求來源 View

<a id="stock_order_movement_sources"></a>

### 7-1 訂單庫存需求檢視 `stock_order_movement_sources`

普通 View，從 Ordering 與作業類型推導資料；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。欄位 Null 說明由來源欄位及 LEFT JOIN 推導，業務約束仍由來源表維護。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| source_id | 來源訂單識別碼 | UUID | orders.id |
| owner_id | 需求所屬貨主 | UUID | orders.owner_id |
| facility_id | 需求指定設施 | UUID | orders.facility_id |
| stock_operation_type_id | 對應的出庫作業類型 | UUID，可 NULL | 設施的 OUTBOUND 作業類型 |
| source_location_id | 預設來源庫位 | UUID，可 NULL | 作業類型的 default_from_location_id |
| destination_location_id | 預設目的庫位 | UUID，可 NULL | 作業類型的 default_to_location_id |
| required_by | 需求最晚出貨時間 | TIMESTAMPTZ | orders.dispatch_by |
| release_priority | 需求出貨優先級 | INTEGER | orders.release_priority |
| enqueued_at | 需求入列時間 | TIMESTAMPTZ | orders.received_at |
| source_line_reference_id | 來源訂單明細識別碼 | UUID | order_lines.id |
| source_line_id | 字串格式的來源明細識別值 | TEXT | order_lines.id::text |
| sku_code | 需求的商品規格代碼 | VARCHAR(64) | order_lines.sku_code |
| quantity | 明細需求數量 | INTEGER | order_lines.quantity |
| min_remaining_days | 出貨時至少還要剩幾天 | INTEGER，可 NULL | order_lines.min_remaining_days |

View 篩選條件、用途與跨表一致性規則見 [資料模型與儲存](03_DATA_MODEL_AND_STORAGE.md)。

<a id="shipment_order_sources"></a>

### 7-2 出貨單的訂單資料檢視 `shipment_order_sources`

普通 View，Outbound 建立出貨單時用它讀訂單上要記下來的資料；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。已取消的訂單也讀得到。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| order_id | 訂單識別碼 | UUID | orders.id |
| external_order_no | 貨主單號 | VARCHAR(128) | orders.external_order_no |
| delivery_method | 怎麼送 | VARCHAR(32) | orders.delivery_method |
| carrier_id | 訂單指定的物流商；不是交給物流商時為空 | UUID，可 NULL | orders.carrier_id |
| ship_to_zone | 收件區域 | VARCHAR(32) | orders.ship_to_zone |
| ship_to_address | 收件地址 | VARCHAR(512) | orders.ship_to_address |

<a id="order_carrier_sources"></a>

### 7-3 訂單可指定的物流商檢視 `order_carrier_sources`

普通 View，Ordering 下單時用它檢查指定的物流商可以使用；只列出沒有停用的物流商，不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。不存在的物流商另有外鍵 `fk_orders_carrier` 保底。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| carrier_id | 新訂單可以指定的物流商識別碼 | UUID | carriers.id |

<a id="packing_carrier_sources"></a>

### 7-4 包裝要遵守的物流商要求檢視 `packing_carrier_sources`

普通 View，Outbound 包裝時用它讀出貨單那家物流商的要求；列出全部物流商，包含已停用的（停用以前收的訂單仍然要包），不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| carrier_id | 物流商識別碼 | UUID | carriers.id |
| weight_required | 每一箱都要填重量 | BOOLEAN | carriers.weight_required |
| shared_tracking_no_allowed | 同一張出貨單的多個箱子可以共用一個物流單號 | BOOLEAN | carriers.shared_tracking_no_allowed |

<a id="putback_location_sources"></a>

### 7-5 放回時可用的儲位檢視 `putback_location_sources`

普通 View，Outbound 放回時用它確認掃到的儲位屬於這座倉庫；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| location_id | 倉庫內的儲位識別碼 | UUID | stock_locations.id（`usage = 'INTERNAL'`） |
| facility_id | 儲位所屬的倉庫 | UUID | stock_locations.facility_id |

<a id="allocatable_stock_quants"></a>

### 7-6 可以配給訂單的庫存檢視 `allocatable_stock_quants`

普通 View，Inventory 配貨、計算可答應的數量與改派時用它；等複查的儲位（[stock_recounts](#stock_recounts)）不在內。過期與否由查詢的人依當天日期判斷。不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| id | 庫存列識別碼 | UUID | stock_quants.id |
| owner_id | 貨主 | UUID | stock_quants.owner_id |
| facility_id | 儲位所屬的倉庫 | UUID | stock_locations.facility_id |
| location_id | 儲位 | UUID | stock_quants.location_id |
| sku_code | 商品規格 | VARCHAR(64) | stock_quants.sku_code |
| in_date | 入庫日 | DATE | stock_quants.in_date |
| expiry_date | 效期 | DATE，可 NULL | stock_quants.expiry_date |
| on_hand_quantity | 現有數量 | INTEGER | stock_quants.on_hand_quantity |
| reserved_quantity | 已指定的數量 | INTEGER | stock_quants.reserved_quantity |

<a id="recount_product_sources"></a>

### 7-7 複查要用的商品設定檢視 `recount_product_sources`

普通 View，Inventory 複查時用它讀商品設定；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| owner_id | 貨主 | UUID | skus.owner_id |
| sku_code | 商品規格 | VARCHAR(64) | skus.sku_code |
| has_expiry_date | 是否有效期 | BOOLEAN | products.has_expiry_date |
| recount_difference_limit | 差幾件以內可以自己確認 | INTEGER，可 NULL | products.recount_difference_limit |

<a id="picked_stock_sources"></a>

### 7-8 已經從儲位拿走的貨檢視 `picked_stock_sources`

普通 View，Inventory 複查時用它扣掉已經揀走、還沒出貨的數量；只列出拿到 1 件以上的揀貨，不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| move_id | 所屬的庫存移動 | UUID | outbound_pick_tasks.move_id |
| location_id | 從哪個儲位拿的 | UUID | outbound_pick_tasks.source_location_id |
| expiry_date | 拿走的效期 | DATE，可 NULL | outbound_pick_tasks.expiry_date |
| picked_quantity | 拿走幾件 | INTEGER | outbound_pick_tasks.picked_quantity |

<a id="outbound_facility_settings"></a>

### 4-13 倉庫的出貨設定 `outbound_facility_settings`

沒有資料列的倉庫使用預設值：要集貨。修改只影響之後放行的出貨單，放行當下的值記在 `outbound_shipments.staging_required`。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `facility_id` | 所屬倉庫，一座倉庫一列。 | `UUID` | PK、FK | 否 | `無` | `outbound_facility_settings_pkey`<br>`fk_outbound_facility_settings_facility` |
| `staging_required` | 包裝完成後要不要先把箱子集中到門口；不要時，包裝完成就直接算已集貨。 | `BOOLEAN` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_facility_settings_pkey` | `PRIMARY KEY (facility_id)` |
| `fk_outbound_facility_settings_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |

<a id="outbound_facility_settings_records"></a>

### 4-14 倉庫出貨設定的異動紀錄 `outbound_facility_settings_records`

只能新增；`trg_outbound_facility_settings_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `outbound_facility_settings_records_pkey` |
| `facility_id` | 所屬倉庫。 | `UUID` | FK | 否 | `無` | `fk_outbound_facility_settings_records_facility` |
| `staging_required_before` | 改前是否要集貨；第一次修改時是預設值。 | `BOOLEAN` | — | 否 | `無` | — |
| `staging_required` | 改後是否要集貨。 | `BOOLEAN` | — | 否 | `無` | — |
| `reason` | 修改原因。 | `VARCHAR(512)` | — | 否 | `無` | `ck_outbound_facility_settings_records_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_facility_settings_records_pkey` | `PRIMARY KEY (id)` |
| `ck_outbound_facility_settings_records_reason` | `CHECK (btrim(reason) <> '')` |
| `fk_outbound_facility_settings_records_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |
| `idx_outbound_facility_settings_records_facility` | `INDEX (facility_id, id)` |

<a id="outbound_dock_doors"></a>

### 4-15 門口 `outbound_dock_doors`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 門口的唯一識別碼。 | `UUID` | PK | 否 | `無` | `outbound_dock_doors_pkey` |
| `facility_id` | 所屬倉庫。 | `UUID` | FK | 否 | `無` | `uq_outbound_dock_doors_facility_code`<br>`fk_outbound_dock_doors_facility` |
| `code` | 門口代碼，也是貼在門口的條碼；同一座倉庫不能重複。 | `VARCHAR(64)` | — | 否 | `無` | `uq_outbound_dock_doors_facility_code` |
| `name` | 門口名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `disabled` | 是否停用；停用後新的班車不能再使用。 | `BOOLEAN` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_dock_doors_pkey` | `PRIMARY KEY (id)` |
| `uq_outbound_dock_doors_facility_code` | `UNIQUE (facility_id, code)` |
| `fk_outbound_dock_doors_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |

<a id="outbound_dock_door_records"></a>

### 4-16 門口異動紀錄 `outbound_dock_door_records`

只能新增；`trg_outbound_dock_door_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `outbound_dock_door_records_pkey` |
| `dock_door_id` | 所屬門口。 | `UUID` | FK | 否 | `無` | `fk_outbound_dock_door_records_dock_door` |
| `code_before` | 改前的代碼；新增時為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_outbound_dock_door_records_before`<br>`ck_outbound_dock_door_records_update_reason` |
| `name_before` | 改前的名稱；新增時為空。 | `VARCHAR(255)` | — | 是 | `無` | `ck_outbound_dock_door_records_before` |
| `disabled_before` | 改前是否停用；新增時為空。 | `BOOLEAN` | — | 是 | `無` | `ck_outbound_dock_door_records_before` |
| `code` | 改後的代碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `name` | 改後的名稱。 | `VARCHAR(255)` | — | 否 | `無` | — |
| `disabled` | 改後是否停用。 | `BOOLEAN` | — | 否 | `無` | — |
| `reason` | 修改原因；新增時為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_dock_door_records_update_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_dock_door_records_pkey` | `PRIMARY KEY (id)` |
| `ck_outbound_dock_door_records_before` | `CHECK ((code_before IS NULL) = (name_before IS NULL) AND (code_before IS NULL) = (disabled_before IS NULL))` |
| `ck_outbound_dock_door_records_update_reason` | `CHECK (code_before IS NULL OR COALESCE(btrim(reason), '') <> '')` |
| `fk_outbound_dock_door_records_dock_door` | `FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)` |
| `idx_outbound_dock_door_records_dock_door` | `INDEX (dock_door_id, id)` |

<a id="outbound_loads"></a>

### 4-17 班車 `outbound_loads`

一次載走的一批出貨單。送法與物流商開了就不改；換門口與改時間留在 `outbound_load_records`。狀態只往前走：`OPEN` 可以加單與上車，`LOADING_CLOSED` 停止加箱等交接，`HANDED_OVER` 已交接；還沒交接的可以改成 `CANCELLED`。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 班車的唯一識別碼，由呼叫端產生；重送不會再開一班。 | `UUID` | PK | 否 | `無` | `outbound_loads_pkey` |
| `facility_id` | 所屬倉庫。 | `UUID` | FK | 否 | `無` | `fk_outbound_loads_facility` |
| `delivery_method` | 怎麼送：物流商 CARRIER、自己的車 OWN_FLEET、貨主自取 OWNER_PICKUP。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_loads_delivery_method`<br>`ck_outbound_loads_delivery_carrier` |
| `carrier_id` | 哪一家物流商；自己的車與貨主自取為空。 | `UUID` | FK | 是 | `無` | `ck_outbound_loads_delivery_carrier`<br>`fk_outbound_loads_carrier` |
| `dock_door_id` | 現在停在哪個門口，箱子要放到這裡。 | `UUID` | FK | 否 | `無` | `fk_outbound_loads_dock_door` |
| `planned_departure_at` | 預計離開的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `opened_at` | 開班車的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `opened_by` | 開班車的人；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |
| `status` | 開放 OPEN、停止加箱 LOADING_CLOSED、已交接 HANDED_OVER、已取消 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_loads_status`<br>`ck_outbound_loads_timestamps`<br>`ck_outbound_loads_receiver` |
| `loading_closed_at` | 停止加箱的時間；還沒停止為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_loads_timestamps` |
| `handed_over_at` | 交接的時間；還沒交接為空。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_loads_timestamps` |
| `receiver_name` | 簽收的司機或取貨人；自己的車與貨主自取交接時一定要有，物流商的車可以為空。 | `VARCHAR(64)` | — | 是 | `無` | `ck_outbound_loads_receiver` |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_loads_delivery_carrier` | `CHECK ((delivery_method = 'CARRIER') = (carrier_id IS NOT NULL))` |
| `ck_outbound_loads_delivery_method` | `CHECK (delivery_method IN ('CARRIER', 'OWN_FLEET', 'OWNER_PICKUP'))` |
| `ck_outbound_loads_status` | `CHECK (status IN ('OPEN', 'LOADING_CLOSED', 'HANDED_OVER', 'CANCELLED'))` |
| `ck_outbound_loads_timestamps` | `CHECK ((status = 'OPEN' AND loading_closed_at IS NULL AND handed_over_at IS NULL) OR (status = 'LOADING_CLOSED' AND loading_closed_at IS NOT NULL AND handed_over_at IS NULL) OR (status = 'HANDED_OVER' AND loading_closed_at IS NOT NULL AND handed_over_at IS NOT NULL) OR (status = 'CANCELLED' AND handed_over_at IS NULL))` |
| `ck_outbound_loads_receiver` | `CHECK (CASE WHEN status = 'HANDED_OVER' THEN delivery_method = 'CARRIER' OR COALESCE(btrim(receiver_name), '') <> '' ELSE receiver_name IS NULL END)` |
| `outbound_loads_pkey` | `PRIMARY KEY (id)` |
| `fk_outbound_loads_facility` | `FOREIGN KEY (facility_id) REFERENCES facilities(id)` |
| `fk_outbound_loads_carrier` | `FOREIGN KEY (carrier_id) REFERENCES carriers(id)` |
| `fk_outbound_loads_dock_door` | `FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)` |
| `idx_outbound_loads_facility` | `INDEX (facility_id, planned_departure_at, id) WHERE status IN ('OPEN', 'LOADING_CLOSED')` |

<a id="outbound_load_shipments"></a>

### 4-18 班車上的出貨單 `outbound_load_shipments`

只存目前的安排；加入與移出的經過在 `outbound_load_records`。以出貨單為主鍵，所以一張單同時只在一班車上。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `shipment_id` | 出貨單識別碼。 | `UUID` | PK、FK | 否 | `無` | `outbound_load_shipments_pkey`<br>`fk_outbound_load_shipments_shipment` |
| `load_id` | 排在哪一班車。 | `UUID` | FK | 否 | `無` | `fk_outbound_load_shipments_load` |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_load_shipments_pkey` | `PRIMARY KEY (shipment_id)` |
| `fk_outbound_load_shipments_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |
| `fk_outbound_load_shipments_load` | `FOREIGN KEY (load_id) REFERENCES outbound_loads(id)` |
| `idx_outbound_load_shipments_load` | `INDEX (load_id, shipment_id)` |

<a id="outbound_load_records"></a>

### 4-19 班車的紀錄 `outbound_load_records`

只能新增；`trg_outbound_load_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `outbound_load_records_pkey` |
| `load_id` | 所屬班車。 | `UUID` | FK | 否 | `無` | `fk_outbound_load_records_load` |
| `type` | 開班車 OPENED、換門口或改時間 CHANGED、加入出貨單 SHIPMENT_ADDED、移出出貨單 SHIPMENT_REMOVED、停止加箱 LOADING_CLOSED、確認交接 HANDED_OVER、取消班車 CANCELLED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_load_records_type`<br>`ck_outbound_load_records_before`<br>`ck_outbound_load_records_reason`<br>`ck_outbound_load_records_shipment` |
| `dock_door_id_before` | 改前的門口；只有 CHANGED 會有。 | `UUID` | FK | 是 | `無` | `ck_outbound_load_records_before`<br>`fk_outbound_load_records_dock_door_before` |
| `planned_departure_at_before` | 改前的預計離開時間；只有 CHANGED 會有。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_outbound_load_records_before` |
| `dock_door_id` | 這一筆發生之後的門口。 | `UUID` | FK | 否 | `無` | `fk_outbound_load_records_dock_door` |
| `planned_departure_at` | 這一筆發生之後的預計離開時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `shipment_id` | 加入或移出的出貨單；其他動作為空。 | `UUID` | FK | 是 | `無` | `ck_outbound_load_records_shipment`<br>`fk_outbound_load_records_shipment` |
| `reason` | 換門口、改時間、移出與取消的原因；其他動作為空。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_load_records_reason` |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `ck_outbound_load_records_before` | `CHECK ((type = 'CHANGED') = (dock_door_id_before IS NOT NULL) AND (type = 'CHANGED') = (planned_departure_at_before IS NOT NULL))` |
| `ck_outbound_load_records_reason` | `CHECK (type NOT IN ('CHANGED', 'SHIPMENT_REMOVED', 'CANCELLED') OR COALESCE(btrim(reason), '') <> '')` |
| `ck_outbound_load_records_shipment` | `CHECK ((type IN ('SHIPMENT_ADDED', 'SHIPMENT_REMOVED')) = (shipment_id IS NOT NULL))` |
| `ck_outbound_load_records_type` | `CHECK (type IN ('OPENED', 'CHANGED', 'SHIPMENT_ADDED', 'SHIPMENT_REMOVED', 'LOADING_CLOSED', 'HANDED_OVER', 'CANCELLED'))` |
| `outbound_load_records_pkey` | `PRIMARY KEY (id)` |
| `fk_outbound_load_records_load` | `FOREIGN KEY (load_id) REFERENCES outbound_loads(id)` |
| `fk_outbound_load_records_dock_door` | `FOREIGN KEY (dock_door_id) REFERENCES outbound_dock_doors(id)` |
| `fk_outbound_load_records_dock_door_before` | `FOREIGN KEY (dock_door_id_before) REFERENCES outbound_dock_doors(id)` |
| `fk_outbound_load_records_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |
| `idx_outbound_load_records_load` | `INDEX (load_id, id)` |

<a id="outbound_putback_works"></a>

### 4-20 放回工作 `outbound_putback_works`

訂單取消時已經拿了貨的出貨單，一張單一筆；一件都還沒拿的單直接取消，不會有。狀態只往前走：`FINDING` 等人找到貨，`PUTTING_BACK` 等人放回儲位，`COMPLETED` 處理完。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 放回工作識別碼。 | `UUID` | PK | 否 | `無` | `outbound_putback_works_pkey` |
| `shipment_id` | 被取消的出貨單。 | `UUID` | FK | 否 | `無` | `uq_outbound_putback_works_shipment`<br>`fk_outbound_putback_works_shipment` |
| `status` | 找貨中 FINDING、放回中 PUTTING_BACK、處理完 COMPLETED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_putback_works_status` |
| `created_at` | 建立時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_putback_works_pkey` | `PRIMARY KEY (id)` |
| `uq_outbound_putback_works_shipment` | `UNIQUE (shipment_id)` |
| `ck_outbound_putback_works_status` | `CHECK (status IN ('FINDING', 'PUTTING_BACK', 'COMPLETED'))` |
| `fk_outbound_putback_works_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |
| `idx_outbound_putback_works_unfinished` | `INDEX (created_at, id) WHERE status <> 'COMPLETED'` |

<a id="outbound_putback_lines"></a>

### 4-21 要放回的貨 `outbound_putback_lines`

一筆揀貨任務一行。找到的比揀走的少、或有貨放不回去時，差額交給庫存複查。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `pick_task_id` | 揀走這些貨的揀貨任務。 | `UUID` | PK | 否 | `無` | `outbound_putback_lines_pkey` |
| `work_id` | 所屬的放回工作。 | `UUID` | FK | 否 | `無` | `fk_outbound_putback_lines_work` |
| `sku_code` | 商品規格編碼。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `source_location_id` | 原本拿貨的儲位。跨模組參照，沒有外鍵。 | `UUID` | — | 否 | `無` | — |
| `expiry_date` | 效期；沒有效期的商品為空。 | `DATE` | — | 是 | `無` | — |
| `picked_quantity` | 揀走的數量。 | `INTEGER` | — | 否 | `無` | `ck_outbound_putback_lines_quantities` |
| `found_quantity` | 找到的數量；還沒回報為空。 | `INTEGER` | — | 是 | `無` | `ck_outbound_putback_lines_quantities` |
| `put_back_quantity` | 已放回儲位的數量。 | `INTEGER` | — | 否 | `0` | `ck_outbound_putback_lines_quantities` |
| `unreturned_quantity` | 找到了但放不回去的數量，例如壞了。 | `INTEGER` | — | 否 | `0` | `ck_outbound_putback_lines_quantities` |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_putback_lines_pkey` | `PRIMARY KEY (pick_task_id)` |
| `ck_outbound_putback_lines_quantities` | `CHECK (picked_quantity > 0 AND (found_quantity IS NULL OR found_quantity BETWEEN 0 AND picked_quantity) AND put_back_quantity >= 0 AND unreturned_quantity >= 0 AND put_back_quantity + unreturned_quantity <= COALESCE(found_quantity, 0))` |
| `fk_outbound_putback_lines_work` | `FOREIGN KEY (work_id) REFERENCES outbound_putback_works(id)` |
| `idx_outbound_putback_lines_work` | `INDEX (work_id)` |

<a id="outbound_putback_records"></a>

### 4-22 放回的紀錄 `outbound_putback_records`

只能新增；`trg_outbound_putback_records_append_only` 會擋下修改與刪除。找到幾件、放回哪裡幾件、幾件放不回去，各記一筆。放回與放不回去的編號由畫面產生，重送時認得出是同一筆。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 這一筆動作的識別碼。 | `UUID` | PK | 否 | `無` | `outbound_putback_records_pkey` |
| `pick_task_id` | 哪一筆貨。 | `UUID` | FK | 否 | `無` | `fk_outbound_putback_records_line` |
| `type` | 找到 FOUND、放回儲位 PUT_BACK、放不回去 UNRETURNED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_outbound_putback_records_type` |
| `quantity` | 數量；只有「找到」可以是 0。 | `INTEGER` | — | 否 | `無` | `ck_outbound_putback_records_quantity` |
| `location_id` | 放回哪個儲位；其他動作為空。跨模組參照，沒有外鍵。 | `UUID` | — | 是 | `無` | `ck_outbound_putback_records_location` |
| `reason` | 找到的比較少或放不回去的原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_outbound_putback_records_reason` |
| `unscannable_reason` | 商品掃不了、改用手動確認的原因。 | `VARCHAR(512)` | — | 是 | `無` | — |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；系統模擬或沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_putback_records_pkey` | `PRIMARY KEY (id)` |
| `ck_outbound_putback_records_type` | `CHECK (type IN ('FOUND', 'PUT_BACK', 'UNRETURNED'))` |
| `ck_outbound_putback_records_quantity` | `CHECK (quantity > 0 OR (type = 'FOUND' AND quantity = 0))` |
| `ck_outbound_putback_records_location` | `CHECK ((type = 'PUT_BACK') = (location_id IS NOT NULL))` |
| `ck_outbound_putback_records_reason` | `CHECK (type <> 'UNRETURNED' OR COALESCE(btrim(reason), '') <> '')` |
| `fk_outbound_putback_records_line` | `FOREIGN KEY (pick_task_id) REFERENCES outbound_putback_lines(pick_task_id)` |
| `idx_outbound_putback_records_line` | `INDEX (pick_task_id, recorded_at)` |

<a id="outbound_short_dated_acceptances"></a>

### 4-23 貨主同意照出的貨 `outbound_short_dated_acceptances`

只能新增；`trg_outbound_short_dated_acceptances_append_only` 會擋下修改與刪除。揀好以後才變得不夠新鮮的貨，貨主同意後，這張單的這一批到過期以前都可以出。原因記在同一次的 [出貨單操作紀錄](#outbound_shipment_records)。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `shipment_id` | 出貨單識別碼。 | `UUID` | PK、FK | 否 | `無` | `outbound_short_dated_acceptances_pkey`<br>`fk_outbound_short_dated_acceptances_shipment` |
| `sku_code` | 貨主範圍內的商品規格代碼。 | `VARCHAR(64)` | PK | 否 | `無` | `outbound_short_dated_acceptances_pkey` |
| `expiry_date` | 同意照出的那一批的效期。 | `DATE` | PK | 否 | `無` | `outbound_short_dated_acceptances_pkey`<br>`ck_outbound_short_dated_acceptances_expiry` |
| `quantity` | 同意時這一批揀了幾件。 | `INTEGER` | — | 否 | `無` | `ck_outbound_short_dated_acceptances_quantity` |
| `required_expiry_date` | 同意那天出貨的話，效期原本至少要到哪一天。 | `DATE` | — | 否 | `無` | `ck_outbound_short_dated_acceptances_expiry` |
| `accepted_at` | 同意的時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `accepted_by` | 同意的貨主人員；沒有登入功能的部署為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `outbound_short_dated_acceptances_pkey` | `PRIMARY KEY (shipment_id, sku_code, expiry_date)` |
| `ck_outbound_short_dated_acceptances_expiry` | `CHECK (expiry_date < required_expiry_date)` |
| `ck_outbound_short_dated_acceptances_quantity` | `CHECK (quantity > 0)` |
| `fk_outbound_short_dated_acceptances_shipment` | `FOREIGN KEY (shipment_id) REFERENCES outbound_shipments(id)` |

<a id="order_product_sources"></a>

### 7-9 收單時要固定的商品設定檢視 `order_product_sources`

普通 View，Ordering 收單時用它把商品的「出貨時至少剩幾天」固定到訂單明細上；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| sku_id | 商品規格識別碼 | UUID | skus.id |
| owner_id | 貨主識別碼 | UUID | skus.owner_id |
| sku_code | 貨主範圍內的商品規格代碼 | VARCHAR(64) | skus.sku_code |
| has_expiry_date | 是否有效期 | BOOLEAN | products.has_expiry_date |
| min_remaining_days | 出貨時至少還要剩幾天 | INTEGER | products.min_remaining_days |

<a id="shipment_order_line_sources"></a>

### 7-10 出貨明細的訂單要求檢視 `shipment_order_line_sources`

普通 View，Outbound 建立出貨單時用它把每一行「出貨時至少剩幾天」記到出貨明細上；不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| order_line_id | 訂單明細識別碼 | UUID | order_lines.id |
| order_id | 訂單識別碼 | UUID | order_lines.order_id |
| min_remaining_days | 出貨時至少還要剩幾天；沒有效期的商品為空 | INTEGER，可 NULL | order_lines.min_remaining_days |

<a id="short_dated_product_sources"></a>

### 7-11 快到期清單要用的商品設定檢視 `short_dated_product_sources`

普通 View，Inventory 列出快到期的貨時用它讀商品設定；只列出有效期的商品，不儲存獨立資料列，沒有自帶 PK、FK、DEFAULT 或索引。

| View 欄位 | 中文說明 | PostgreSQL 型別 | 資料來源 |
| --- | --- | --- | --- |
| owner_id | 貨主識別碼 | UUID | skus.owner_id |
| sku_code | 貨主範圍內的商品規格代碼 | VARCHAR(64) | skus.sku_code |
| min_remaining_days | 出貨時至少還要剩幾天 | INTEGER | products.min_remaining_days |

<a id="inbound"></a>

## 8 Inbound｜入庫

<a id="inbound_orders"></a>

### 8-1 入庫單 `inbound_orders`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 唯一識別碼。 | `UUID` | PK | 否 | `無` | `inbound_orders_pkey`<br>`uq_inbound_orders_id_owner` |
| `owner_id` | 貨主識別碼。 | `UUID` | FK | 否 | `無` | `uq_inbound_orders_id_owner`<br>`fk_inbound_orders_owner_facility` |
| `facility_id` | 設施識別碼。 | `UUID` | FK | 否 | `無` | `fk_inbound_orders_owner_facility` |
| `status` | 由已發生的事實推算後寫入，只供清單篩選與計數。 | `VARCHAR(32)` | — | 否 | `無` | `ck_inbound_orders_status` |
| `external_order_no` | 貨主單號，可以重複。 | `VARCHAR(128)` | — | 否 | `無` | — |
| `expected_arrival_date` | 預定到倉日。 | `DATE` | — | 否 | `無` | — |
| `note` | 備註。 | `VARCHAR(1000)` | — | 是 | `無` | — |
| `created_at` | 建立時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `created_by` | 建立的使用者。 | `UUID` | — | 是 | `無` | — |
| `cancelled_at` | 取消時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_inbound_orders_cancellation` |
| `cancelled_by` | 取消的使用者。 | `UUID` | — | 是 | `無` | — |
| `cancellation_reason` | 取消原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_inbound_orders_cancellation` |
| `receiving_closed_at` | 決定不再等下一車的時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_inbound_orders_receiving_closure` |
| `receiving_closed_by` | 決定不再等下一車的使用者。 | `UUID` | — | 是 | `無` | — |
| `receiving_closure_type` | 不再等下一車的原因類別。 | `VARCHAR(32)` | — | 是 | `無` | `ck_inbound_orders_receiving_closure`<br>`ck_inbound_orders_receiving_closure_type`<br>`ck_inbound_orders_receiving_closure_reason` |
| `receiving_closure_reason` | 結案原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_inbound_orders_receiving_closure_reason` |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_orders_pkey` | `PRIMARY KEY (id)` |
| `uq_inbound_orders_id_owner` | `UNIQUE (id, owner_id)` |
| `ck_inbound_orders_cancellation` | `CHECK ((cancelled_at IS NULL) = (cancellation_reason IS NULL))` |
| `ck_inbound_orders_receiving_closure` | `CHECK ( (receiving_closed_at IS NULL) = (receiving_closure_type IS NULL))` |
| `ck_inbound_orders_receiving_closure_type` | `CHECK ( receiving_closure_type IN ('ALL_RECEIVED', 'CONFIRMED_NO_MORE', 'CLOSED_WITH_REASON'))` |
| `ck_inbound_orders_receiving_closure_reason` | `CHECK ( (receiving_closure_type IS NOT DISTINCT FROM 'CLOSED_WITH_REASON') = (receiving_closure_reason IS NOT NULL))` |
| `ck_inbound_orders_status` | `CHECK (status IN ('AWAITING_ARRIVAL', 'RECEIVING', 'PARTIALLY_ARRIVED', 'COMPLETED', 'CLOSED_WITHOUT_STOCK', 'CANCELLED'))` |
| `fk_inbound_orders_owner_facility` | `FOREIGN KEY (owner_id, facility_id) REFERENCES owner_facilities(owner_id, facility_id)` |

<a id="inbound_order_lines"></a>

### 8-2 預告明細 `inbound_order_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `inbound_order_id` | 所屬入庫單。 | `UUID` | PK、FK | 否 | `無` | `inbound_order_lines_pkey`<br>`uq_inbound_order_lines_sku`<br>`fk_inbound_order_lines_order` |
| `line_no` | 行號，從 1 開始。 | `INTEGER` | PK | 否 | `無` | `inbound_order_lines_pkey` |
| `owner_id` | 貨主識別碼。 | `UUID` | FK | 否 | `無` | `fk_inbound_order_lines_order`<br>`fk_inbound_order_lines_sku` |
| `sku_code` | 商品規格代碼。 | `VARCHAR(64)` | FK | 否 | `無` | `uq_inbound_order_lines_sku`<br>`fk_inbound_order_lines_sku` |
| `expected_quantity` | 預告數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_order_lines_quantity` |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_order_lines_pkey` | `PRIMARY KEY (inbound_order_id, line_no)` |
| `uq_inbound_order_lines_sku` | `UNIQUE (inbound_order_id, sku_code)` |
| `ck_inbound_order_lines_quantity` | `CHECK (expected_quantity > 0)` |
| `fk_inbound_order_lines_order` | `FOREIGN KEY (inbound_order_id, owner_id) REFERENCES inbound_orders(id, owner_id)` |
| `fk_inbound_order_lines_sku` | `FOREIGN KEY (owner_id, sku_code) REFERENCES skus(owner_id, sku_code)` |

<a id="inbound_arrivals"></a>

### 8-3 到倉紀錄 `inbound_arrivals`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 唯一識別碼。 | `UUID` | PK | 否 | `無` | `inbound_arrivals_pkey` |
| `inbound_order_id` | 所屬入庫單。 | `UUID` | FK | 否 | `無` | `uq_inbound_arrivals_sequence`<br>`fk_inbound_arrivals_order` |
| `sequence` | 第幾車，從 1 開始。 | `INTEGER` | — | 否 | `無` | `uq_inbound_arrivals_sequence` |
| `status` | 由已發生的事實推算後寫入，只供清單篩選與計數。 | `VARCHAR(32)` | — | 否 | `無` | `ck_inbound_arrivals_status` |
| `arrived_at` | 到倉時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `arrived_by` | 確認到倉的使用者。 | `UUID` | — | 是 | `無` | — |
| `withdrawn_at` | 撤回時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_inbound_arrivals_withdrawn_or_inspected` |
| `withdrawn_by` | 撤回的使用者。 | `UUID` | — | 是 | `無` | — |
| `inspected_at` | 完成驗收時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_inbound_arrivals_withdrawn_or_inspected` |
| `inspected_by` | 完成驗收的使用者。 | `UUID` | — | 是 | `無` | — |
| `putaway_closed_at` | 提前結束時間。 | `TIMESTAMPTZ` | — | 是 | `無` | `ck_inbound_arrivals_putaway_closure` |
| `putaway_closed_by` | 提前結束的使用者。 | `UUID` | — | 是 | `無` | — |
| `putaway_closure_reason` | 提前結束原因。 | `VARCHAR(512)` | — | 是 | `無` | `ck_inbound_arrivals_putaway_closure` |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_arrivals_pkey` | `PRIMARY KEY (id)` |
| `uq_inbound_arrivals_sequence` | `UNIQUE (inbound_order_id, sequence)` |
| `ck_inbound_arrivals_withdrawn_or_inspected` | `CHECK (withdrawn_at IS NULL OR inspected_at IS NULL)` |
| `ck_inbound_arrivals_putaway_closure` | `CHECK ( (putaway_closed_at IS NULL) = (putaway_closure_reason IS NULL))` |
| `ck_inbound_arrivals_status` | `CHECK (status IN ('AWAITING_INSPECTION', 'AWAITING_PUTAWAY', 'PUTTING_AWAY', 'STOCK_UPDATING', 'STOCKED', 'CLOSED_WITHOUT_STOCK', 'WITHDRAWN'))` |
| `fk_inbound_arrivals_order` | `FOREIGN KEY (inbound_order_id) REFERENCES inbound_orders(id)` |

<a id="inbound_arrival_lines"></a>

### 8-4 到倉商品明細 `inbound_arrival_lines`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `arrival_id` | 所屬到倉紀錄。 | `UUID` | PK、FK | 否 | `無` | `inbound_arrival_lines_pkey`<br>`uq_inbound_arrival_lines_sku`<br>`fk_inbound_arrival_lines_arrival` |
| `line_no` | 行號，從 1 開始。 | `INTEGER` | PK | 否 | `無` | `inbound_arrival_lines_pkey` |
| `sku_code` | 商品規格代碼。 | `VARCHAR(64)` | — | 否 | `無` | `uq_inbound_arrival_lines_sku` |
| `accepted_quantity` | 良品數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_arrival_lines_quantities` |
| `damaged_quantity` | 不良數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_arrival_lines_quantities` |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_arrival_lines_pkey` | `PRIMARY KEY (arrival_id, line_no)` |
| `uq_inbound_arrival_lines_sku` | `UNIQUE (arrival_id, sku_code)` |
| `ck_inbound_arrival_lines_quantities` | `CHECK (accepted_quantity >= 0 AND damaged_quantity >= 0)` |
| `fk_inbound_arrival_lines_arrival` | `FOREIGN KEY (arrival_id) REFERENCES inbound_arrivals(id)` |

<a id="inbound_putaways"></a>

### 8-5 上架紀錄 `inbound_putaways`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 唯一識別碼；同時是 `inventory` 的 `receipt_id`。 | `UUID` | PK | 否 | `無` | `inbound_putaways_pkey` |
| `arrival_id` | 所屬到倉紀錄。 | `UUID` | FK | 否 | `無` | `fk_inbound_putaways_arrival_line` |
| `sku_code` | 商品規格代碼。 | `VARCHAR(64)` | FK | 否 | `無` | `fk_inbound_putaways_arrival_line` |
| `facility_id` | 設施識別碼。 | `UUID` | FK | 否 | `無` | `fk_inbound_putaways_location` |
| `location_id` | 上架儲位。 | `UUID` | FK | 否 | `無` | `fk_inbound_putaways_location` |
| `in_date` | 入庫日。 | `DATE` | — | 否 | `無` | — |
| `expiry_date` | 效期。沒有效期的商品為空。 | `DATE` | — | 是 | `無` | — |
| `quantity` | 本次上架數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_putaways_quantity` |
| `status` | 庫存更新中 STOCK_UPDATING、需要處理 NEEDS_ATTENTION 或已加進庫存 STOCKED。 | `VARCHAR(32)` | — | 否 | `無` | `ck_inbound_putaways_status` |
| `put_away_at` | 上架時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `put_away_by` | 上架的使用者。 | `UUID` | — | 是 | `無` | — |
| `stock_update_started_at` | 從何時開始等待庫存增加；重試時重新起算。 | `TIMESTAMPTZ` | — | 否 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_putaways_pkey` | `PRIMARY KEY (id)` |
| `ck_inbound_putaways_quantity` | `CHECK (quantity > 0)` |
| `ck_inbound_putaways_status` | `CHECK (status IN ('STOCK_UPDATING', 'NEEDS_ATTENTION', 'STOCKED'))` |
| `fk_inbound_putaways_arrival_line` | `FOREIGN KEY (arrival_id, sku_code) REFERENCES inbound_arrival_lines(arrival_id, sku_code)` |
| `fk_inbound_putaways_location` | `FOREIGN KEY (location_id, facility_id) REFERENCES stock_locations(id, facility_id)` |

<a id="inbound_quantity_adjustments"></a>

### 8-6 良品數量調整 `inbound_quantity_adjustments`

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 唯一識別碼。 | `UUID` | PK | 否 | `無` | `inbound_quantity_adjustments_pkey` |
| `arrival_id` | 所屬到倉紀錄。 | `UUID` | FK | 否 | `無` | `fk_inbound_quantity_adjustments_arrival_line` |
| `sku_code` | 商品規格代碼。 | `VARCHAR(64)` | FK | 否 | `無` | `fk_inbound_quantity_adjustments_arrival_line` |
| `quantity_before` | 調整前的良品數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_quantity_adjustments_change` |
| `quantity_after` | 調整後的良品數量。 | `INTEGER` | — | 否 | `無` | `ck_inbound_quantity_adjustments_change` |
| `reason` | 調整原因。 | `VARCHAR(512)` | — | 否 | `無` | — |
| `adjusted_at` | 調整時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `adjusted_by` | 調整的使用者。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_quantity_adjustments_pkey` | `PRIMARY KEY (id)` |
| `ck_inbound_quantity_adjustments_change` | `CHECK ( quantity_before >= 0 AND quantity_after >= 0 AND quantity_before <> quantity_after)` |
| `fk_inbound_quantity_adjustments_arrival_line` | `FOREIGN KEY (arrival_id, sku_code) REFERENCES inbound_arrival_lines(arrival_id, sku_code)` |

<a id="inbound_order_records"></a>

### 8-7 入庫單操作紀錄 `inbound_order_records`

只能新增；`trg_inbound_order_records_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，同一時間的多筆仍分得出先後。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `inbound_order_records_pkey` |
| `inbound_order_id` | 所屬入庫單。 | `UUID` | FK | 否 | `無` | `fk_inbound_order_records_order` |
| `type` | 動作種類，例如 INSPECTED、REINSPECTED。 | `VARCHAR(64)` | — | 否 | `無` | — |
| `arrival_id` | 與某一車有關時的到倉紀錄。 | `UUID` | FK | 是 | `無` | `fk_inbound_order_records_arrival` |
| `putaway_id` | 與某一次上架有關時的上架紀錄。 | `UUID` | FK | 是 | `無` | `fk_inbound_order_records_putaway` |
| `reason` | 必須說明原因的動作才有。 | `VARCHAR(512)` | — | 是 | `無` | — |
| `recorded_at` | 發生時間。 | `TIMESTAMPTZ` | — | 否 | `無` | — |
| `recorded_by` | 操作的使用者；系統動作為空。 | `UUID` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_order_records_pkey` | `PRIMARY KEY (id)` |
| `fk_inbound_order_records_order` | `FOREIGN KEY (inbound_order_id) REFERENCES inbound_orders(id)` |
| `fk_inbound_order_records_arrival` | `FOREIGN KEY (arrival_id) REFERENCES inbound_arrivals(id)` |
| `fk_inbound_order_records_putaway` | `FOREIGN KEY (putaway_id) REFERENCES inbound_putaways(id)` |

<a id="inbound_order_record_changes"></a>

### 8-8 操作紀錄的改前與改後 `inbound_order_record_changes`

只能新增；`trg_inbound_order_record_changes_append_only` 會擋下修改與刪除。

| 欄位 | 中文說明 | PostgreSQL 型別 | PK／FK | 允許 NULL | DEFAULT | Unique／Check／FK 約束 |
| --- | --- | --- | --- | --- | --- | --- |
| `id` | 遞增編號，也是顯示順序。 | `BIGINT` | PK | 否 | `GENERATED ALWAYS AS IDENTITY` | `inbound_order_record_changes_pkey` |
| `record_id` | 所屬操作紀錄。 | `BIGINT` | FK | 否 | `無` | `fk_inbound_order_record_changes_record` |
| `field` | 改變的內容：備註 NOTE、良品 ACCEPTED_QUANTITY、不良 DAMAGED_QUANTITY、是否還等下一車 RECEIVING_CLOSURE。 | `VARCHAR(32)` | — | 否 | `無` | — |
| `sku_code` | 只有商品數量才有。 | `VARCHAR(64)` | — | 是 | `無` | — |
| `value_before` | 改前；空值代表原本沒有內容。 | `VARCHAR(1000)` | — | 是 | `無` | — |
| `value_after` | 改後；空值代表改成沒有內容。 | `VARCHAR(1000)` | — | 是 | `無` | — |

| 約束 | 精確定義 |
| --- | --- |
| `inbound_order_record_changes_pkey` | `PRIMARY KEY (id)` |
| `fk_inbound_order_record_changes_record` | `FOREIGN KEY (record_id) REFERENCES inbound_order_records(id)` |
