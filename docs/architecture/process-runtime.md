# 流程規則與推動方式設計

更新日期：2026-12-25

> Target · 方向已定案，尚未實作。現況見 [Fulfillment orchestration](fulfillment-orchestration.md)。

## 目標

Events 與 Temporal 兩種模式都保留，但每個流程的規則只寫一份。新增或修改流程步驟時，只改規則，不必在兩種模式各改一次。
先用進貨試做，確認可行後才搬出貨。

## 現在與調整後

| 項目 | 現在 | 調整後 |
| --- | --- | --- |
| 下一步做什麼 | Events 散在各模組的 Consumer，Temporal 另寫一份 Workflow | 每個流程一份規則 |
| 存進度、計時 | 每個流程自己處理 | `process-runtime` 統一處理 |
| 業務模組 | `ordering`、`inventory`、`wms` 會判斷目前的模式 | 不知道有模式，只執行命令、回報結果 |

## 責任

| 位置 | 負責 | 不負責 |
| --- | --- | --- |
| `inbound` | 進貨資料與業務檢查，以及進貨流程規則 | 怎麼存進度、怎麼計時 |
| `fulfillment` | 出貨與取消的流程規則 | 同上 |
| `inventory` | 庫存數量 | 進貨走到哪一步 |
| `archone-framework/process-runtime`（新增） | 存進度、計時、把輸入交給規則、把結果交回模組 | 任何進貨或出貨的規則 |

流程規則留在各業務模組，不集中成一個「流程模組」。集中的話，進貨、出貨、退貨的修改都會擠在同一處，這也是
[ADR-0005](../adr/0005-outbound-fulfillment-operations.md) 否決 generic Operations context 的理由。

`process-runtime` 是一個 Gradle module，分成三個套件：不依賴任何框架的 `api`，以及 `events` 與 `temporal` 兩種實作。

## 流程規則

規則是純計算：

```text
目前進度 ＋ 發生的事 → 新進度 ＋ 要做的事 ＋ 要設定或取消的計時
```

- 不查資料庫、不發訊息、不讀系統時間。時間由輸入帶入。
- 同一件事收到兩次，第二次不得產生新的動作。
- 開始時記下規則版本，進行中的流程一直用同一版。舊版規則要等所有使用它的流程結束才能刪除。
- 重送次數、等待時間屬於規則內容，修改時視為新版本。

最後兩點是 Temporal 的要求：它靠重跑規則來恢復進度，規則中途改變會對不上先前的紀錄。

流程進度只用來決定下一步。貨收了多少、庫存有多少，仍以 `inbound` 與 `inventory` 自己的資料為準。

## 兩種推動方式

| 工作 | Events | Temporal |
| --- | --- | --- |
| 接收發生的事 | Kafka → Consumer → 規則 | Kafka → Consumer → Signal → 規則 |
| 存進度 | 資料表 `process_instances` | Workflow history |
| 計時 | 資料表 `process_timers`，排程檢查到期 | Workflow timer |
| 執行「要做的事」 | 與進度在同一個交易內完成 | 由 Activity 執行，失敗自動重試 |
| 查看卡在哪一步 | 查 `process_instances` | Temporal UI |

**跨模組一律用 Integration Event，Temporal 模式也一樣。** 例如 `inbound` 請 `inventory` 加庫存，兩種模式送出的是同一則訊息。
這樣 `inventory` 才不需要知道目前的模式。

| 做法 | 好處 | 代價 |
| --- | --- | --- |
| **兩種模式都送訊息（採用）** | 業務模組只有一種入口 | Temporal 的自動重試只到「訊息已送出」；`inventory` 處理失敗要靠計時發現 |
| Temporal 直接呼叫 `inventory` | 處理失敗時由 Temporal 重試 | `inventory` 要多一個 Temporal 專用入口，又回到兩套 |

## 進貨試做

### 流程

| 目前進度 | 發生的事 | 要做的事 |
| --- | --- | --- |
| 尚未開始 | 已登記進貨 | 設定預定到貨日的計時 |
| 等待到貨 | 超過預定日 | 標示逾期，繼續等待 |
| 等待到貨 | 已到貨 | 取消逾期計時 |
| 作業中 | 上架一批 | 請 `inventory` 加庫存，設定回報期限 |
| 作業中 | `inventory` 回報已加庫存 | 將該批標示為「已入庫存」，取消期限 |
| 作業中 | 超過回報期限 | 用同一個編號重送；重送 3 次仍無回報，標示「需要處理」並停止重送 |
| 作業中 | 維運人員要求重試 | 用同一個編號重送，重新計算次數 |
| 作業中 | 全部上架完成，而且每批都已入庫存 | 將進貨標示為完成，流程結束 |

