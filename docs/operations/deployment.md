# 打包與部署

> Current · 指令皆從 repository root 執行。

[文件首頁](../README.md) · [專案首頁](../../README.md)

## 部署方式

| 組裝 | 履約模式 | 現況 |
| --- | --- | --- |
| Monolith | Events、Temporal | 單一 executable jar；提供 dev／stage／prod Compose 組裝 |
| Microservice | Events | 五個 executable jars；目前共用 PostgreSQL schema |

兩種組裝共用 `database/migrations`，啟動 app 前須完成獨立 migration／check。
SQL 不在 application jar 內；版本相容性與 CI/CD 關卡見[資料庫流程](../../database/README.md)。

原 V1–V32 history 與目前整理後的 SQL 不相容；請另建空白資料庫，或在確認資料可捨棄後重建開發環境。
`make demo-down` 會保留資料，down／up 不會轉換舊 history；不要用 `flyway repair` 取代 schema 遷移。

## Monolith

從 repository root 打包 executable jar：

```bash
(cd backend && ./gradlew :deployments:monolith:bootJar)
```

產物是 `backend/deployments/monolith/build/libs/archone-monolith.jar`。
`bootJar` 只打包；完成[本機開發](../development/local-development.md)的基礎設施、migration、topics／connector 與環境變數設定後，
可用以下指令替代 `bootRun`：

```bash
java -jar backend/deployments/monolith/build/libs/archone-monolith.jar --spring.profiles.active=dev
```

根目錄的 `Makefile` 是統一入口。開發環境會一併啟動 monolith、PostgreSQL、Kafka、
Kafka Connect，並註冊 Debezium Outbox connector：

```bash
make dev-up
make logs ENV=dev
make dev-down
```

