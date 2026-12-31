# 獨立資料庫 migration

`database/migrations` 是 monolith 與目前共用 schema 的 microservices 唯一的 SQL 來源。
SQL 不打包進 application jar；一般應用程式不依賴 Flyway，也不在啟動時修改 schema。
系統還沒上線，目前每個模組一份直接建表的 SQL；要改資料表時怎麼做，見「上線前的規則」。

## 本機與 CI/CD 共用入口

需要 Docker Compose v2。runner 固定為 `flyway/flyway:11.14.1`，與目前 Spring Boot BOM 的測試版本一致。
連線資料由環境變數提供；密碼使用本機環境或 CI secret，不寫入 script／SQL。
例如連接 host 上的本機 PostgreSQL（runner 在 container 內，不能用 `localhost` 指向 host）：

```bash
export FLYWAY_URL=jdbc:postgresql://host.docker.internal:28291/order_promising
export FLYWAY_USER=order_promising
export FLYWAY_PASSWORD=order_promising # 僅供本機 demo
./scripts/migrate.sh info
./scripts/migrate.sh validate
./scripts/migrate.sh migrate
./scripts/migrate.sh check
```

| 指令 | 行為 |
| --- | --- |
| `info` | 顯示已套用與待執行版本 |
| `validate` | 執行前檢查已套用的 checksum／history，允許 pending migrations |
| `migrate` | 驗證後只執行尚未套用的 SQL；失敗回傳非零 exit code |
| `check` | 執行後／部署前檢查；pending、checksum 不符或超出這份 SQL 的版本都會失敗 |