- 一批是同一個 SKU、儲位、入庫日與效期的一次上架，對應 `inventory` 現有的一筆收貨。批次編號就是 `receiptId`。
- 「全部上架完成」由 `inbound` 判斷，事件帶上所有批次編號，避免流程漏算尚未收到的批次。
- 回報期限先定為 10 分鐘。

### 現有程式要改的地方

| 地方 | 現在 | 改成 |
| --- | --- | --- |
| 上架數量 | 必須等於預告數量，否則拒絕 | 分開記錄預告、實收、不良與上架數量；上架合計不得超過實收良品 |
| 上架次數 | 一次全部完成 | 可分批 |
| 上架完成後 | 只存檔，不通知其他模組 | 發布事件 |
| `inventory` 收到重複編號 | 直接結束，不回報 | 不重複加庫存，但**再回報一次**；否則回報遺失時，重送多少次都等不到 |
| 操作台「收貨」按鈕 | 直接增加庫存 | 改走進貨流程 |

進貨程式從 `wms/receiving` 搬到獨立的 `inbound` 模組。

### 第一版不做

- 簡訊或 Email 通知。逾期、需要處理與完成都只顯示在畫面上。
- 數量不符時等待貨主核准。第一版只記錄差異。
- 碼頭預約、收貨暫存區的庫存。
- Microservice 的 Temporal 模式。Microservice 仍只跑 Events。

## 架構規則需要的調整

已同意新增兩個放置位置，實作時與程式在同一個 commit 修改規則：

| 新位置 | 用途 | 相關規則 |
| --- | --- | --- |
| `entrypoint.process` | 接收 `process-runtime` 交回的「要做的事」，轉成 Command 呼叫 Usecase | BC-26 |
| `infrastructure.process` | 實作 application 的 port，把發生的事交給 `process-runtime` | BC-57、BC-64 |

流程規則放 `application.policy`，進度放 `application.state`，兩者都是既有位置。

## 驗收

1. 同一組流程規則測試不需要資料庫、Kafka 或 Temporal。
2. 同一份 E2E 情境在 Events 與 Temporal 模式得到相同的進貨狀態與庫存數量。
3. 預告 100 箱、實收 98 箱，先上架 60 箱時，庫存先增加 60；再上架 38 箱後，進貨才完成。
4. 同一批重送時，庫存只增加一次，而且 `inbound` 仍收得到回報。
5. `inventory` 停止期間仍可上架；恢復後庫存補上，進貨完成。
6. 超過重送次數時，畫面顯示「需要處理」；修好後重試可以完成。
7. `inbound` 與 `inventory` 的程式沒有模式判斷。

## 實作順序

1. `inventory` 收貨完成時回報，重複編號也回報。
2. 將 `wms/receiving` 搬成 `inbound`，改成可記錄差異與分批上架。
3. 建立 `process-runtime` 的 `api` 與 `events`，完成 Events 模式的進貨。
4. 加入 `temporal`，讓同一份 E2E 在兩種模式通過。
5. 依下節判斷是否搬出貨。

## 是否搬出貨

以下都成立才搬：

- 加入一個新的進貨步驟時，兩種模式的推動程式都不用改。
- 出貨與取消的現有 E2E 情境都能用同一種規則表達。
- Temporal 模式的問題仍能從 Workflow history 看懂停在哪一步。

不成立時，出貨維持現況，`process-runtime` 只給進貨使用，或回頭重新選擇只留一種模式。
搬完出貨後，`orchestration-temporal-contract` 與 `orchestration-temporal-runtime` 才能刪除。

## 代價

- Events 模式要自己維護計時與排程，等於做一部分 Temporal 已有的功能。
- Temporal 模式不再是從上到下閱讀的流程，步驟要到規則裡看。
- 進貨多一次訊息往返，庫存會比上架晚一點增加，畫面要顯示「庫存更新中」。
- 規則有版本，修改流程時要顧到還在進行中的舊流程。

## 已決定

| 問題 | 決定 |
| --- | --- |
| 「進貨預告」與「進貨作業」是否分成兩個名詞 | 分開：進貨預告（Advance Shipping Notice）是貨主說會送什麼，進貨作業（Inbound Operation）是倉庫實際收了什麼 |
| Microservice 是否新增 `inbound-service` | 先不新增，由 `wms-service` 一起啟動，流程穩定後再獨立 |

## 待決定

| 問題 | 建議 |
| --- | --- |
| 模式設定名稱 `archone.fulfillment.orchestration-mode` | 試做期間沿用，搬出貨時再改成不限出貨的名稱 |

## 實作前要同步的文件

[ADR-0004](../adr/0004-dual-orchestration-drivers.md) 目前只要求兩種模式的結果相同，沒有要求共用規則；
[決策紀錄](../ddd/decisions.md)、[策略](../ddd/strategy.md)與 [Context map](../ddd/context-map.md) 仍寫著進貨留在 WMS／Inventory。
開始實作前要先更新，避免與本文件矛盾。
