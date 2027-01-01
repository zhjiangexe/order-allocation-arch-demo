# Inventory current architecture

更新日期：2026-12-30

本文件記錄現行 Inventory 的權威模型與不能被 package refactor 改變的業務不變條件。實際類別、SQL 與 caller
以 `backend/inventory`、database migrations 與 automated tests 為準。

## Responsibility

Inventory 接收 source-neutral 的庫存需求，建立 movement intent，規劃並提交 reservation，維持 stock position，
並在 warehouse fact 到達後完成或取消 movement。

Inventory 不擁有 Order lifecycle、商品主檔、Shipment／Wave／Pick lifecycle，也不負責跨 context 流程進度。

## Current internal modules

| Module | 擁有的事實 |
| --- | --- |
| `allocation` | planning models、FEFO 與排序規則、allocation transaction |
| `movement` | `StockOperation`、`StockMove`、`StockMoveLine`、路線、來源身分與 lifecycle，以及收貨、釋放與完成 |
| `balance` | `StockQuant` 的 on-hand、reserved 與 optimistic version |
| `location` | `StockLocation` identity、usage 與 warehouse relationship |
| `bootstrap` | Inventory runtime wiring 與跨 module observability |

模組只能單方向依賴，由架構規則 BC-14 驗證：

```text
allocation → movement → balance → location
```

- `balance` 不認識搬運。增加庫存時收 `StockIncrease`，只保留搬運明細的識別碼供追溯。
- `movement` 不認識配貨提案。提案是否完整覆蓋需求，由 `allocation` 在提交前檢查。

配貨範圍是貨主＋倉庫＋SKU：同一座倉庫各儲位的庫存一起依效期取用，不限於作業類型的預設來源儲位。
`StockOperation`／`StockMove` 上的來源位置只是該倉庫的預設值，實際從哪個儲位取貨以 `StockMoveLine` 指向的 quant
為準，並在指定儲位後隨 `OrderAllocationCommitted` 事件傳給出貨端；同一筆 move 分散在多個儲位時，每個儲位各一個揀貨任務。每一批帶上效期（`expiryDate`），
以及決定儲位的當下那個儲位同一個貨主、同一個商品是不是還有別的效期的在手量（`mixedExpiry`）；同一個儲位拿兩種效期時也各一個揀貨任務。

倉庫新增第一個儲位時，同一個交易也建立它的收貨與出貨作業類型，因此 `CreateStockLocationUsecase` 放在 `movement`。
沒有儲位的倉庫不能分配給貨主，由 `owner_facilities` 上的資料庫檢查擋下。

`Reservation` 與 `Position` 是有用的概念分類，但現行 production package 分別使用 `allocation` 與 `balance`；文件
不宣稱尚未存在的 package migration。

## Truth model

```text
source allocation unit
  └─ StockOperation                 operation group / policy boundary
       └─ StockMove                 one SKU movement intent
            └─ StockMoveLine        committed move-to-quant detail
                 └─ StockQuant      materialized on-hand and reserved balance
```

| Model | 權威內容 | 刻意不包含 |
| --- | --- | --- |
| `StockOperation` | owner、方向、起訖位置、source identity、assignment policy 與 moves 的物化摘要狀態 | SKU 數量、Outbound work state |
| `StockMove` | 一個 SKU 的需求量、起訖位置、source-line trace 與 movement state | 具體批次、Order domain model |
| `StockMoveLine` | move 從哪個 quant 承諾多少數量 | 獨立 lifecycle；釋放時刪除 active row |
| `StockQuant` | `(owner, location, SKU, in-date, expiry-date)` 下的 on-hand、reserved 與 version | movement history、持久化 ATP |
| `StockRecord` | on-hand 每次改變時的操作人、時間、改前與改後、原因 | 保留與釋放（on-hand 沒有改變） |

`StockOperation.state` 是底下 moves 的物化摘要，目的是支援排程與查詢，不是與 moves 平行演進的第二套生命週期。

## Registration and identity

- Source adapter 把來源 identity、allocation-unit key 與穩定 source-line identity 正規化成 Inventory command。
- 每個已接受的 source allocation unit 建立一個 `StockOperation`；每個 canonical source line 建立一個
  `StockMove`。
