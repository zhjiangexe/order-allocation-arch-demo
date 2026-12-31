# Allocation 操作台

使用既有 API 建單、查看配貨等待、補貨並追蹤到履約完成。
開啟後先登入；[示範帳號](../docs/operations/demo.md#一鍵啟動)由後端的 dev profile 建立。通行證只保存在目前分頁，
重新整理不需重新登入，關閉分頁後需要。過期時會蓋上登入頁，以同一帳號登入可繼續原本的操作；登出則清除畫面。
登入、登出與通行證集中在 `src/auth/session.ts`，其他程式一律以 `authorizedFetch` 呼叫 API。

右上角的貨主下拉選單決定操作範圍，各頁共用此貨主，頁內不必重選。
初次使用預選第一位貨主，同一分頁重新載入會記住選擇；已不存在的貨主會退回有效選項。
切換會清除舊篩選、詳情與表單。
選單只列出有權限的貨主。驗收、上架、更正庫存、新建訂單與 DLT 依角色顯示（`usePermissions`），真正的權限由後端檢查。

同一前端支援 Events 與 Temporal；
模式由後端啟動設定決定。範圍為 allocation 正常履約，不提供取消或手動倉庫操作。

只想開啟完整系統，請見[一鍵 demo](../docs/operations/demo.md)；主機與 IDE 開發見[本機開發](../docs/development/local-development.md)。

## 本機啟動

從 repository root 選擇一種模式：

```bash
# Events
ARCHONE_MANAGEMENT_PORT=28298 make dev-up

# 或 Temporal（包含本機 Temporal server）
ARCHONE_MANAGEMENT_PORT=28298 make dev-up-temporal
```

再啟動前端：

```bash
npm --prefix frontend ci
npm --prefix frontend run dev
```

開啟 http://localhost:28295 。標準 Compose management port 原為 28295，與 Vite 衝突，
所以上述命令將 management port 改為 28298；後端 API 仍為 28290。Vite 使用 strictPort，
埠被占用會直接失敗。已啟動後端時只需啟動前端；也可指定其他前端埠與後端：

```bash
ARCHONE_BACKEND_ORIGIN=http://localhost:28490 \
npm --prefix frontend run dev -- --port 28495
```

`make dev-up*` 會先執行獨立 migration，再啟動 app 並註冊 Debezium connector。只啟動資料庫與 Kafka
不足以推進流程。模式切換限制見 [部署說明](../docker/README.md)。
前端以 `/api` 相對路徑請求，由 Vite dev proxy 轉送；production hosting 需另提供對應代理及 SPA fallback。

| 指令（在 frontend 執行） | 用途 |
| --- | --- |
| `npm run dev` | 本機前端與 API proxy |
| `npm test` | 元件與 hook 測試 |
| `npm run typecheck` | TypeScript 檢查 |
| `npm run build` | 型別檢查與 production build |

## 功能頁面

| 路徑 | 操作與限制 |
| --- | --- |
| `/orders` 訂單 | 按「新建訂單」開啟視窗，填妥多 SKU 表單後「送出」或「取消」；最近 20 筆訂單、手動更新及「查看履約」。最晚離倉時間必填，依瀏覽器本地時區輸入；release priority 預設 0，範圍 0～100。「怎麼送」必選，列出沒有停用的物流商、自己的車與貨主自取，沒有預設值。成功後開啟詳情。 |
| `/inbound` 入庫管理 | 列出所有有權限貨主的入庫單，依進度分頁並以貨主單號搜尋；每一列提供最該先做的下一步。`/inbound/{id}` 顯示各車進度、上架與操作紀錄。不依頁首貨主篩選。 |
| `/allocations` 配貨佇列 | 查詢 `GET /stock-operations?state=CONFIRMED&limit=200&ownerId=...`，於目前貨主的已載入資料篩選倉別、來源及 SKU。提供手動更新、有效 ORDER／PRIMARY 訂單的履約入口，以及帶入數量的「建立入庫單補貨」。 |
| `/shipments` 出貨 | 選倉庫後分區列出待放行、已放行等待揀貨、揀貨中與待包裝的出貨單（待包裝的單可以直接點「包裝」），可再依貨主與出貨期限篩選待放行的單。勾選後放行（一次放行是一個波次）；收回與調到最前面要填原因。揀貨中的單顯示在誰手上與已揀幾筆，別人的單可以填原因接手。倉庫人員與系統維運人員才有這一頁，系統維運人員只能查看。不依頁首貨主篩選；貨主單號與怎麼送記在出貨單上，不必再向訂單查。清單不會自動更新，操作後或重新載入頁面才是最新。 |
| `/picking` 揀貨 | 選倉庫後按「開始揀貨」領一張出貨單，別人不會領到同一張；重新整理後找回同一張。畫面照儲位代碼的順序一次帶一筆：掃儲位、掃商品（條碼，沒有條碼掃規格編碼）、確認數量後送出；掃碼槍掃完儲位會自動跳到商品。那一格同一個商品有不同效期時要勾選確認效期；掃不了時勾「無法掃描」並寫原因。訂單取消後畫面要求停止揀貨。整張揀完再領下一張。只有倉庫人員有這一頁。 |
| `/packing` 包裝 | 選倉庫後列出揀完等待包裝與包裝中的出貨單，可用貨主單號搜尋。`/packing/{shipmentId}` 是一張出貨單的包裝：按「開始包裝」後建箱，填每箱裝幾件與箱數，內容相同的箱子一次建好（例如 960 件、每箱 12 件、80 箱）；重量以公斤輸入。物流單號可以之後再填。箱子的內容不能改，裝錯了勾選後填原因移除再重新建，移除的箱子收在「不再使用的箱子」，展開看得到。還不能完成的原因一次列出（數量不符、缺重量、物流單號重複；缺重量的箱子合併成一行）；都處理完才能按「完成包裝」。每個箱子按「紀錄」以視窗查看。`/packing/{shipmentId}/labels` 是箱號標籤的列印版面，一箱一張（箱號、第幾箱、收件資料、物流商與物流單號），用瀏覽器列印。只有倉庫人員有這一頁。 |
| `/stock` 庫存 | 沿用目前貨主，選倉別後列出所有儲位；SKU 彙總、展開批次、更正數量／儲位／效期，以及庫存異動紀錄。 |
| `/products` 商品 | 目前貨主的商品及 SKU；新增與修改，並查看異動紀錄。SKU 可以填條碼（可不填），同一個貨主不能重複。 |
| `/warehouses` 倉庫與儲位 | 列出全部倉庫；`/warehouses/{id}` 維護倉庫與它的儲位、門口，開或關集貨，並查看異動紀錄；修改、停用與開關都要填原因。關閉集貨只影響之後放行的出貨單。貨主人員沒有這一頁。不依頁首貨主篩選。 |
| `/owners` 貨主 | 列出全部貨主；新增、修改、勾選能使用的倉庫，並查看異動紀錄。貨主人員沒有這一頁。沒有任何貨主時也能使用。 |
| `/carriers` 物流商 | 列出全部物流商與每一家對包裝的要求（每一箱要不要填重量、多個箱子能不能共用一個物流單號）；新增、修改、停用，並查看異動紀錄。停用後新訂單不能再指定，已經收下的訂單不受影響。貨主人員沒有這一頁；系統維運人員只能查看。 |
| `/dead-letters` DLT 訊息 | 依原 topic 與 consumer group 查詢失敗訊息、錯誤與 payload；僅供查詢，不提供重送，也不依頁首貨主篩選。 |

佇列呈現等待中的庫存作業，不是精確缺口、全域排名或 FIFO blocker 查詢；最多顯示 200 筆，
本地篩選不能代表全部後端資料。
訂單與佇列 API 的可選 `ownerId` 會在筆數上限之前篩選，分別取目前貨主的最近 20 筆／等待 200 筆。
切換貨主後的舊回應與其他貨主的履約深連結不會用於目前畫面。配貨仍依後端政策執行；補貨不保證優先分給目前查看的訂單。
前序訂單阻擋的改善由使用者決定另案處理。

頁首載入貨主清單；各頁僅載入目前貨主的倉別與商品，再按倉別載入儲位、按商品載入 SKU。
請求數隨主檔成長；目前沒有新增扁平主檔 API。

建單與庫存欄位只有一個有效選項時會自動帶入，包含非同步載入與上下層連動；不會自動送出或查詢。
配貨篩選的「全部」仍保留，已選值與鎖定表單不改動。

各頁下拉選單使用共用 Select 元件，支援滑鼠、方向鍵、Home／End、輸入文字定位、Enter 選取與 Escape 關閉。
新建訂單送出期間不能關閉視窗；結果不明時取消只收起視窗，再按「繼續確認訂單」可恢復原資料。

## 查看履約與自動追蹤

Monolith 的 `GET /demo/orders/{orderId}/fulfillment` 組合 Order、StockOperation／movement／批次與 Outbound Shipment；
Temporal 模式另帶 Workflow state。取消 API `POST /orders/{orderId}/cancellation-requests` 尚未接入前端，
重試同一次取消請求時須原樣重送 `requestId`、`requestedAt` 與 `reason`，流程見[履約架構](../docs/architecture/fulfillment-orchestration.md#cancellation)。

詳情抽屜可由 URL 深連結恢復，按「關閉詳情」、Escape 或側邊欄外的遮罩即可關閉並回原頁。分區顯示訂單、庫存作業、movement／批次、Shipment
及技術資訊。狀態橫列列出訂單狀態，當前 `order.status` 使用綠色，滑鼠移入可看說明。
該狀態與整體履約完成指標不同，跨 Context 更新可能暫時有時間差。

整體完成會核對 Order `FULFILLED`、ORDER／PRIMARY 出庫作業 `DONE`、對應 Shipment
`HANDED_OVER_TO_CARRIER`，以及訂單、作業、Shipment 的關聯身分。
Events 與 Temporal 共用以上完成條件、提示與停止追蹤規則。
Temporal 協調階段、Outcome 與查詢狀況收在「流程協調技術資訊」，不覆蓋業務進度；Workflow 連結仍可直接開啟。
業務完成後即停止自動追蹤，Workflow 後續收尾可手動重新查詢或到 Temporal UI 查看。
僅有 `ALLOCATED` 表示已保留數量，仍須執行出庫與履約回寫。

- 開啟詳情立即查詢，前次請求結束後約 2 秒再次查詢，不重疊請求；列表與佇列不自動輪詢。
- 「暫停」停止後續排程，在途請求仍可完成。「重新整理」執行一次查詢，不解除手動暫停。
- 「繼續追蹤」重新查詢並依新結果判斷是否繼續；成功完成、未知狀態或外部取消會停止追蹤。
- 履約 API 查詢錯誤會停止並保留最後資料與更新時間；可手動重試。
- API 成功回傳但 Workflow `UNAVAILABLE` 時，仍更新本次業務資料，依共同業務條件繼續或停止追蹤。
- Workflow `NOT_FOUND` 不表示業務未完成，也不保證稍後一定啟動；只在技術資訊提示，追蹤仍依業務條件判斷。
- 分頁進入背景會取消在途請求並暫停，回前景僅於未手動暫停、未停止時恢復。
  關閉詳情或卸載會取消請求並清除排程。

## 入庫、更正與重試

庫存只從入庫單增加，流程是到倉、驗收、上架。缺貨的訂單、配貨佇列與庫存頁都可以「建立入庫單補貨」。
補貨會喚醒等待作業，因此可承諾量不一定增加。

- 到倉、上架與更正的編號在開啟視窗時產生，重送沿用同一個編號，不會重複入庫。
- 一次上架多個商品時逐筆送出；中途失敗後再按一次，只送還沒成功的。
- 「到倉並完成驗收」是兩個請求；到倉成功而驗收失敗時，再按一次會接著同一車。
- 有上架紀錄「庫存更新中」時，詳情在每次查詢結束約 2 秒後再查一次，全部完成就停止。
- 關閉已填寫的視窗要按兩次；關閉後以畫面上的最新數量重新開始。
- 紀錄上的使用者編號以 `GET /user-names` 換成姓名，查不到時顯示編號。

庫存列出該貨主的全部 SKU，沒有庫存的顯示 0；有庫存但主檔未找到的 SKU 也不隱藏。
批次展開保留過期資料，彙總數字如下：

| 欄位 | 計算 |
| --- | --- |
| 在手 | 全部批次 on-hand，含過期 |
| 已保留，還沒指定儲位 | 已答應給訂單、還沒決定從哪個儲位拿的數量 |
| 已指定儲位 | 全部批次 reserved |
| 可承諾 | 還能答應新訂單的數量；保留的貨過期而不夠時顯示「缺 N」 |
| 已過期 | 過期批次 on-hand |

建單重複的 ownerId＋externalOrderNo 回 409，不是回傳原訂單的冪等 API；
遇到結果不明時先查訂單，避免換新單號盲目重送。

## Temporal Workflow 連結

「查看履約」依後端 `orchestrationMode=temporal` 顯示「在 Temporal UI 查看 Workflow」，
於新分頁開啟 `order-fulfillment/{orderId}`；Events 不顯示。查詢不可用或 `NOT_FOUND` 時仍保留入口，
連結不代表 Workflow 已存在。

在 `frontend/.env.local` 設定（範本 [.env.example](.env.example)）：

```dotenv
VITE_TEMPORAL_UI_URL=http://localhost:28296
VITE_TEMPORAL_NAMESPACE=default
```

預設如上。隔離環境須改成對應 UI port／namespace。位址須為瀏覽器可存取的 HTTP(S) URL，
可包含反向代理路徑前綴；無效設定會顯示提示。這些是公開前端設定，不可放密碼。
修改後重啟 Vite，production 須重新 build；此設定只決定跳轉位址，不切換後端模式。

## 重現驗收

1. 在獨立模式環境準備未消耗的 UI fixtures，核對初始庫存。
2. 訂單頁建單並查看履約；有貨單等待出庫及回寫完成。
3. 缺貨單由配貨佇列建立入庫單補貨，完成到倉、驗收與上架後，重新查看同一筆履約。
4. 多 SKU 單先確認未部分預留，再補足不足 SKU；FEFO 單核對有效批各取 2、過期批未消耗。
5. Temporal 模式再確認 Workflow 成功終態並跳轉 Timeline。

自動化驗收以 [`e2e/spec/features`](../e2e/spec/features) 的 Events／Temporal scenarios 為準。
fixtures 使用 `ON CONFLICT` 不等於重置庫存；重跑請用全新 project／資料庫，不能把已消耗資料當初始值。
