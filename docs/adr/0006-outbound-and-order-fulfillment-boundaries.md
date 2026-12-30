# ADR-0006：Outbound 管貨、Order Fulfillment 管單

- Status: `Accepted — Target, partially implemented`；模組與名稱已完成，新的責任與設定尚未實作
- Date: 2026-12-30
- Decision owners: `Open — assign before production ownership`
- Decision register: DEC-001、DEC-003、DEC-004、DEC-006、OPEN-002
- Quality scenarios: Traceability、operability、modifiability

修訂 [ADR-0005](0005-outbound-fulfillment-operations.md) 的名稱與責任範圍；該 ADR 的其他決定仍有效。

## Context and forces

出貨要從模擬程式改成由倉庫人員實際操作，會新增派工、揀貨、包裝、集貨、交運、缺貨與取消後放回等規則。開始前有三個問題：

- `wms` 是產品類別，不是業務能力。入庫已經獨立成 `inbound`，留在 `wms` 的只剩出貨，名稱與內容不符。
- ADR-0005 把 `fulfillment` 的目標名稱定為 `Outbound Fulfillment Operations`。`wms` 改名為 `outbound` 後，兩個模組的名稱都有
  outbound，看不出誰負責現場的貨。
- 新規則會用到許多設定與待處理清單，必須先決定由誰保存，否則同一個事實會有兩個擁有者。

同時要維持 Events 與 Temporal 兩種模式，並避免改名時弄壞已保存的事件去重紀錄與執行中的流程。

## Considered options

### 模組名稱

1. **`wms` 改為 `outbound`，`fulfillment` 不改名，只把目標名稱改為 `Order Fulfillment Operations`**：接受。
2. **維持 ADR-0005 的目標名稱**：兩個模組都叫 outbound，容易放錯規則，拒絕。
3. **目標名稱用 `Fulfillment Coordination`**：只表達技術協調，沒有涵蓋時效、重大例外與人工決定，拒絕。
4. **`fulfillment` 模組改名為 `fulfillment_control`**：約 190 個後端檔案要修改，責任卻沒有更清楚，拒絕。

### 模組切法

1. **依「誰擁有那個事實」切分，出貨現場集中在 `outbound`**：接受。
2. **揀貨、包裝、裝車各自成為模組**：同一張出貨單的三個步驟會經常一起修改，也需要更多跨模組事件，拒絕。
3. **配貨獨立成模組**：配貨必須與庫存餘額在同一次交易內完成，拆開反而更難保持一致，拒絕。
4. **把 `fulfillment` 併入 `ordering`**：訂單會因此知道現場與流程引擎的細節，拒絕。

### 設定放在哪裡

1. **誰用誰存**：模組保存自己執行規則時需要的設定，接受。
2. **全部放在 `logistics-data`**：每加一條規則就要改兩個模組，拒絕。
3. **獨立的設定模組**：目前沒有需要共用的設定邏輯，拒絕。

## Decision

### 責任

| 模組 | 負責 | 不負責 |
| --- | --- | --- |
| `ordering` | 訂單內容、可不可拆、缺貨後怎麼辦、延期、補出單 | 貨在哪一格 |
| `inventory` | 數量、保留、缺貨試算、排隊、批次與儲位、效期、少貨確認後扣帳 | 誰去揀、裝上哪班車 |
| `outbound` | 派工、揀貨、包裝、集貨、交運、取消後放回 | 庫存餘額、是否接受缺貨出貨 |
| `fulfillment` | 協調取消、整張單的進度、合併顯示待處理的單 | 來源模組已擁有的狀態 |
| `logistics-data` | 貨主、商品、倉庫、物流商的基本資料 | 執行規則的設定 |

判斷原則是「誰擁有那個事實」。例如揀貨少 3 箱：`outbound` 記錄現場少 3 箱，`inventory` 記錄帳上扣 3 箱，`ordering` 決定這張單要先出
還是等補貨。

- `outbound` 內部分成出貨單、揀貨（含派工）、包裝（含箱號）、裝車（含集貨與班車）四區。
- 補出單是一張新訂單，並記錄原訂單。不在同一張訂單下建立第二張出貨單，因為現有取消流程遇到多張出貨單會判定為衝突。
- 「等貨主決定」與「卡住」清單由各模組提供自己的項目，`fulfillment` 只讀取並合併，不另存一份狀態。
- 可拆、比例與補出設定存在 `ordering`；排隊順序存在 `inventory`；派工、集貨、掃描與重量設定存在 `outbound`。畫面可以合成一頁，
  但各區分開儲存。這項決定回答 OPEN-002 中設定放在哪裡的問題。

### 名稱

- 模組、套件、資料表與設定鍵的 `wms` 改為 `outbound`；事件 topic 與事件名稱依發出者命名。
- 事件訂閱名稱與 Temporal 的 task queue、activity 名稱不改，並在程式註明原因。
- 微服務 `wms-service` 不改名，因為它同時啟動 `inbound` 與 `outbound`。

## Consequences

### Positive

- 名稱直接說明責任：`outbound` 管貨，`fulfillment` 管單。
- 每項設定與狀態只有一個擁有者，新增規則時通常只改一個模組。
- 揀貨、包裝與裝車留在同一個模組，可以用同一次交易保護出貨單狀態。

### Negative

- 改名約影響 290 個檔案，沒有直接帶來新功能，也會讓 Git 追查歷史多一步。
- 程式中仍會看到少數 `wms` 名稱，第一次閱讀的人需要看註解才知道原因。
- 事件名稱改變後，新舊版本不能同時執行；升級時要先停止收單，並等事件送完。
- 貨主設定分散在不同模組，一頁要呼叫多個 API，也可能只有部分儲存成功。
- 一張單的完整經過要向四個模組查詢再合併；其中一個服務停止時，畫面必須說明哪部分缺少。

### Neutral / follow-up

- ADR-0005 提到入庫仍在 WMS／Inventory，已不符合現況；入庫的責任以[入庫設計](../architecture/inbound.md)為準。
- 收單先保留數量、派工才指定儲位，會改變 ADR-0003 的配貨時間點，實作時另以 ADR-0007 記錄。
- 機器人不屬於 `outbound` 的內部功能；出貨完成後另立模組，透過同一種揀貨結果回報合作。

## Validation evidence

改名已完成並通過下列驗證；新的責任與設定尚未實作，驗證方式見[出貨開發計畫](../development/outbound-plan.md)：

- 改名前後，除名稱與 migration 數量外，測試的預期結果不變。
- 架構規則不放寬、不排除類別。
- Events、Temporal 與 Microservice 的 E2E 全部通過。
- 有舊資料的資料庫可以升級，且舊事件不會被重新處理。

## Revisit triggers

- `outbound` 的四區由不同團隊負責，或需要各自部署與擴充。
- 同一項設定被兩個以上的模組用來做決定。
- 一張訂單需要多張同時進行的出貨單，無法用補出單表達。
- `fulfillment` 需要保存來源模組沒有的時效或人工決定。

## Related decisions

- [ADR-0003：Inventory commitment model](0003-inventory-commitment-model.md)
- [ADR-0004：Dual orchestration drivers](0004-dual-orchestration-drivers.md)
- [ADR-0005：Outbound Fulfillment Operations](0005-outbound-fulfillment-operations.md)