入口不提供 `clean`、`repair` 或自動 baseline。`check` 只檢查 history，不會修改 schema，
也不能證明新舊程式的業務相容性；相容性須由 review 與整合測試確認。
Flyway 的預設 future-version 忽略規則已清除，參見
[官方 ignoreMigrationPatterns 說明](https://documentation.red-gate.com/flyway/reference/configuration/flyway-namespace/flyway-ignore-migration-patterns-setting)。

既有 Compose 環境可把 Compose options 傳給同一入口，使用該環境的 network 與連線設定：

```bash
./scripts/migrate.sh migrate --env-file docker/env/dev.env \
  -f docker/compose.yml -f docker/compose.dev.yml
```

`make dev-up`、`make demo-up`、E2E 與 perf 啟動腳本會先等待 DB，執行 migration／check，
成功後才啟動應用程式。直接 `bootRun` 或 `java -jar` 時，請先自行完成這個步驟。
microservice 使用同一入口，把連線改成其共用資料庫即可；整個 schema 只需執行一次。

## 部署關卡

```text
CI：隔離 DB migration 驗證 → build／unit／SIT → monolith 與 microservice E2E
CD：CI 通過的相同 revision → 環境核准／相容性確認 → migrate → check → deploy → health／smoke
```

`.github/workflows/database-and-deployments.yml` 實作 CI；E2E 沿用現有完整測試，不忽略失敗。
CI matrix 分別啟動 monolith（Events／Temporal）與五個 microservices（Events），
共用 Events 案例與 fixture；每組各自執行 migration，使用獨立測試 DB。

CD 平台與目標環境核准尚未設定，因此這裡不新增可操作正式資料庫的 workflow。
平台需將上述 CI jobs 設為必要檢查，通過後才提供 migration job 的目標 DB 憑證。
每個目標 DB 的 migration／deployment job 應序列執行，避免不同 release 交錯。
SQL、runner 設定與 application image 必須來自同一個已驗證的 revision；不要搭配任意工作目錄。

stage／prod 的 `scripts/deploy.sh up|deploy|restart` 只執行 `check` 後啟動服務，
不代替 CD 執行 migration。此檢查使用該環境的 application DB 連線，帳號需能讀取
`flyway_schema_history`；實際 migration 使用獨立 DDL 帳號，由 CI secret 提供 `FLYWAY_*`。
若 DB 已比目前 SQL 新，應取該環境的正確 release bundle，再確認服務相容性，不略過檢查。

共用 schema 的變更由所有受影響 context 一起 review。先新增可相容欄位／表格，部署新程式與完成
必要回填，再另一次移除舊欄位；破壞性變更另外安排核准、備份與恢復方案。
application rollback 不等於 schema rollback；本入口不自動回退 SQL。

## Schema 內容

每個模組一份 migration，直接建立最終的資料表，沒有 `ALTER`，也沒有搬舊資料的 `UPDATE`。
編號就是建立順序：後面的檔案可以參照前面的表。

| Migration | 模組 | 內容 |
| --- | --- | --- |
| `V1__create_messaging_tables.sql` | 共用的事件基礎設施 | Subscriber-aware Inbox 與含 headers 的 Outbox |
| `V2__create_logistics_data_tables.sql` | logistics-data | 貨主、倉庫、貨主可用的倉庫、物流商、商品、規格（含條碼），以及貨主、倉庫、物流商、商品的操作紀錄 |
| `V3__create_identity_tables.sql` | identity | 使用者帳號、角色、密碼雜湊，以及貨主人員能看的貨主 |
| `V4__create_ordering_tables.sql` | ordering | 訂單（含怎麼送與指定的物流商）、訂單明細、訂單的操作紀錄與取消申請紀錄；Logistics Data 來源 View |
| `V5__create_inventory_tables.sql` | inventory | 儲位、庫存餘額、配貨政策、StockOperation／Move、收貨冪等記錄、庫存的操作紀錄；交易結束時檢查的跨表限制；Ordering 來源 View |
| `V6__create_inbound_tables.sql` | inbound | 入庫單、到倉、驗收、數量調整、上架，以及入庫單的操作紀錄 |
| `V7__create_outbound_tables.sql` | outbound | 出貨單（含從訂單記下的貨主單號、怎麼送與物流商）、波次（放行紀錄）、揀貨工作與任務、交運、出貨單的操作紀錄；Ordering 來源 View |
| `V8__create_fulfillment_tables.sql` | fulfillment | Events 模式的取消流程 |

每個檔案裡的排法相同：資料表依參照順序排列，欄位、PRIMARY KEY、UNIQUE、CHECK 與 FOREIGN KEY 都寫在
CREATE TABLE 內，索引緊接在表後面；接著是 function 與 trigger，最後是 View。
「紀錄只能新增」的 function `reject_record_change` 定義在 V2，後面的模組直接使用。

## 需要的 PostgreSQL 擴充套件

V7（Outbound）使用 `btree_gist`：箱子的物流單號靠 exclusion constraint 保證「同一家物流商的同一個單號只出現在一張出貨單」。
Migration 會自己執行 `CREATE EXTENSION IF NOT EXISTS btree_gist`；它是 PostgreSQL 內附的擴充套件，官方 Docker image 已經帶著，
PostgreSQL 13 以後資料庫的擁有者就能安裝，不需要 superuser。使用雲端代管的資料庫時，先確認它允許這個擴充套件。

## 上線前的規則

系統還沒有需要保留資料的環境，所以：

- 要改資料表，直接改那個模組的建表檔，不新增 `ALTER` 的 migration。新的模組才新增檔案，編號接在最後。
- 改過的檔案 checksum 會變，既有的開發資料庫無法再套用，必須重建（見「既有開發資料庫」）。
- 有了需要保留資料的正式環境之後，這條規則作廢：已套用的檔案不再改寫，一律新增版本 migration，
  並照上面「共用 schema 的變更」的做法先相容、再移除。

## Seed

Migration 只建立 schema，不寫入任何業務資料。

Monolith dev profile 的 `DevSeedDataInitializer` 直接建立主檔、庫存、訂單與 StockOperation／Move。
主檔先於參照它的庫存與訂單建立，整批 seed 在同一個 transaction 內完成，讓交易結束時的檢查驗證最終一致性；
重跑不重複新增。`owner_allocation_policies` 是可選的貨主覆寫，未設定時使用 application 預設
`DISPATCH_DATE_FIRST`。

## 既有開發資料庫

合併或修改建表檔之後，既有資料庫的 Flyway history 與 SQL 對不上，`validate` 會失敗；
這不是升級路徑，不能以 `flyway repair` 解決。請使用空白資料庫，或確認資料可捨棄後重建：

```bash
make demo-down MODE=events   # 只停止服務，資料還在
docker volume rm archone-demo-events_postgres-data archone-demo-events_kafka-data archone-demo-events_temporal-data
make demo-up MODE=events
```

Kafka 與 Temporal 的資料要一起清掉，否則會留下指向舊資料的事件與流程。Temporal 模式把指令裡的 `events` 換成 `temporal`。
`make dev-up` 的開發環境做法相同，volume 名稱以 `docker volume ls` 為準。

## 驗證

這一版是把原本的 V1–V27 合併而成。合併時在獨立的 PostgreSQL 16 分別套用原 V1–V27 與新的 V1–V8，
`pg_dump --schema-only --no-owner --no-privileges` 排除隨機的 restrict token 後完全一致，兩邊也都沒有資料。
比對涵蓋 48 張表、53 個額外索引（不含 PK／UNIQUE 自帶索引）、2 個 View、10 個 function 與 26 個 trigger；
欄位順序、nullable、default、索引、外鍵刪除策略與業務限制都沒有改變。原本的檔案可由 Git 查閱。

若本機曾編譯舊 migration，先執行 `./gradlew :deployments:monolith:clean :deployments:deployment-support:clean` 清除舊的 build resources，
避免舊 SQL 殘留在輸出目錄；此命令只清編譯產物，不會清資料庫。

從 repository root 執行獨立 runner 的驗證（空 DB、重跑、checksum 失敗、版本不符，以及只套用到 V7 的資料庫補上 V8）：

```bash
./scripts/verify-migrations.sh
```

測試使用獨立 Compose project 與 tmpfs PostgreSQL，結束後清除本次容器，不使用開發資料庫或 volume。
Gradle 測試只將相同 SQL 放進 SIT／test fixture resources；monolith SIT 可透過測試專用 Flyway
auto-configuration 初始化 DB，microservice fixture 在啟動 application 前明確執行 Flyway。

從 backend 執行：

```bash
./gradlew :deployments:monolith:test :deployments:monolith:sit
```

`DatabaseFoundationIntegrationTest` 驗證新版 migration 套用、Flyway 重跑無變更與 canonical metadata。
各 schema／persistence／transaction SIT 繼續驗證最終業務約束；`DevSeedDataIntegrationTest` 驗證 seed
資料一致性與重跑。只服務歷史升級的 checksum guard 與分階段回填測試已移除。