- 一個 request 若跨越多個 source location，必須在註冊前拆成不同 operation。
- Inventory core 使用 source-neutral identity；不得把 `orderId` 當作 movement 模型的必要欄位。
- `(sourceType, sourceId, allocationUnitKey)` 是 registration idempotency boundary：相同內容重送回傳既有 identity，
  相同 key 搭配不同 immutable 內容必須拒絕。
- 公開 Inventory boundary 使用 `stockOperationId`；不引入 `AllocationDemand` 或 picking-named compatibility identity。

## Allocation and reservation

配貨分成兩步，理由見 [ADR-0007](../adr/0007-reserve-before-assigning-locations.md)：

| 步驟 | 時機 | 狀態 | 記錄什麼 |
| --- | --- | --- | --- |
| 保留 | 收單或補貨後 | `RESERVED` | 只答應數量；沒有 move lines，quant 的 reserved 不變 |
| 指定儲位 | 出貨單放行後 | `ASSIGNED` | 建立 move lines，增加 quant 的 reserved |
| 拿掉儲位 | 出貨單收回後 | 回到 `RESERVED` | 刪除 move lines，減少 quant 的 reserved；數量仍然答應給這張單 |

- 現行 policy 只有 `SHIP_COMPLETE`：同一 `StockOperation` 的全部 moves 必須在一個 transaction 內完整滿足，否則整張維持等待。
- 還能答應的數量＝倉庫未過期的現貨 − 已指定儲位 − 已保留還沒指定；由 `CommittableStockStore` 即時計算，不另外保存。
- 每個出貨的 move 都有自己能收的最早效期：出貨期限那天加上「出貨時至少剩幾天」，建立時固定在 `min_expiry_date`；
  過了出貨期限才出的，從當天往後算。規則在 `ExpiryRequirement`，SQL 用同一條 `earliest_acceptable_expiry`。
- 要求不同的訂單共用庫存，不能只看總數。`CommittableStock` 對每一個效期門檻各算一次
  「這個效期以後的現貨 − 要求這麼新鮮的已保留」，取最小值，才是還能答應的數量。
  例如 10 件快到期、10 件新鮮，已經答應 14 件給不挑的單，就只剩 6 件能答應給要求新鮮的單。
- 指定儲位時，每一行先拿最快到期、但仍合格的批次。
- 已保留的單放著等放行時，貨可能過期或變得不夠新鮮。`ReservedStockCheckScheduler` 每小時檢查一次：還夠就不動，從哪一批拿
  本來就是放行時才決定；不夠就從排最後面的單開始退回 `CONFIRMED`，並發布保留失效，前面的單不受影響。
- 排在前面的單在等比較新鮮的貨時，不擋後面的單，但後面的單只能拿前面那張不收的舊貨。
- 保留、指定、更正數量或效期前，都先依相同順序鎖住這個 SKU 在這座倉庫的庫存列，再計算。
- 指定時貨不夠，整張退回 `CONFIRMED` 重新排隊，並發布保留失效，讓出貨端停止派工。
- `StockQuant.availableToPromise()` 是單一批次的 `onHand - reserved`，不含「已保留還沒指定」的數量，不能用來判斷還能不能接單。
- 過期庫存仍存在，但不得成為可配置 supply。
- 可用 supply 依 owner、location、SKU 篩選，再依效期與入庫順序執行 FEFO；不得跨 Owner 或跨 warehouse 消耗。
- 沒有效期的商品，效期為空，永遠不會過期；同一天入庫的視為同一批。是否有效期由商品設定，資料庫會擋下不符合的庫存。
- 首次保留與補貨喚醒使用相同規則；喚醒只是重新競爭，不放寬規則。取消空出的數量由定期巡檢分給等待的訂單。
- 所有會同時碰多列 quant 的 writer 必須遵守一致 lock order，並以 optimistic-lock retry 處理短暫競爭。

## Movement lifecycle

