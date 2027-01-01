# Context Map

更新日期：2026-12-26

## Current bounded contexts

| Context | 擁有的事實 | 主要實作 |
| --- | --- | --- |
| Ordering | `Order`、`OrderLine` 與 order lifecycle | `backend/ordering` |
| Inventory | stock operation／move、allocation、reservation、quant 與 location | `backend/inventory` |
| Inbound | 入庫單與每一車的到倉、驗收、上架進度 | `backend/inbound` |
| Outbound | Shipment、Wave、Picking、Packing 與 Loading | `backend/outbound` |
| Logistics Data | Owner、Product、SKU 與 Facility reference data | `backend/logistics-data-context` |
| Fulfillment Coordination | 跨 context 履約查詢、Events cancellation process 與 Temporal workflow coordination | `backend/fulfillment`、`backend/orchestration-temporal-*` |

`integration-contracts`、`archone-framework` 與 `deployments:monolith` 分別是 published contracts、技術能力與部署
組裝，不是 bounded context。同一 process 部署也不表示 context 可以繞過 application boundary 共用 domain model。

Inventory 與 Outbound 內的 package 是內部 domain module；package 分割本身不構成新的 bounded context。

## Current relationships

```mermaid
flowchart LR
    LD[Logistics Data]
    O[Ordering]
    I[Inventory]
    W[Outbound]
    F[Fulfillment Coordination]

    LD -. reference identities .-> O
    LD -. reference identities .-> I
    LD -. reference identities .-> W
    O -- order facts --> I
    I -- allocation facts --> O
    I -- allocation facts --> W
    W -- handover facts --> I
    I -- movement completion facts --> O
    F -- cancellation commands --> W
    W -- cancellation outcomes --> F
    F -- cancellation commands --> O
    O -- cancellation outcomes --> F
    F -. queries / Temporal activities .-> O
    F -. queries / Temporal activities .-> I
    F -. queries / Temporal activities .-> W
```

| Upstream → Downstream | 合作方式 | 邊界語意 |
| --- | --- | --- |
| Ordering → Inventory | Published Language | 已受理 Order 成為 source-neutral movement intent |
| Inventory → Ordering | Published Language | committed allocation 與 completed outbound movement |
| Inventory → Outbound | Customer–Supplier | committed assignment snapshot 成為 Shipment input；每一筆帶上要拿的效期 |
| Ordering → Outbound | 唯讀來源 View | 出貨單建立時從 `shipment_order_sources` 與 `shipment_order_line_sources` 讀一次貨主單號、怎麼送、物流商、收件資料與每一行出貨時至少剩幾天並記下，之後不再向 Ordering 查 |
| Logistics Data → Ordering | 唯讀來源 View | 收單時從 `order_carrier_sources` 確認訂單指定的物流商存在而且沒有停用 |
| Logistics Data → Ordering | 唯讀來源 View | 收單時從 `order_product_sources` 取得商品有沒有效期、出貨時至少剩幾天，固定在訂單明細上 |
| Logistics Data → Outbound | 唯讀來源 View | 包裝時從 `packing_carrier_sources` 讀出貨單那家物流商的要求：每一箱要不要填重量、同一張出貨單的箱子能不能共用物流單號 |
| Logistics Data → Inventory | 唯讀來源 View | 列出快到期的貨時，從 `short_dated_product_sources` 讀商品設定的出貨時至少剩幾天 |
| Outbound → Inventory | Published Language | handover 使 Inventory 可以完成 outbound movement |
| Fulfillment → Outbound／Ordering | Process Manager | Events commands 或 Temporal Activities；兩種 driver 委派相同 use cases |
| Outbound／Ordering → Fulfillment | Process feedback | outcome events 或 Temporal Signals；Fulfillment 只擁有協調狀態 |
| Logistics Data → consumers | Reference data | 共享 identity／read model，不共享 persistence ownership |

## Context ownership

### Ordering

管理 Order identity 與生命週期，記錄 allocation、fulfillment、cancellation 對 Order 的結果。它不計算 ATP、
不擁有批次承諾，也不解讀 Outbound 內部進度。

### Inventory

把來源需求轉成 movement intent，規劃並原子提交庫存承諾，維持位置數量與 movement lifecycle。它不擁有 Order、
Shipment 或商品主檔生命週期。詳細規則見 [Inventory 架構](../architecture/inventory.md)。

