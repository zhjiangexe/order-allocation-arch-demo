# Fulfillment orchestration current architecture

更新日期：2026-12-30

Fulfillment orchestration 協調 Ordering、Inventory 與 Outbound 的長時間流程。它決定下一步呼叫誰、等待哪個結果及如何
處理取消，但不接管各 bounded context 的 business truth。

## Ownership boundary

| Owner context | 權威事實 |
| --- | --- |
| Ordering | Order 是否已配置、fulfilled、cancelled |
| Inventory | StockOperation／Move、reservation、quant 與 outbound movement completion |
| Outbound | Shipment、warehouse work 與 handover／cancellation outcome |
| Fulfillment | 跨 context correlation、Events cancellation process、Temporal workflow checkpoint |

Workflow phase、process-manager state 與組合查詢不是 Order、StockOperation 或 Shipment 的替代狀態。

## Runtime modes

系統以設定選擇互斥的 `events` 或 `temporal` driver。兩者使用相同 Ordering、Inventory、Outbound use cases 與 terminal
facts；差別只在跨 context coordination 的保存與推進方式。

### Events

- Integration Event consumer 接收前一步的 terminal fact，轉成 normalized command 後呼叫下一個 use case。
- Inbox、business state 與 follow-up Outbox publication 在同一 transaction。
- Cancellation 使用 `fulfillment` 自己的持久化 process manager。

### Temporal