```text
CONFIRMED --reserve--> RESERVED --assign locations--> ASSIGNED --warehouse handover--> DONE
    ^                     |                               |
    └---- stock short ----┴----------- release -----------┘

CONFIRMED／RESERVED／ASSIGNED --cancel--> CANCELLED
```

- `CONFIRMED` 代表 movement intent 已存在，可能仍在等待庫存。
- `RESERVED` 代表整張單的數量已答應，還沒決定從哪個儲位拿。
- `ASSIGNED` 代表 move lines 與 quant reservation 已在同一 transaction 完成。
- Outbound handover 後，Inventory 依已承諾 move lines 扣減 on-hand／reserved，完成 moves 與 operation，再發布
  canonical completion fact。
- 尚未指定儲位（`CONFIRMED`、`RESERVED`）的 operation 可直接取消，數量立刻空出來。
- 已 assignment 的 operation 必須先取得 Outbound execution 可逆的持久確認；無法確認時不得釋放 reservation 或改變
  movement state。
- 取消／完成／重送必須冪等。相同 correlation 搭配不同 business content 是衝突，不可靜默接受。

## 複查

有人發現一格的一個商品數量不對時，那一格的那個商品先停用（不在 `allocatable_stock_quants` 裡），等人到架上重新數過才更正。
系統不自己扣帳，也不自己解開。

| 為什麼要複查 | 從哪裡來 |
| --- | --- |
| 揀貨時找不到、發現壞了 | 揀貨人員回報缺貨 |
| 取消的訂單沒放回：找不到，或放不回去 | 倉庫人員在放回頁回報，並寫原因 |
| 數量不對 | 倉庫人員在庫存頁回報 |

- 一格一個商品同時只有一筆複查；複查完之前又有人回報，就加在同一筆。
- 數之前只告訴人要分開數哪幾種效期，不顯示帳上數量。好的與壞的分開填，確認後帳上只留好的。
- 和帳上比之前，先扣掉已經不在架上的貨：揀走還沒出貨的（讀 `picked_stock_sources`），以及訂單取消後還沒放回的。
- 取消後沒放回的貨，帳上改算還在原來那一格（不再占住）；那一格同時停用，所以不會賣出去，數的時候就會算成少了這幾件。
  這時如果已經有一次結果在等別人確認，系統會退回那一次：它沒有算到這幾件，要重數。
- 數的期間有人拿走或放上貨，`shelfVersion` 就會改變，要重新數。
- 每一種效期差幾件加起來（多的、少的都算），超過門檻就要由另一位倉庫人員，或這個貨主的人員確認；也可以寫原因退回重數。
- 記下的是差幾件，不是最後該剩幾件。等別人確認的期間仍然可以揀這一格已經指定的貨，確認時只加或減那個差額。
- 少掉的不能比「沒有指定給訂單的」還多；要先等那些單揀過，或揀不到而改從別格拿。
- 更正會讓已答應的訂單不夠時照樣更正：貨真的不見了，帳不能再算它在。放行時不夠的訂單回到等貨。
- 確認後在同一個交易更正庫存、留下異動紀錄、解開那一格，並發布 `StockAvailabilityIncreased`，讓等貨的訂單重新配貨。

門檻（`archone.inventory.recount.*`）：

| 設定 | 預設 | 意思 |
| --- | --- | --- |
| `difference-limit` | 5 | 一次差幾件以內，數的人可以自己確認。商品可以另外設定，貴重品可以設 0 |
| `rolling-limit` | 20 | 同一個人在 `rolling-period` 內自己確認的合計上限，所有商品一起算 |
| `rolling-period` | 7d | 合計往回算多久 |

沒有登入功能的部署不知道是誰，因此不累計，也不檢查是不是同一個人；差太多時仍然要多確認一次。

## 庫存更正

貨已經入庫後，才發現儲位或效期記錯時使用。兩種模式共用同一份程式。

| 更正 | 做法 | 對應的搬運 |
| --- | --- | --- |
| 儲位 | 填要更正幾件、實際在哪個儲位；必須是同一座倉庫 | 原儲位 → 實際儲位 |
| 效期 | 填要更正幾件、正確的效期 | 先移到盤點調整，再以正確效期移回 |