### Inbound

記錄入庫單與每一車的到倉、驗收、上架進度，不擁有庫存數量。已提供 API，但上架後還沒有通知 Inventory；
後續見[入庫設計](../architecture/inbound.md)。

### Outbound

把已承諾需求轉成可執行的倉內工作，直到 handover：outbound 管貨，fulfillment 管單。它不決定 Order 是否 fulfilled，
也不擁有 `StockQuant`。

### Fulfillment Coordination

現行能力是跨 context 查詢、取消 process manager 與 Temporal workflow。它不複製 Order、StockOperation、Shipment
狀態；workflow phase 只是 checkpoint。目標演進見[策略](strategy.md)與
[Fulfillment orchestration](../architecture/fulfillment-orchestration.md)。

## Target additions

下表的狀態描述 capability 成熟度，不等同於 package 或畫面是否已存在。`Partial` 代表已有可重用的現行能力，
但尚未擁有 Target 所列的完整語言與責任。

| Target capability | 狀態 | 預定 ownership | 升格／實作觸發條件 |
| --- | --- | --- | --- |
| Partner Integration／ACL | `Not started` | 獨立 boundary；將 Owner-specific API／EDI／file 與 identity 正規化成 submission command | 第一個需要獨立 protocol、credential、deduplication、ACK 或重送政策的 partner |
| Operational Service Policy | `Not started` | 落點仍為 [OPEN-002](decisions.md#open尚待決定) | 開始實作版本化 Owner service profile、硬條件與 effective dating |
| Order Fulfillment Operations | `Partial` | 由現行 Fulfillment Coordination 演進 | 實作 `OrderSubmission`、review、`FulfillmentCase`、SLA 或跨 context exception lifecycle |
| Control Tower | `Not started` | 初期為 read-only projection／工作入口 | 需要跨 context timeline、告警與人工工作清單；若開始擁有工作狀態，重開 OPEN-003 |
| 3PL Billing | `Not started` | 獨立 bounded context；ERP 保留開票與總帳 | 第一個 billable activity／rate card 方案進入實作 |
| Returns | `Not started` | 先為獨立 capability，必要時升格 bounded context | RMA、退款、換貨、整新、disposition 或逆向 SLA 形成獨立語言 |
| Inbound | `Partial` | 已有規則、資料表與 API；上架後由 Inventory 增加庫存，不擁有庫存數量；還沒有畫面 | 進行中，見[入庫設計](../architecture/inbound.md) |
| Outbound | `Partial` | 擁有 Shipment、Wave、Picking、Packing 與 Loading；從放行、揀貨、包裝、集貨、上車到確認交接都由人員在畫面操作。貨少了、取消後放回、多張一起揀與定時放行還沒有 | 進行中，見[出貨開發計畫](../development/outbound-plan.md) |

Inbound 與 Inventory 接通後，會新增兩個關係：

| Upstream → Downstream | 合作方式 | 邊界語意 |
| --- | --- | --- |
| Inbound → Inventory | Published Language 或 Temporal Activity | 已上架紀錄使 Inventory 增加庫存 |
| Inventory → Inbound | Published Language 或 Activity 結果 | 該筆上架已入庫存 |

目前沒有為 `Not started` capability 預留空 module。開始實作時，先在[決策與待決問題](decisions.md)確認 ownership、
authoritative facts 與 boundary，再建立程式結構。

## Boundary rules

1. Domain／Application business code 不依賴 versioned Integration Event contract 或 transport infrastructure。
2. Outbound publication 走 `Application Event → Publisher port → Integration Event Adapter`，並留在原 business
   transaction。
3. Consumer 只把 versioned contract 與 correlation identity 轉成 normalized command，再交給 use case。
4. Context 間不得以共享 database entity 或讀取對方 internal table 取代 published boundary。
5. Temporal Activity 傳遞 command；canonical result 由 owner context 透過自己的 transaction 與 event 發布。
6. Tenant 是 3PL provider；`ownerId` 是 tenant 內 ACL、庫存、政策與計費的強制範圍。
7. Control Tower、報表與查詢 projection 可以組合資料，但不能因此取得來源狀態的寫入權。
