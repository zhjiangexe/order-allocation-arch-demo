# Integration Event catalog

**Current · 2026-09-30.** `integration-contracts` 的 Java 類別、destination 常數與測試是本專案的 Integration Event 契約來源。下表協助閱讀事件流向；新增或修改事件時，須以發布 Adapter、訂閱 Dispatcher 與 Golden JSON 測試核對。此目錄不是另一份獨立的 schema 定義。

| Topic | Event type（均為 v1） | 發布 context | 本專案訂閱 context | 用途 |
| --- | --- | --- | --- | --- |
| `ordering.order-events` | `OrderPlacedIntegrationEvent` | Ordering | Inventory（events）；Fulfillment／Temporal（temporal） | 訂單已收到，啟動配貨或 workflow。 |
| `ordering.order-events` | `OrderCancelledIntegrationEvent` | Ordering | Inventory（events） | 訂單取消後處理配貨／庫存側狀態。 |
| `inventory.allocation-events` | `OrderStockReservedIntegrationEvent` | Inventory | Ordering；Outbound（events）；Fulfillment／Temporal（temporal） | 已保留整張單的數量，還沒決定儲位；Outbound 據此建立出貨單。 |
| `inventory.allocation-events` | `OrderAllocationCommittedIntegrationEvent` | Inventory | Outbound（events） | 已決定從哪些儲位拿貨；Outbound 據此建立揀貨工作。`releaseId` 是觸發這次指定的波次，出貨單已不屬於這個波次時略過。每一批帶 `expiryDate` 與 `mixedExpiry`（那個儲位同一個商品還有別的效期）；較早發布的事件沒有這兩項，讀成沒有效期、不用分辨。 |
| `inventory.allocation-events` | `OrderStockReservationLostIntegrationEvent` | Inventory | Outbound（events）；Fulfillment／Temporal（temporal） | 指定儲位或每小時檢查時貨不夠，整張單退回等待；Outbound 停止派工。 |
| `inbound.putaway-events` | `PutawayConfirmedIntegrationEvent` | Inbound | Inventory（events）；Inbound／Temporal（temporal） | 貨已上架，請 Inventory 增加庫存；庫存尚未增加時會再發布一次。 |
| `inventory.stock-events` | `StockAvailabilityIncreasedIntegrationEvent` | Inventory | Inventory Allocation | 庫存增加後重新評估配貨。 |
| `inventory.stock-receipt-events` | `StockReceiptConfirmedIntegrationEvent` | Inventory | Inbound（events） | 收貨已加入庫存；重送相同收貨時會再發布一次。 |
| `inventory.stock-operation-events` | `StockOperationLifecycleIntegrationEvent` | Inventory | 無本專案訂閱者 | 庫存操作生命週期稽核事實。 |
| `outbound.shipment-events` | `ShipmentReleasedIntegrationEvent` | Outbound | Inventory（events）；Fulfillment／Temporal（temporal） | 出貨單已放行，請 Inventory 決定從哪些儲位拿貨；`waveId` 是這次放行的波次。 |
| `outbound.shipment-events` | `ShipmentUnreleasedIntegrationEvent` | Outbound | Inventory（events）；Fulfillment／Temporal（temporal） | 已放行、還沒開始揀的出貨單被收回，請 Inventory 拿掉儲位；數量仍然保留。 |
| `outbound.handover-events` | `ShipmentHandedOverIntegrationEvent` | Outbound | Inventory（events）；Fulfillment／Temporal（temporal） | 出貨已交接給承運商。 |
| `inventory.outbound-movement-events` | `OutboundMovementsCompletedIntegrationEvent` | Inventory | Ordering（events） | 出庫搬運完成，推進訂單履約。 |
| `fulfillment.cancellation-requests` | `OutboundCancellationRequestedIntegrationEvent` | Fulfillment | Outbound（events） | 請 Outbound 處理出貨取消。 |
| `outbound.shipment-events` | `OutboundCancellationRequestResolvedIntegrationEvent` | Outbound | Fulfillment（events） | Outbound 回報未產生 `ShipmentCancelledIntegrationEvent` 的取消結果。 |
| `outbound.shipment-events` | `ShipmentCancelledIntegrationEvent` | Outbound | Inventory、Fulfillment（events）；Fulfillment／Temporal（temporal） | 出貨已取消。`pickedGoods` 是取消時已經揀走的貨，Inventory 繼續占住，等放回後才空出來；一件都沒揀時是空清單。 |
| `outbound.shipment-events` | `PutbackConfirmedIntegrationEvent` | Outbound | Inventory（兩種模式） | 倉庫人員把取消的貨放回一個儲位，請 Inventory 空出這個數量；`locationId` 可以不是原來的儲位。 |
| `outbound.shipment-events` | `UnreturnedGoodsReportedIntegrationEvent` | Outbound | Inventory（兩種模式） | 取消後有已揀的貨找不到或放不回去，請 Inventory 把原來的儲位停用並列入複查；一定在同一張單的取消之後。 |
| `outbound.shipment-events` | `PickShortageReportedIntegrationEvent` | Outbound | Inventory（兩種模式） | 揀貨的人在一格拿不到要拿的數量，請 Inventory 停用那一格等複查，並找別格的貨。 |
| `inventory.allocation-events` | `PickShortageReassignedIntegrationEvent` | Inventory | Outbound（兩種模式） | 缺的數量改從哪些儲位拿；馬上找到，或補貨後才找到。 |
| `inventory.allocation-events` | `PickShortageWaitingIntegrationEvent` | Inventory | Outbound（兩種模式） | 別格也沒有貨，缺的數量等補貨。 |
| `fulfillment.ordering-cancellation-requests` | `OrderingCancellationRequestedIntegrationEvent` | Fulfillment | Ordering（events） | 請 Ordering 處理訂單取消。 |
| `ordering.cancellation-results` | `OrderingCancellationRequestResolvedIntegrationEvent` | Ordering | Fulfillment（events） | Ordering 回報訂單取消結果。 |

表中的 `events`／`temporal` 指 `ORDER_PROMISING_FULFILLMENT_ORCHESTRATION_MODE`；是否啟用訂閱仍受 `@ConditionalOnIntegrationEventConsumption` 控制。同一 topic 可承載多種 event type，消費端依註冊的型別處理。

Payload 範例位於 [`src/test/resources/contracts`](src/test/resources/contracts)，由 [`IntegrationEventJsonContractTest`](src/test/java/com/flowzati/archone/contracts/IntegrationEventJsonContractTest.java) 驗證 Java 輸出與已保存 JSON 的相符性，並驗證保存的 JSON 仍能讀回。Wire type／version 的唯一性由 [`IntegrationEventContractTest`](src/test/java/com/flowzati/archone/contracts/IntegrationEventContractTest.java) 檢查；實際允許的型別另由 monolith 的 `IntegrationEventNameMapping` 明確列出。

[`OrderPlaced` AsyncAPI demo](src/test/resources/asyncapi/order-placed-v1.json) 只描述一個 v1 事件，方便在 Registry 中試用；它不改變 Java 契約或 Kafka 訊息格式。測試會核對它的 topic、event type 與 payload 範例。此檔不代表 `ordering.order-events` 上的所有事件。

Topic、partition key、headers 與 replay 的維運規則見 [`Messaging operations`](../../docs/operations/messaging.md)。

Outbox 的內容原樣送到 Kafka，不讓 Debezium 展開 JSON：展開時會丟掉空清單，清單裡有一筆是 null 時，其他筆的同一欄也會不見。