- 已指定儲位的數量不能更正；更正效期後，這座倉庫夠新鮮的貨也不能少於已保留還沒指定的數量。要先取消或完成那些訂單。
- 已經數完、正在等別人確認的那一格不能更正，否則確認時會扣錯。
- 可以只更正一部分。目的地已有相同貨主、商品、入庫日與效期的庫存就併入，否則新增一批。
- 更正編號由呼叫端產生。重送相同內容只更正一次，相同編號但內容不同會被拒絕。
- 更正的搬運沒有 `StockOperation`，改記更正編號，建立時就是 `DONE`；複查更正數量的搬運也一樣，記的是那次數量的編號。
- 可以配給訂單的數量真的變多時，發布 `StockAvailabilityIncreased`，讓等貨的訂單重新配貨。
- 兩個人同時更正同一批貨時，只有一個會成功，另一個收到 409 後重新查看。

每次改變現有數量（收貨、出貨、放回、複查、更正）都在同一個交易內新增一筆庫存異動紀錄。紀錄只能新增，資料庫會擋下修改與刪除；
這個功能上線前的異動沒有補紀錄。由系統執行的出貨沒有操作人。

| API | 用途 | 權限 |
| --- | --- | --- |
| `GET /stock-quants?ownerId=&facilityId=` | 某貨主在一座倉庫所有儲位的庫存；改用 `locationId` 時只查一個儲位 | 所有登入的人；貨主人員只看得到自己的貨主 |
| `GET /short-dated-stock?ownerId=` | 一個貨主在全部倉庫裡，已經低於、或 7 天內會低於商品設定天數的貨，含已過期的；查詢當下才算，不另外存 | 所有登入的人；貨主人員只看得到自己的貨主 |
| `GET /committable-stock?ownerId=&facilityId=` | 每個 SKU 已保留還沒指定的數量，以及還能答應的數量；保留的貨過期而不夠時是負數 | 所有登入的人；貨主人員只看得到自己的貨主 |
| `POST /stock-quants/{id}/recount-requests` | 回報數量不對，要求複查 | 倉庫人員 |
| `GET /recounts?facilityId=` | 一座倉庫還沒複查完的，接著是最近完成的 20 筆 | 所有登入的人；貨主人員只看得到自己的貨主 |
| `POST /recounts/{id}/counts` | 送出數到的結果 | 倉庫人員 |
| `POST /recounts/{id}/counts/{countId}/confirmation`、`/rejection` | 確認別人數到的結果，或退回重數 | 倉庫人員；貨主人員只限自己的貨主 |
| `POST /stock-quants/{id}/location-correction` | 更正儲位 | 倉庫人員 |
| `POST /stock-quants/{id}/expiry-correction` | 更正效期 | 倉庫人員 |
| `GET /stock-records?facilityId=` | 某座倉庫的庫存異動紀錄，由新到舊；可用 `ownerId` 篩選 | 所有登入的人；貨主人員只看得到自己的貨主 |

## Transaction and publication rules

- Assignment、cancellation 與 completion 都以完整 `StockOperation` working set 為一致性邊界。
- Quant、move line、move、operation 與相應 Outbox fact 必須在同一 database transaction 更新。
- Application／Domain 不依賴 versioned Integration Event contract。
- Business transition 產生完整 Application Event；`application.port.*Publisher` 由
  `infrastructure.messaging.*IntegrationEventAdapter` 實作並同步寫入 Outbox。
- Consumer 只把 inbound contract 正規化成 command；狀態改變與後續 publication 由 transactional use case
  完成。

## Verification anchors

以下證據比本文的類別清單更可靠：

- Domain unit tests：state transition、replay equality、quant quantity invariant、assignment policy。
- Inventory architecture tests：layer、package 與 dependency direction。
- Monolith integration tests：schema constraints、transaction rollback、FIFO／FEFO、concurrency、event wiring。
- Integration-contract tests：versioned payload 與 JSON compatibility。

若新增 allocation policy、source type 或 movement lifecycle state，必須先定義其 authoritative fact、transaction
boundary 與 executable tests，再更新本文件。