stage／prod 使用同一份 image，但只啟動 monolith，資料庫、Kafka 與 Debezium 視為外部平台服務。
先從範本建立不進版控的環境檔並填入設定，再打包或部署 immutable image。
部署前須由獨立步驟完成 migration；`stage-deploy`／`prod-deploy` 只檢查 schema，成功才啟動 app。
CI 測試、環境核准與 migration 的順序見 [資料庫流程](../../database/README.md#部署關卡)。

```bash
cp docker/env/stage.env.example docker/env/stage.env
make package ENV=stage
make push ENV=stage
make stage-deploy
```

prod 對應 `docker/env/prod.env.example` 與 `make prod-deploy`。完整變數與部署責任請見
[`docker/README.md`](../../docker/README.md)。

### 升級到 V20

V19、V20 會改資料表、事件 topic 與事件名稱，新舊版本不能同時執行：

1. 停止收單，等進行中的訂單與取消都完成。
2. 確認 `event_outbox` 已全部送出，consumer lag 為 0，並處理完舊 topic 的 DLT；升級後畫面不再查詢舊 topic。
3. 停止所有舊版 app，執行 migration，再依 `scripts/ensure-kafka-dlts.sh` 建立新的 topic。
4. 啟動新版 app 後恢復收單。

舊 topic 是 `promising.allocation-events`、`promising.fulfillment-handoffs`、`wms.shipment-events`，確認不再需要後可自行刪除。
示範與開發環境可以直接清除資料重建。

### 升級到 V22

V21、V22 把配貨分成「保留數量」與「指定儲位」，新舊版本不能同時執行：

1. 停止收單，確認 `event_outbox` 已全部送出，consumer lag 為 0。
2. Temporal 模式：等所有履約流程完成或取消；新版無法接續舊流程。
3. 停止所有舊版 app，執行 migration，再啟動新版 app 並恢復收單。

Events 模式中，升級前已配好儲位的訂單不必先出完貨；升級後放行時會沿用原本的儲位。

### 升級到 V23

V23 只新增操作紀錄的資料表，不改既有資料。先執行 migration 再啟動新版 app；舊版 app 不寫這些表，可以在 migration 之後繼續執行到換版為止。

升級前建立的訂單沒有操作紀錄，畫面會說明「這張單在開始記錄前建立」；升級後才發生的步驟會照常記錄。

### 升級到 V24

V24 把庫存紀錄的「釋放庫存」從 `RELEASED` 改名為 `UNRESERVED`，新舊版本不能同時執行：舊版 app 寫入 `RELEASED` 會被資料庫拒絕，
取消訂單因此失敗。停掉舊版 app，執行 migration，再啟動新版。

紀錄筆數與內容不變，只有代碼名稱不同。

### 升級到 V25

V25 把波次改成「一次放行的紀錄」，並新增收回與調到最前面。資料表、兩個事件與 Temporal 流程的輸入都有變動，新舊版本不能同時執行：

1. 停止收單，確認 `event_outbox` 已全部送出，consumer lag 為 0。
2. Temporal 模式：等已放行的出貨單都做完交運或取消。流程多了「收回」的等待點，沒有用舊版留下的歷史驗證過能不能接著跑。
3. 停止所有舊版 app，執行 migration，再啟動新版 app 並恢復收單。

Events 模式中，升級前已放行的單不必先出完貨；升級後照常揀貨、交運。

migration 對既有資料的處理：

- 只排進波次、還沒放行的出貨單回到待放行，那些波次刪除；它們沒有放行過，不是放行紀錄。
- 放行過的波次保留。舊波次沒有放行的人；出貨期限條件是模擬程式當時填的值，照原樣保留。
- 波次與「波次放行了哪些出貨單」從此只能新增，修改與刪除會被資料庫拒絕。

### 升級到 V26

V26 是揀貨畫面之前的準備，欄位都是新增的，舊資料不需要人工處理：

- 出貨單新增貨主單號。既有出貨單由 migration 從訂單補上；找不到訂單的出貨單改填訂單識別碼。之後新建立的出貨單一定要讀得到訂單，讀不到會失敗並重試。
- 商品規格新增可不填的條碼，既有規格都沒有條碼。
- 揀貨任務新增要拿的效期。升級前已建立的揀貨任務沒有效期，也不會要求確認效期；升級前送出的儲位結果（事件與 Temporal 流程內的資料）沒有這兩項，照樣讀得進來。
- 「取消後自動放回」有自己的開關（monolith 為 `ORDER_PROMISING_AUTOMATIC_PUTBACK_ENABLED`，`wms-service` 為 `ARCHONE_AUTOMATIC_PUTBACK_ENABLED`），預設開啟。原本關閉倉庫模擬會連它一起關掉，現在不會。

新舊版本不能同時執行：舊版 app 建立出貨單時不會填貨主單號，會被資料庫拒絕。停止舊版 app、執行 migration、再啟動新版 app。

### 升級到 V27

V27 讓倉庫人員領單揀貨，欄位都是新增的，舊資料不需要人工處理：

- 揀貨工作新增由誰揀與開始時間。升級前已經開始的揀貨工作沒有揀貨人，開始時間用第一筆確認的時間補上；這種單要由人員在「出貨」頁接手才能繼續揀。
- 揀貨任務新增確認的人與無法掃描的原因，既有任務都是空的。
- 出貨單紀錄多「開始揀貨」與「接手揀貨」。倉庫模擬完成的出貨單也會多一筆「開始揀貨」，操作的人是系統。

新舊版本不能同時執行：舊版 app 開始揀貨時不會記開始時間，會被資料庫拒絕。停止舊版 app、執行 migration、再啟動新版 app。

## Microservice

### 打包

```bash
# 全部五個 executable jars
(cd backend && ./gradlew :deployments:microservice:bootJars)

# 只打包 Ordering，並指定此次產物版本
(cd backend && ./gradlew :deployments:microservice:ordering-service:bootJar -PserviceVersion=1.1.0)
```

各服務產物在 `backend/deployments/microservice/<service>/build/libs/`。
單獨打包時只編譯該服務與其 library dependencies，不需要打包其他服務。

| Service | 預設 port | 預設 jar |
| --- | --- | --- |
| `ordering-service` | 28880 | `archone-ordering-0.0.1-SNAPSHOT.jar` |
| `inventory-service` | 28881 | `archone-inventory-0.0.1-SNAPSHOT.jar` |
| `wms-service` | 28882 | `archone-wms-0.0.1-SNAPSHOT.jar` |
| `fulfillment-service` | 28883 | `archone-fulfillment-0.0.1-SNAPSHOT.jar` |
| `logistics-data-service` | 28884 | `archone-logistics-data-0.0.1-SNAPSHOT.jar` |

### 手動啟動

目前提供獨立 jar 與測試用 E2E 啟動；demo 的五服務 Docker／Compose 一鍵啟動、示範資料初始化
與前端 API 路由仍待下一階段。以下示範五個 JVM 沿用[本機開發](../development/local-development.md)第 1～3 步準備好的 dev 基礎設施。
請先停止使用同一資料庫／Kafka 的 monolith，讓這組環境只執行一種部署組合。
schema migration 對共用資料庫執行一次即可。

在每個服務 terminal，從 repository root 設定以下環境變數；這裡明確覆寫 microservice
原本的 DB 28891／Kafka 28892 預設值，改接本機開發的 dev ports：

```bash
export ARCHONE_DB_URL=jdbc:postgresql://localhost:28291/order_promising
export ARCHONE_DB_USERNAME=order_promising
export ARCHONE_DB_PASSWORD=archone-local-dev-only
export ARCHONE_KAFKA_BOOTSTRAP_SERVERS=localhost:28292
```

接著每個 terminal 選一條啟動，共五個 terminal；使用自訂版本時替換 jar 名稱：

```bash
java -jar backend/deployments/microservice/ordering-service/build/libs/archone-ordering-0.0.1-SNAPSHOT.jar
java -jar backend/deployments/microservice/inventory-service/build/libs/archone-inventory-0.0.1-SNAPSHOT.jar
java -jar backend/deployments/microservice/wms-service/build/libs/archone-wms-0.0.1-SNAPSHOT.jar
java -jar backend/deployments/microservice/fulfillment-service/build/libs/archone-fulfillment-0.0.1-SNAPSHOT.jar
java -jar backend/deployments/microservice/logistics-data-service/build/libs/archone-logistics-data-0.0.1-SNAPSHOT.jar
```

各服務的健康檢查是 `http://localhost:<port>/actuator/health`。例如：

```bash
curl -fsS http://localhost:28880/actuator/health
```

Fulfillment 預設向 `localhost:28880`、`28881`、`28882` 查詢 Ordering、Inventory、Outbound；
若更換服務位址，需同步設定 `archone.services.ordering`、`archone.services.inventory`、
`archone.services.wms`。`ARCHONE_PORT` 可覆寫單一服務的 HTTP port。
Microservice 僅支援 Events，不需要 Temporal；不會載入 monolith 的 dev seed。
健康檢查通過代表服務啟動，完整履約還需要主檔／庫存資料與事件流程驗證。

停止時在各 terminal 按 `Ctrl+C`，再以 `make dev-down` 停止共用基礎設施並保留 DB volume。
更多設定與組裝責任見 [Microservice 說明](../../backend/deployments/microservice/README.md)。
