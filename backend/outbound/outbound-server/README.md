# Outbound context

負責訂單配好貨之後的倉內作業：揀貨、包裝、集貨與交運。package 依業務能力切分：

| Capability | 責任與 aggregate |
| --- | --- |
| `shipment` | 履約需求與整體進度 checkpoint；`Shipment` |
| `wave` | 一次放行的紀錄：誰、何時、選了什麼條件、放行哪些出貨單；`Wave` |
| `picking` | 現場揀貨與短揀；`PickingWork`、`PickTask` |
| `dispatch` | 包裝、集貨、承運商交接；`ShipmentDispatch` |
| `process` | 跨 aggregate 的 application orchestration、排程與 Temporal adapter；不是 domain |

到貨、驗收與上架由獨立的 `inbound` 模組負責，本模組只處理出貨方向的倉內作業。

## Shipment 前後流程

```text
inventory.allocation-events
  → subscriber wms-fulfillment-handoff
  → shared event_inbox transaction
  → CreateShipmentUsecase
  → outbound_shipments / outbound_shipment_lines
  → 放行：人員在「出貨」頁選單（POST /waves），或模擬排程每秒掃描已等待滿 10 秒的 CREATED Shipment
  → ReleaseWaveUsecase：寫入一個 Wave
      └─ WaveReleased（同步 Application Event）
          └─ WarehouseProcessEventListener → ReleaseShipmentsUsecase
              └─ Shipment 改為 RELEASED 並發布 ShipmentReleased（integration event / outbox）
  → Inventory 指定儲位後回覆（events：inventory.allocation-events；temporal：createPickingWork activity）
  → CreatePickingWorkUsecase：建立 PickingWork / PickTask；出貨單已不屬於這次放行的波次時略過
  → ConfirmPickUsecase
      └─ PickingWorkStatusChanged（同步 Application Event）
          └─ WarehouseProcessEventListener → RecordPickingProgressUsecase
              └─ 更新 Shipment picking checkpoint
  → Pack / Stage / HandOver use cases
      └─ ShipmentDispatchStatusChanged（同步 Application Event）
          └─ WarehouseProcessEventListener → RecordDispatchProgressUsecase
              └─ 更新 Shipment pack / stage / handover checkpoint
                  └─ ShipmentHandedOver（integration event / outbox）
  （收回：POST /shipments/{id}/unrelease → UnreleaseShipmentUsecase 刪除還沒開始的 PickingWork、Shipment 回到 CREATED，
    並發布 ShipmentUnreleased 請 Inventory 拿掉儲位；開始揀貨後不能收回）
  （取消完成時：ShipmentCancellationCompleted → CloseCancelledShipmentWorkUsecase 收掉 PickingWork 與 ShipmentDispatch）
```

`Wave`、`PickingWork`、`ShipmentDispatch` 各自擁有狀態與資料表；`Shipment` 不再內嵌現場揀貨、包裝細節，
只保留跨流程查詢和取消判斷所需的 checkpoint。Outbound 內部事件由 `process.infrastructure.event.OutboundApplicationEventAdapter`
以 Spring 同步發布，`process.entrypoint.event.WarehouseProcessEventListener` 只把事件轉成 Command 交給 `process`
的 Usecase。這些 Usecase 宣告 `Propagation.MANDATORY`，必須在發布者的 transaction 內執行，任何一步失敗都整筆 rollback。跨 bounded context 的
`ShipmentHandedOver`、`ShipmentCancelled` 仍使用 durable outbox；若未來拆成不同服務，再把需要跨服務的
內部事件升級為 outbox / inbox integration event。

放行、收回與調到最前面已有人員入口（`ShipmentReleaseRest`）；揀貨之後還沒有，因此 dev、stage、prod 預設仍開啟模擬倉內作業。
Scheduler 不在 JVM 記憶體保存 10 秒 timer，而是使用 `Shipment.createdAt` 與持久化狀態找回到期工作；服務重啟不會遺失。
模擬分兩次執行：先替到期的 CREATED Shipment 放行（每次放行一個 Wave，沒有操作的人）；Inventory 指定儲位、揀貨工作建立後，
再於單一 transaction 內完成 Pick、Pack、Stage 與 carrier handover，並由 optimistic version 防止多個 instance 重複提交。
關閉模擬（`archone.outbound.simulation.enabled=false`）後，Shipment 停在待放行，由人員放行；放行後會停在已放行，直到揀貨畫面完成。

設定預設值：

```properties
archone.outbound.simulation.enabled=true
archone.outbound.simulation.processing-delay=10s
archone.outbound.simulation.scheduler-delay-ms=1000
archone.outbound.simulation.batch-limit=100
archone.outbound.automatic-putback.enabled=true
archone.outbound.automatic-putback.batch-limit=100
```

`automatic-putback` 是另一個開關，不跟著模擬關閉：已經揀了貨的出貨單被取消時，由 `AutomaticPutbackScheduler` 當作貨已放回原儲位，
完成取消並釋放庫存。人員放回的畫面完成後才會關掉它；現在關掉的話，這些單會停在「取消中」，沒有畫面能結束。

完整線路以 `SimulatedWarehouseOperationsScheduler` 與其測試為準。未來由倉庫人員的操作取代
該 scheduler，後續 handover event、Inventory 出庫完成與 Ordering fulfillment contract 不變。

Monolith 與 `wms-service` 都會啟動本模組；`wms-service` 同時啟動 `inbound`，因此不跟著改名。

仍以 `wms` 開頭的訂閱名稱、Temporal task queue 與 activity 名稱不能改，原因見
[ADR-0006](../../../docs/adr/0006-outbound-and-order-fulfillment-boundaries.md)。
