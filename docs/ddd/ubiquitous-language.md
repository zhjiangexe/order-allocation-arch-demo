# Ubiquitous Language

更新日期：2026-12-27

同一個字在不同 context 可以有不同意思；跨 boundary 時必須使用 published contract 的語言，不直接傳遞內部
aggregate 或 persistence model。

## Current vocabulary

| 詞彙 | Context | 定義 | 不等於 |
| --- | --- | --- | --- |
| Tenant | Platform／Identity | 營運 Archone 的 3PL provider／legal organization | Owner |
| Owner／貨主 | Logistics Data／全域 identity | tenant 內委託 3PL 保管與履約的一方；ACL 與庫存的強制隔離維度 | tenant、Facility |
| Facility／設施 | Logistics Data | 上游指定的履約節點／倉庫 identity | 最細 Stock Location |
| Carrier／物流商 | Logistics Data | 替倉庫送貨的公司；記著它對包裝的要求：每一箱要不要填重量、同一張出貨單的多個箱子能不能共用一個物流單號。停用後新訂單不能再指定，已經收下的訂單不受影響 | Delivery Method（自己的車與貨主自取不是物流商） |
| Product／商品 | Logistics Data | 貨主的一款商品；溫層與是否有效期由底下所有規格共用 | SKU（實際開單、上架與出貨的單位） |
| SKU／規格 | Logistics Data | 商品底下可以單獨計算庫存的一種規格，例如紅色、500ml | Product |
| Product Record／商品異動紀錄 | Logistics Data | 每次新增或修改商品與規格的操作人、時間、改前與改後、原因；只能新增 | Stock Record（現有數量的改變） |
| Order | Ordering | 由 Ordering 管理生命週期的正式履約需求 | StockOperation、Shipment |
| Order Line | Ordering | Order 中一個 SKU 與數量的需求明細 | StockMove |
| Delivery Method／怎麼送 | Ordering | 訂單指定貨怎麼離開倉庫，下單必填：`CARRIER` 交給物流商（要指定哪一家）、`OWN_FLEET` 倉庫自己的車送、`OWNER_PICKUP` 貨主自己來倉庫取。出貨單建立時記下同一份，倉庫照做 | Carrier（哪一家物流商） |
| Allocation／配貨 | Inventory | 讓完整需求取得可用庫存，分成 Reservation 與 Location Assignment 兩步 | Picking |
| Reservation／保留 | Inventory | 收單時答應整張單的數量，還不決定從哪個儲位拿；狀態為 `RESERVED` | 指定儲位 |
| Location Assignment／指定儲位 | Inventory | 出貨單放行後，決定從哪些儲位的哪一批拿；狀態為 `ASSIGNED` | 揀貨 |
| Proposal | Inventory Allocation | 可丟棄、尚未提交的規劃結果 | committed reservation |
| Stock Operation | Inventory Movement | 同一 source unit、路線與 assignment policy 下的一組 moves | Outbound warehouse task |
| Stock Move | Inventory Movement | 某 SKU 從 source location 到 destination location 的搬運意圖 | 實際批次明細 |
| Stock Move Line | Inventory Movement | Move 對特定 Quant／批次的承諾與執行明細 | Order Line |
| Stock Quant | Inventory Balance | owner、location、SKU、入庫日與效期下的物化庫存餘額 | movement history、SKU 總池 |
| On hand | Inventory | Quant 目前實際在庫數量 | ATP |
| Stock Correction／庫存更正 | Inventory Movement | 現有數量、儲位或效期記錯時，改成實際情況並記錄原因 | 盤點（有計畫地清點一個範圍）、搬貨（貨真的移動了） |
| Stock Record／庫存異動紀錄 | Inventory Balance | 現有數量每次改變時的操作人、時間、改前與改後；只能新增 | Stock Move（貨從哪裡到哪裡） |
| Reserved | Inventory | 已被 Move Line 承諾、不可再次配置的數量 | 已揀貨 |
| Available／ATP | Inventory | `onHand - reserved`，再套用效期等 allocation 條件後的可承諾量 | 另一個持久化餘額 |
| Shipment | Outbound | 將已承諾需求帶入倉內出庫執行的工作單元 | 運送中的 parcel |
| Wave／波次 | Outbound | 一次放行的紀錄：誰、何時、選了什麼條件、放行哪些出貨單；寫入後不能修改 | 揀貨怎麼分組、整波的進度 |
| Release／放行 | Outbound | 把出貨單交給倉庫開始揀；以波次為單位，一次一批 | Unreserve（釋放庫存） |
| Unrelease／收回 | Outbound | 把已放行、還沒開始揀的出貨單退回待放行；以出貨單為單位，要填原因。儲位取消，數量仍然保留 | 取消訂單、Unreserve |
| Expedite／調到最前面 | Outbound | 讓一張還沒開始揀的出貨單排在最前面，要填原因 | Release Priority（下單時給的優先級） |
| Picking Work／揀貨工作 | Outbound | 一張出貨單要揀的全部，由一個人從頭揀到完；底下每一筆是一個 Pick Task（到哪個儲位、拿哪個商品、哪個效期、幾件） | Allocation、Wave |
| Picker／揀貨人 | Outbound | 現在負責這張揀貨工作的人；一個人手上同時只有一張還沒揀完的工作 | 確認某一筆的人（Picked By，接手後仍是原本的人） |
| Start Picking／開始揀貨 | Outbound | 人員按「開始」領取排最前面的一張揀貨工作；兩個人不會領到同一張 | Release（放行只是允許開始揀） |
| Confirm Pick／確認揀貨 | Outbound | 掃儲位、掃商品、核對數量（同儲位有不同效期時再確認效期）後確認一筆 Pick Task；掃不了要寫原因 | 包裝時的複核 |
| Take Over／接手 | Outbound | 把別人還沒揀完的揀貨工作改成自己揀，要填原因；已確認的部分照算 | Unrelease（收回會讓整張單退回待放行） |
| Packing／包裝 | Outbound | 把一張出貨單揀到的貨分進箱子。按「開始包裝」後才能建箱；裝箱的數量等於揀到的數量、物流商的要求都符合，才能完成 | Confirm Pick（揀貨時的掃描確認） |
| Carton／箱子 | Outbound | 包裝產生的一箱：箱號、內容、重量、物流單號。內容建好就不改，裝錯了移除再重新建；移除的箱子與原因都留著 | 揀貨時裝貨的容器、棧板 |
| Carton No／箱號 | Outbound | 系統給每一個箱子的編號，整個系統不重複，移除後也不重複使用；印在箱號標籤上 | Tracking No |
| Tracking No／物流單號 | Outbound | 物流商給的託運編號，是箱子的一項資料，可以之後再填。同一家物流商的同一個單號只能用在一張出貨單；同一張單的多個箱子能不能共用，看物流商的設定 | Carton No、External Order No |
| Dock Door／門口 | Outbound | 倉庫裡班車停靠、箱子上車前集中的地方；貼在門口的條碼就是門口代碼。停用後新的班車不能再使用 | Stock Location（門口不放庫存） |
| Outbound Load／班車 | Outbound | 一次載走的一批出貨單：同一種送法、同一家物流商，停在一個門口，有預計離開時間。一張出貨單同時只在一班車上，箱子不拆到兩班；換門口、改時間與移出都要寫原因。先開放加單與上車，停止加箱（`LOADING_CLOSED`）後等交接，確認交接（`HANDED_OVER`）後結束；沒有用到的可以取消 | Wave（一起放行去揀的單）、實際的車輛或司機 |
| Staging／集貨 | Outbound | 包裝完成後，把一張出貨單的箱子集中到班車的門口等著上車，掃箱號與門口確認；整張單都到了，出貨單變成已集貨（`STAGED`）。每座倉庫可以關閉，關閉時包裝完成就直接算已集貨；以放行當下的設定為準 | Handover（交給物流商） |
| Short-dated／不夠新鮮 | Inventory、Outbound | 還沒過期，但剩下的天數少於要求的「出貨時至少剩幾天」；可以給要求較低的訂單，已經揀好的要貨主同意照出 | Expired（過期：任何人同意都不能出） |
| Loading／上車 | Outbound | 把箱子從門口搬上班車，搬之前掃箱號。整張單到齊、沒取消、數量相符、沒過期、夠新鮮、物流單號沒重複才能上車，這些檢查不能關閉；不夠新鮮的貨要貨主同意照出；箱子不能只上一部分就出發 | Staging（放到門口）、Release（放行去揀） |
| Handover Manifest／交接清單 | Outbound | 一班車載走的每一張單與每一箱，停止加箱後印出來給司機或取貨人簽名 | 箱號標籤 |
| Handover／交接 | Outbound | 整班車的貨交給物流商、自己的司機或來取貨的貨主，之後不能取消。由人員確認，並記下簽收的人；確認後才扣庫存、訂單履約完成 | Delivered（收件人收到貨） |
| Fulfilled | Ordering | Ordering 已記錄 Order 履約責任完成 | Outbound Handover 狀態 |
| Cancellation Request | Fulfillment | 具 immutable identity、時間與原因的跨 context 協調請求 | 已取消 |
| Cancellation Process | Fulfillment／Events | 持久化的跨 context 取消協調狀態 | Order／Shipment 狀態 |
| Order Record／訂單操作紀錄 | Fulfillment（合併）；Ordering、Inventory、Outbound、Fulfillment 各記自己的事 | 一張訂單從建立到交運的每一步：做了什麼、時間、操作的人；申請取消另記原因。只能新增，時間由資料庫填入 | Stock Record（現有數量的改變）、Cancellation Process（取消協調目前的狀態） |
| Workflow Phase | Fulfillment／Temporal | durable workflow 的跨 context checkpoint | domain aggregate status |

