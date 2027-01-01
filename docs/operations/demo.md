# 啟動示範系統

> Current · 指令皆從 repository root 執行。

[文件首頁](../README.md) · [專案首頁](../../README.md)

## 一鍵啟動

先啟動 Docker（含 Compose v2），選擇一種履約模式：

```bash
make demo-up MODE=events
# 或
make demo-up MODE=temporal
```

簡寫為 `make demo-events`、`make demo-temporal`；未指定 `MODE` 時預設 `events`。
兩組環境可同時執行，使用不同的 ports 與資料 volumes。

指令會在容器中建置目前工作目錄的後端，並以 Node.js 執行前端；主機不需安裝 JDK 或 Node.js。
首次執行需要下載 images 與依賴。後端使用 dev profile，會初始化示範主檔；倉庫作業由你在畫面上操作，不會自動往下走。

啟動順序：

1. 啟動 PostgreSQL、Kafka、Kafka Connect、Kafka UI 與 Schema Registry；Temporal 模式另外啟動 Temporal。
2. 執行獨立 migration 與 schema check。
3. 建置並啟動後端、前端，等待健康檢查通過。
4. 初始化 Debezium Outbox connector 與示範 event schema，確認 connector 為 `RUNNING`。

看到「簡報環境已就緒」後，開啟下表的操作台並登入。

| 帳號 | 角色 |
| --- | --- |
| `warehouse` | 倉庫人員 |
| `owner-a`、`owner-b` | 甲、乙貨主的人員 |
| `support` | 系統維運人員 |

密碼都是 `archone-demo`。這些帳號只在 dev profile 建立。

## 服務位址

| 服務 | Events | Temporal |
| --- | --- | --- |
| **ALLOCATION! 操作台** | http://localhost:28695 | http://localhost:28795 |
| 後端 API | http://localhost:28690 | http://localhost:28790 |
| Kafka UI | http://localhost:28697 | http://localhost:28797 |
| Temporal UI | 不啟動 | http://localhost:28796 |
| PostgreSQL | localhost:28691 | localhost:28791 |
| Kafka | localhost:28692 | localhost:28792 |
| Kafka Connect | http://localhost:28693 | http://localhost:28793 |
| Temporal gRPC | 不啟動 | localhost:28794 |
| Management | http://localhost:28698 | http://localhost:28798 |
| Schema Registry API | http://localhost:28699/apis/ccompat/v7 | http://localhost:28799/apis/ccompat/v7 |

前端會代理到同組後端，Temporal 連結也指向同組 UI，不需修改 `frontend/.env.local`。
示範環境的 Temporal Activity 會在呼叫 use case 前等待約 3 秒。

## 操作台能做什麼

| 頁面 | 用途 |
| --- | --- |
| 入庫管理 | 建立入庫單、記錄到倉、驗收、上架，處理庫存沒加上的上架，並查看操作紀錄；不分貨主一起列出 |
| 訂單 | 建立多 SKU 訂單並選擇怎麼送、查看最近訂單、開啟履約詳情 |
| 配貨佇列 | 查看等待中的庫存作業、依條件篩選並建立入庫單補貨 |
| 出貨 | 一座倉庫待放行、已放行等待揀貨、揀貨中與待包裝的出貨單；放行、收回、調到最前面，以及接手別人揀到一半的單。下方的「班車」開班車、把同一種送法的單排進去、換門口，並看得到每班車還沒包、還沒到門口、已到門口與已上車的單。倉庫人員與系統維運人員才有這一頁，不分貨主一起列出 |
| 揀貨 | 領一張出貨單，照畫面到儲位掃儲位、掃商品、確認數量，整張揀完再領下一張。只有倉庫人員有這一頁 |
| 包裝 | 把揀完的出貨單裝箱：內容相同的箱子一次建多箱，填重量與物流單號，裝錯了移除再重新建，完成後列印箱號標籤。只有倉庫人員有這一頁 |
| 集貨 | 掃箱號看要放到哪個門口，放好後掃門口；整張單的箱子都到了，出貨單變成已集貨。只有倉庫人員有這一頁 |
| 上車 | 選班車後掃箱號上車；有問題的單說明原因，可以整張移出。停止加箱後印交接清單，填司機或取貨人，再確認交接。只有倉庫人員有這一頁 |
| 放回 | 訂單取消時已經拿走的貨：先回報找到貨，訂單就取消完成；再掃儲位與商品放回去，貨才能重新賣。放不回去的寫原因，繼續不能賣。只有倉庫人員有這一頁 |
| 庫存 | 查看一個倉庫所有儲位的在手、已保留、已指定儲位、可承諾與過期數量；更正儲位或效期，數量不對時要求複查，並查看異動紀錄 |
| 複查 | 列出數量不對、暫時停用的儲位，以及為什麼（揀貨時缺貨、取消的訂單沒放回、有人回報）。倉庫人員到架上數好的和壞的各幾件，畫面不顯示帳上數量；差 5 件以內直接更正並解開，差太多要由另一位倉庫人員或貨主人員確認，也可以退回重數 |
| 商品 | 目前貨主的商品與 SKU；新增與修改，並查看異動紀錄 |
| 倉庫與儲位 | 新增與修改倉庫和它的儲位、門口，開或關集貨，並查看異動紀錄；第一個儲位建好後，這座倉庫才能收貨與出貨。示範資料的北部倉有 `DOOR-1`、`DOOR-2` 兩個門口，其他倉庫各有 `DOOR-1` |
| 貨主 | 新增與修改貨主，勾選能使用的倉庫，並查看異動紀錄；還沒有儲位的倉庫不能勾選 |
| 物流商 | 新增、修改與停用物流商，設定每一箱要不要填重量、多個箱子能不能共用一個物流單號，並查看異動紀錄 |
| DLT 訊息 | 依 topic／consumer group 查詢失敗訊息與 payload |