- 收單事件啟動 `OrderFulfillmentWorkflow`；每一筆上架紀錄啟動一條 `PutawayStockUpdateWorkflow`，見[入庫設計](inbound.md#兩種模式)。
- Workflow 透過 Activities 呼叫各 context 的既有 application boundary。
- 已保留、已放行、已收回、已指定儲位、保留失效、交運與取消結果，經 event bridge 轉成 Signals。
- Workflow history 保存 coordination checkpoint；Activity 仍必須冪等，business transaction 仍由 owner context
  控制。
- Temporal 模式仍依賴 Kafka／Outbox 傳遞 canonical business facts。

程式入口與活動圖位於 `backend/orchestration-temporal-runtime`；公開 Workflow／Activity contract 位於
`backend/orchestration-temporal-contract`。

閱讀時可搭配[履約活動圖（PlantUML）](../../backend/orchestration-temporal-runtime/src/main/java/com/flowzati/archone/orchestration/runtime/workflow/order/OrderFulfillmentWorkflowImpl.puml)。
Activity 執行配貨、建立出貨單、完成出庫與回寫訂單；Signal 通知外部結果，Query 讀取流程進度，Update 接收取消請求。
Activity 的逾時與重試由 Temporal 處理，業務入口仍須能安全處理重複執行。

### 從程式看出屬於哪種模式

套件依用途分，不依模式分。

| 入口的標註 | 執行的模式 |
| --- | --- |
| 不標 | 兩種模式 |
| `@EnabledInEventsMode` | 只有 Events；沒有設定模式時也是 Events |
| `@EnabledInTemporalMode`，名稱以 `Temporal` 開頭 | 只有 Temporal |

- 架構規則 `BC-67`～`BC-69` 檢查標註的位置、寫法與名稱，見[規則說明](../../backend/archone-framework/architecture-rules/README.md)。
- 兩種模式各自接手同一件事時，使用相同的訂閱名稱。其中一邊漏標時，會因訂閱名稱重複而啟動失敗。
- 其他漏標或標錯，由 review 與兩種模式的 E2E 發現。
- 哪些業務需要兩份流程，見 [DEC-006](../ddd/decisions.md#dec-006模組依業務能力切分)。

## Required semantic parity

Events 與 Temporal 可以保存不同 coordination state，但不能形成兩套業務產品。下列項目是 mode parity 的最低
驗收面；每次新增或改變履約步驟，都必須在兩種 mode 的 executable scenarios 中得到相同 owner-context 結果。

| Concern | Events driver | Temporal driver | 必須相同的結果 |
| --- | --- | --- | --- |
| 啟動 | `OrderPlaced` consumer 推進事件鏈 | `OrderPlaced` 啟動 workflow | 相同 Order identity 只啟動一條有效流程 |
| Command delivery | Consumer 正規化後呼叫 use case | Activity 呼叫相同 application boundary | 相同 command validation、transaction 與 authorization |
| Progress feedback | 下一個 terminal event 觸發 consumer | terminal event bridge 送出 Signal | 只接受 owner context 發布的 canonical fact |
| 等待庫存 | Operation 留在 `CONFIRMED`，等待 availability event | Workflow 等待保留、放行與指定儲位的 Signal | 不建立部分 `SHIP_COMPLETE` 承諾，也不把 timeout 當拒絕 |
| 取消 | Persisted cancellation process manager | Workflow Update、Activities 與 Signals | 相同 request identity、合法終態、衝突與人工調查結果 |
| Retry／replay | Inbox、stable message ID 與 business identity | Workflow replay 與 idempotent Activity | 不重複建立 Order、reservation、Shipment 或 terminal publication |
| Technical failure | rollback 後 retry／DLT | Activity retry 或 workflow 保持等待 | 不把 unknown／timeout 翻譯成 business rejection |
| 查詢 | 組合 owner-context views 與 process state | 組合 owner-context views 與 workflow checkpoint | 不以 coordination state 覆寫來源 aggregate truth |

Parity 的驗證入口是 `e2e/spec` 的雙模式 scenario matrix；低層 unit／integration tests 仍各自保護 transaction、
idempotency、event contract 與 workflow determinism。

## Mode cutover gate

Mode 是 deployment-wide 選擇，不是逐單 feature flag。切換前必須同時滿足：

1. 兩種 mode 的 parity scenarios 對相同案例得到相同 owner-context terminal facts。
2. 停止接收新的 fulfillment command，盤點並保存舊 mode 的 in-flight Order、StockOperation、Shipment、
   cancellation request 與等待原因。
3. 舊 mode 已完成或有經驗證的逐筆 migration／reconciliation 方法；不得讓新 mode 猜測舊流程進度。
4. 所有 replicas 一次只啟用同一 mode；不得用同時存在 Events／Temporal pods 的一般 rolling update。
5. rollback 必須回到一致的 deployment-wide mode，並再次核對 Inbox、Outbox、Workflow history 與 owner-context
   facts，不能只以 pod 健康判斷成功。

實際設定、停止接單與部署順序見 [`docker/README.md`](../../docker/README.md#fulfillment-orchestration-modes)。

## Normal fulfillment

```text
Order placed
  → Inventory registers StockOperation and reserves quantity
  → Outbound creates Shipment; Ordering records allocated
  → wait for Shipment release
  → Inventory assigns stock locations
  → Outbound creates picking work and executes Shipment
  → wait for Shipment handover
  → Inventory completes outbound movements
  → Ordering records fulfillment
```

- 缺貨時 operation 維持 confirmed，等待可用量增加後重新保留。
- 放行後，或放行前的每小時檢查發現貨不夠（過期、不夠新鮮）時，operation 退回 confirmed，Shipment 改為 `WAITING_FOR_STOCK`；重新保留後沿用同一張 Shipment，再等一次放行。
- 放行與取消同時發生時，以 Shipment 先提交的結果為準；取消後才送到的放行不會指定儲位。
- 已放行、還沒開始揀的 Shipment 可以收回：Inventory 拿掉儲位、operation 回到 reserved，再等下一次放行。放行與指定儲位的結果都帶
  波次編號，收回後才送到的舊結果會被略過（[ADR-0008](../adr/0008-waves-record-releases.md)）。
- 放行、揀貨、包裝、集貨與上車由倉庫人員在 Outbound 操作，orchestrator 只等放行與交接的結果，不鏡像其細部狀態。
- Handover 是 Outbound terminal fact，不是 Delivered；Inventory 完成出庫後，Ordering 才記錄 fulfilled。

## Cancellation

`POST /orders/{orderId}/cancellation-requests` 接收具 immutable `requestId`、`requestedAt` 與 `reason` 的請求。
HTTP `202` 只表示已受理協調，不表示 Order、Shipment 或 StockOperation 已取消。

Events mode 的 current state machine：

| State | Outcome | Transition／action |
| --- | --- | --- |
| `WAITING_OUTBOUND` | `NO_SHIPMENT` 或 Shipment cancelled | 進入 `WAITING_ORDERING`，發布 Ordering cancellation command |
| `WAITING_OUTBOUND` | Outbound rejected | `REJECTED` |
| `WAITING_OUTBOUND` | multiple Shipments | `CONFLICT` |
| `WAITING_ORDERING` | cancelled／already cancelled | `COMPLETED` |
| `WAITING_ORDERING` | Ordering rejected | `CONFLICT`，交由人工調查 |

相同 request 與內容重送不重複發布；同一 Order 同時只允許一筆進行中的 cancellation process。每個 outcome 都由
process row lock 與既有結果驗證：完全相同的重送不再推進，不同結果則是明確衝突。

Temporal mode 由 Workflow Update 接收請求並協調對應 Activities／Signals，但仍遵守相同 owner-context 終態。

## Failure semantics

- Unknown、timeout 或 technical failure 不得被翻譯成 business rejection；流程留在等待／可重試狀態。
- Consumer failure 必須 rollback Inbox、business change 與 follow-up Outbox，交由 retry／DLT 處理。
- Outbound 已取消 Shipment 後，不得用自動補償把它恢復成可出貨；跨 context 不一致進人工調查。
- Activity／message 可能重送，因此每個業務入口都要以穩定 business identity 保證冪等。
- Workflow replay 不得依 wall clock、random、I/O 或 mutable external state；這些工作只能在 Activity。
- Canonical terminal event 必須由 owner context 在自己的 business transaction 內發布。

## Target evolution

現行 module 將演進成 Order Fulfillment Operations：在 coordination 之外增加 `OrderSubmission`、review、
`FulfillmentCase`、milestones、SLA 與提升例外。Target 能力必須遵守下列限制：

- 待審 submission 不建立 Order、Inventory commitment 或 Outbound work。
- `FulfillmentCase` 只組合 owner-context facts，不覆寫來源 aggregate state。
- 正常 retry 與 local exception 留在來源 context；只有跨 context、需人工決策或威脅 SLA 的問題才提升。
- 不以 generic `FulfillmentUnit` 預先抽象；先用實際出現的 OrderLine、Shipment、StockOperation 與 milestone。
- Events／Temporal 的長期取捨仍是 open decision，不能讓兩套 runtime 演進出不同業務語意。
