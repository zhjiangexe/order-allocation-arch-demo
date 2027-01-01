# Outbound context

負責訂單配好貨之後的倉內作業：揀貨、包裝、集貨與交運。package 依業務能力切分：

| Capability | 責任與 aggregate |
| --- | --- |
| `shipment` | 履約需求與整體進度，包含已集貨與交給物流商；`Shipment` |
| `wave` | 一次放行的紀錄：誰、何時、選了什麼條件、放行哪些出貨單；`Wave` |
| `picking` | 現場揀貨與短揀：由誰揀、每一筆的掃描確認；`PickingWork`、`PickTask` |
| `packing` | 包裝：要裝的內容、箱子、箱子的紀錄；`PackingWork`、`Carton` |
| `loading` | 倉庫的門口、班車與各自的異動紀錄；`DockDoor`、`OutboundLoad` |
| `settings` | 一座倉庫的出貨設定與異動紀錄，目前有「要不要集貨」；`OutboundSettings` |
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
              └─ Shipment 改為 RELEASED，記下倉庫當下的集貨設定，並發布 ShipmentReleased（integration event / outbox）
  → Inventory 指定儲位後回覆（events：inventory.allocation-events；temporal：createPickingWork activity）
  → CreatePickingWorkUsecase：建立 PickingWork / PickTask；出貨單已不屬於這次放行的波次時略過
  → 領單：人員在「揀貨」頁按開始（POST /picking-works/start → StartNextPickingWorkUsecase），或模擬程式以系統身分開始
      └─ 依「出貨」頁的順序鎖住下一張還沒有人揀的工作（FOR UPDATE SKIP LOCKED），兩個人不會領到同一張；
         手上有還沒揀完的工作時回傳那一張（一個人同時只有一張，資料庫以 unique index 保證）
      └─ StartPickingWorkUsecase：PickingWork 改為 IN_PROGRESS，記下由誰揀與開始時間
  → 確認：POST /pick-tasks/{id}/confirm → ConfirmScannedPickUsecase（訂單已申請取消、數量不符時擋下）
      └─ ConfirmPickUsecase：核對掃到的儲位、商品與效期；掃不了要有原因。已確認的那一筆重送不會再算一次
      └─ PickingWorkStatusChanged（同步 Application Event，帶著操作的人）
          └─ WarehouseProcessEventListener → RecordPickingProgressUsecase
              └─ 更新 Shipment picking checkpoint，並記下「開始揀貨」「揀貨完成」
  （接手：POST /picking-works/{id}/takeover → TakeOverPickingWorkUsecase，要寫原因，留下「接手揀貨」；自己手上還有工作時拒絕）
  → 包裝：POST /shipments/{id}/packing/start → StartPackingUsecase：Shipment 改為 PACKING，建立 PackingWork 並記下要裝的內容（揀到的數量）
      └─ 建箱 POST …/packing/cartons → PackCartonsUsecase：內容相同的箱子一次建一箱或多箱（最多 200），箱號由資料庫序號產生；
         同一個 requestId 重送不會再建一次。裝箱數量不能超過揀到的數量
      └─ 修改物流單號與重量 PUT …/cartons/{cartonId}/shipping-details、移除 POST …/packing/carton-removals（要寫原因，箱子留著）
      └─ 完成 POST …/packing/complete → CompletePackingUsecase：數量相符、物流商要求的重量都填了、不允許共用的物流單號沒有重複才能完成；
         Shipment 改為 PACKED；放行時倉庫關閉集貨的單，在同一個 transaction 接著改為 STAGED
      （同一張出貨單的包裝動作都先鎖住 PackingWork 那一列，所以兩個人同時包同一張單不會多裝；
        同一家物流商的物流單號先以 advisory lock 排隊再檢查，資料庫的 exclusion constraint 是最後一道）
  → 班車：POST /facilities/{id}/outbound-loads → OpenOutboundLoadUsecase；加入出貨單 POST …/{loadId}/shipments → AddShipmentsToLoadUsecase
      └─ 出貨單的送法與物流商必須和班車相同；一張單同時只在一班車上（outbound_load_shipments 以出貨單為主鍵），還沒包好的也可以先排
      └─ 換門口、改時間與移出都要寫原因；交接之前都可以移出，已經上車的箱子一起搬下車（每箱留下 UNLOADED）
      └─ 沒有用到的班車可以取消 POST …/{loadId}/cancellation → CancelLoadUsecase：排好的單一起移出；車上有箱子時拒絕
  → 集貨：掃箱號 GET /facilities/{id}/cartons/{cartonNo}/staging 查要放哪個門口，再掃門口 POST 同一個路徑 → StageCartonUsecase
      └─ 掃到的門口必須是班車現在的門口；箱子記下目前在哪個門口，每次搬動留一筆紀錄
      └─ 整張單的箱子都在班車現在的門口後，呼叫 StageShipmentUsecase：Shipment 改為 STAGED，記下掃最後一箱的人
      （同一張單的集貨先鎖 PackingWork 那一列，再以 FOR SHARE 鎖班車；換門口以 FOR UPDATE 鎖班車，所以換門與掃描不會交錯）
  → 上車：掃箱號 POST …/{loadId}/loaded-cartons → LoadCartonUsecase（鎖的順序和集貨相同，不同的單可以同時上同一班車）
      └─ LoadingCheckPolicy 跑完取消、數量、效期、物流單號重複、箱數五項檢查，一次列出所有問題；有問題就不上車
  → 停止加箱：POST …/{loadId}/close → CloseLoadingUsecase：每張單都要整張在車上；之後才有交接清單 GET …/{loadId}/handover-manifest
  → 確認交接：POST …/{loadId}/handover → HandOverLoadUsecase：同一組檢查再跑一次，整班車在同一個 transaction 完成；重送不會再做一次
      └─ 每張單呼叫 HandOverShipmentUsecase：Shipment 改為 HANDED_OVER_TO_CARRIER，並發布 ShipmentHandedOver（integration event / outbox），
         Inventory 收到後才扣庫存
  （收回：POST /shipments/{id}/unrelease → UnreleaseShipmentUsecase 刪除還沒開始的 PickingWork、Shipment 回到 CREATED，
    並發布 ShipmentUnreleased 請 Inventory 拿掉儲位；開始揀貨後不能收回）
  （取消完成時：ShipmentCancellationCompleted → CloseCancelledShipmentWorkUsecase 收掉 PickingWork、PackingWork 與還在的 Carton）
  （取消時已經拿了貨：ShipmentCancellationStarted → StopCancellingShipmentUsecase 停掉揀貨並建立 PutbackWork，Shipment 停在 CANCELLING；
    1. 找到貨 POST /putback-works/{id}/found → ConfirmGoodsFoundUsecase：完成取消，ShipmentCancelled 帶上已揀的貨，Inventory 繼續占住
    2. 放回 POST /putback-works/{id}/putbacks → PutBackGoodsUsecase：掃儲位與商品，發布 PutbackConfirmed，Inventory 才空出來；可以分幾次、放別的儲位
       放不回去 POST /putback-works/{id}/unreturned-goods → ReportUnreturnedGoodsUsecase：寫原因，發布 UnreturnedGoodsReported，Inventory 把原來的儲位列入複查；找到貨時少了也一樣
    重送時同一個編號不會再算一次；一件都還沒拿的單直接取消，不會有 PutbackWork）