可先查看庫存，再建立訂單，從「查看履約」追蹤目前走到哪一步。
下單要選「怎麼送」，沒有預設值；選單列出沒有停用的物流商，加上「自己的車」與「貨主自取」。履約詳情與「出貨」頁都會顯示選了什麼。
示範資料有三家虛構的物流商，示範訂單都指定迅捷貨運；完成包裝時會檢查重量與物流單號的要求：

| 物流商 | 代碼 | 每一箱的重量 | 多個箱子的物流單號 | 狀態 |
| --- | --- | --- | --- | --- |
| 迅捷貨運 | `SWIFT` | 要填 | 每一箱各一個 | 啟用 |
| 環島物流 | `ISLAND` | 不用填 | 可以共用一個 | 啟用 |
| 舊線快遞 | `OLDLINE` | 不用填 | 每一箱各一個 | 停用，下單時選不到 |

庫存不足時，從缺貨的訂單按「建立入庫單補貨」，再依序到倉、驗收、上架；上架送出後庫存才會增加。
右上角貨主選單是操作範圍選擇。貨主人員只看得到自己的貨主；貨主人員可以建立入庫單，只有倉庫人員能到倉、驗收、上架、更正庫存與去數要複查的儲位，只有系統維運人員看得到 DLT 訊息，完整權限見[規格](../architecture/authentication.md)。貨主人員看不到「倉庫與儲位」、「貨主」和「物流商」頁，系統維運人員只能查看。入庫管理、出貨、揀貨、包裝、集貨、上車、放回、複查、倉庫與儲位、貨主、物流商與 DLT 頁面不受貨主選單影響。
內建的訂單 `SEED-A-0001`、`SEED-A-0002` 只用來展示庫存被保留的樣子，沒有出貨單，不會出現在「出貨」頁；要走出貨流程請自己下一張新訂單。
下單後訂單停在待放行，要由倉庫人員一步步做完：

1. 「出貨」頁勾選並放行。
2. 「揀貨」頁按「開始揀貨」，照畫面掃儲位、掃商品、確認數量。
3. 「包裝」頁裝箱並填重量，完成後列印箱號標籤。
4. 「出貨」頁下方開一班車，把單排進去。
5. 「集貨」頁掃箱號與門口。
6. 「上車」頁掃箱上車、停止加箱、印交接清單，再確認交接。確認後才扣庫存，訂單履約完成。

不想操作倉庫、只看訂單自己走完時，啟動前設定 `ORDER_PROMISING_WMS_SIMULATION_ENABLED=true`：出貨單建立 10 秒後由系統放行並做到交運。

沒有掃碼槍時直接輸入：儲位輸入儲位代碼（示範資料的北部倉是 `WH-NORTH/Stock`，大小寫都可以），商品輸入條碼或規格編碼，箱號照標籤上的 `CTN…`，門口輸入門口代碼（例如 `DOOR-1`）。示範資料裡甲貨主的 `SKU-AVAILABLE` 條碼是 `2000000000213`，
`SKU-PARTIALLY-RESERVED` 沒有條碼，要輸入規格編碼。
已經揀了貨的單被取消時，訂單會停在「取消中」，要到「放回」頁按「找到了」才會變成已取消；再把貨掃回儲位後才能重新賣。一件都還沒拿的單直接取消。
在訂單詳情按「取消訂單」並填原因即可取消，交接後不能取消。手動倉庫操作目前有放行、收回、調到最前面、揀貨、包裝、集貨、上車、交接與放回。欄位、重試與自動追蹤行為見[前端操作說明](../../frontend/README.md)。

## 停止、重建與資料保存

```bash
make demo-ps MODE=events       # 查看狀態
make demo-logs MODE=events     # 查看日誌，Ctrl+C 離開
make demo-restart MODE=events  # 重建並啟動目前的程式碼
make demo-down MODE=events    # 停止服務，保留資料
```

Temporal 環境使用相同指令，將 `MODE` 改成 `temporal`。
Compose project 固定為 `archone-demo-events` 與 `archone-demo-temporal`，兩組的資料庫、Kafka、Temporal 資料各自保存。
重新啟動會沿用資料；切換展示模式時開啟另一組操作台，訂單不會移轉到另一個 driver。
兩組 demo 也與 `make dev-up` 的開發環境分開。

## 啟動失敗時

先用 `make demo-ps`、`make demo-logs` 找出未就緒的服務；修正後重跑 `make demo-up`。
固定連接埠被占用時，先確認並停止占用程式，或使用另一組隔離環境。
若 migration 回報版本或 checksum 不符，依[資料庫流程](../../database/README.md)處理既有資料庫；停止再啟動不會重置 history。

此入口使用 Vite dev server，供本機展示。正式部署見[打包與部署](deployment.md)。
Temporal 模式仍透過 Kafka／Outbox 傳遞業務事件；兩種 driver 的責任與切換限制見[履約架構](../architecture/fulfillment-orchestration.md)。

## 首頁截圖

專案首頁使用 `docs/images/` 下的實際操作台截圖，擷取自本機 Events demo。
更新畫面時先啟動系統，待頁面資料載入完成後擷取；使用示範資料並保留原始畫面。