## Target vocabulary

以下詞彙已作策略決策，但能力尚未全部實作：

| 詞彙 | Context | 定義 |
| --- | --- | --- |
| User／使用者 | Platform／Identity | 能登入 Archone 的人；不稱 Account，避免與計費帳戶混淆 |
| Role／角色 | Platform／Identity | User 的身分類別；目前有 Warehouse Staff、Owner Staff 與 System Support |
| Warehouse Staff／倉庫人員 | Platform／Identity | 3PL 自己的作業人員，可存取所有 Owner；不稱 Admin，因為不代表能管理系統 |
| Owner Staff／貨主人員 | Platform／Identity | 貨主公司的人員，只能存取 Owner Access 指定的 Owner；不稱客戶，避免與收件人混淆 |
| System Support／系統維運人員 | Platform／Identity | 查找系統問題的人員，可查看所有 Owner 與失敗訊息，但不能執行業務操作；不稱 Developer，因為那是職稱 |
| Owner Access／貨主權限 | Platform／Identity | Owner Staff 可存取哪些 Owner 的對應關係；可以不只一個 |
| Access Token／通行證 | Platform／Identity | 登入後取得、有期限的身分憑證；不包含 Role 與 Owner Access |
| Inbound Order／入庫單 | Inbound | 貨主要送來的貨，以及總共做到哪一步；預告是它還沒到倉的狀態，不另開預告單 |
| External Order No.／貨主單號 | Inbound | 貨主自己的單號；可以重複，因此不能用來識別入庫單；與訂單的 `externalOrderNo` 同義 |
| Arrival／到倉紀錄 | Inbound | 一車貨從到倉、驗收到上架；一張入庫單可以有多車。不稱到貨，避免與送到收件人混淆 |
| Accepted Quantity／良品數量 | Inbound | 驗收後可以上架的數量；尚欠只看良品，不良品不算收到 |
| Receiving Closure／結案 | Inbound | 決定不再等下一車；已到倉的車仍可做完，但不能重新開啟 |
| Putaway／上架紀錄 | Inbound | 同一 SKU、儲位、入庫日與效期的一次上架；每筆各自增加庫存，編號用來避免重複增加；不稱 Batch，避免與批號混淆 |
| Putaway Closure／提前結束 | Inbound | 某一車的剩餘良品無法上架時，填寫原因後不再上架；不等於結案 |
| Operational Product Profile | Logistics Data | SKU 的版本化倉儲作業屬性與硬限制，不取代 Owner ERP 的商業主檔 |
| Operational Service Profile | Service Policy | Owner 的服務等級、SLA、核准、分批與混放等版本化作業設定 |
| Order Submission | Order Fulfillment Operations | 尚待驗證／核准的履約申請；不形成正式 Order 或庫存承諾 |
| Submission Revision | Order Fulfillment Operations | 同一 submission 的不可變內容版本；新版本使舊核准失效 |
| Fulfillment Case | Order Fulfillment Operations | 一張正式 Order 的端到端營運案件，擁有 milestones、SLA、exceptions 與結案判定 |
| Required Milestone | Order Fulfillment Operations | policy 要求 Case 結案前必須觀察到的 owner-context fact |
| Exception Case | Fulfillment／future Work Management | 跨 context、需人工決策、威脅 SLA 或重試後仍阻塞的業務案件 |
| Return Case | Returns | handover 後逆向流程的獨立案件；連結原 Order／Shipment，但不重開 FulfillmentCase |
| Billable Activity | 3PL Billing | 由已發生作業事實衍生、可依 RateCard 計價的不可變活動 |
| Control Tower | Cross-context surface | projection、時間線、告警與工作入口；不是來源 truth context |

`FulfillmentUnit` 不是目前共同語言。業界沒有一致定義，現階段以 OrderLine、Shipment reference、StockOperation
與 milestone 表達；只有出現真正獨立的 identity 與 lifecycle 才重新建模。

## 命名規則

- 過去式 event 表示已發生事實，例如 `OrderPlaced`、`ShipmentHandedOver`。
- Command 使用意圖語言；command accepted 不等於 terminal fact。
- `release` 只指出貨單「放行」到現場；Inventory 把保留的庫存放掉叫 `unreserve`，貨物離倉叫 handover。
- `Delivered` 保留給未來 TMS／last-mile，不用來描述離倉。
- `Proposal`、partial assignment 或 soft hold 不得翻譯成 committed。
- 外部 contract 可以使用接收方理解的語言，但必須能由 owner context 的完整事實推導。