```

`Wave`、`PickingWork`、`PackingWork`、`Carton`、`OutboundLoad` 各自擁有狀態與資料表；`Shipment` 不再內嵌現場揀貨、包裝細節，
只保留跨流程查詢和取消判斷所需的 checkpoint。Outbound 內部事件由 `process.infrastructure.event.OutboundApplicationEventAdapter`
以 Spring 同步發布，`process.entrypoint.event.WarehouseProcessEventListener` 只把事件轉成 Command 交給 `process`
的 Usecase。這些 Usecase 宣告 `Propagation.MANDATORY`，必須在發布者的 transaction 內執行，任何一步失敗都整筆 rollback。跨 bounded context 的
`ShipmentHandedOver`、`ShipmentCancelled` 仍使用 durable outbox；若未來拆成不同服務，再把需要跨服務的
內部事件升級為 outbox / inbox integration event。

放行、收回與調到最前面（`ShipmentReleaseRest`）、領單與確認揀貨（`PickingRest`）、包裝（`PackingRest`）、班車（`OutboundLoadRest`）、集貨（`CartonStagingRest`）與交運（`LoadHandoverRest`）都有人員入口；所有環境預設都由人員操作，不會自動往下走。
這一段揀到的數量必須等於要揀的數量；少揀與貨壞了的處理還沒有。沒有登入功能的部署分不出是誰在揀，所有人共用同一張進行中的工作。
模擬程式不在 JVM 記憶體保存 10 秒 timer，而是使用 `Shipment.createdAt` 與持久化狀態找回到期工作；服務重啟不會遺失。
模擬分兩次執行：先替到期的 CREATED Shipment 放行（每次放行一個 Wave，沒有操作的人）；Inventory 指定儲位、揀貨工作建立後，
再於單一 transaction 內完成 Pick、Pack、Stage 與 carrier handover，並由 optimistic version 防止多個 instance 重複提交。
壓測沒有人員，才設定 `archone.outbound.simulation.enabled` 為 `true` 打開模擬；每張出貨單裝成一箱。

設定預設值：

```properties
archone.outbound.simulation.enabled=false
archone.outbound.simulation.processing-delay=10s
archone.outbound.simulation.scheduler-delay-ms=1000
archone.outbound.simulation.batch-limit=100
```

模擬打開時，已經揀了貨的出貨單被取消，也由系統當作貨全部找到並放回原儲位。模擬關閉時一律由倉庫人員在「放回」頁處理。

模擬與人員操作最後都發布同一個 handover event，Inventory 出庫完成與 Ordering 履約完成的部分相同。模擬的線路以
`SimulatedWarehouseOperationsScheduler` 與其測試為準。

Monolith 與 `wms-service` 都會啟動本模組；`wms-service` 同時啟動 `inbound`，因此不跟著改名。

仍以 `wms` 開頭的訂閱名稱、Temporal task queue 與 activity 名稱不能改，原因見
[ADR-0006](../../../docs/adr/0006-outbound-and-order-fulfillment-boundaries.md)。
