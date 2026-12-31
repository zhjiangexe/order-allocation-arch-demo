# AGENTS.md instructions

## Language

- Unless the user explicitly requests another language, respond in Traditional Chinese (zh-TW).
- Keep code, command names, file paths, API names, and error messages in their original language.

## Java formatting

- Java formatting is defined by Palantir Java Format with a 120-column width.
- After modifying Java files, run `cd backend && ./gradlew spotlessApply`.
- Before committing Java changes, run `cd backend && ./gradlew spotlessCheck`.

## ID generation

- 產生 UUID 一律用 `com.flowzati.archone.foundation.identity.IdGenerator.nextId()`（UUIDv7），不要呼叫 `UUID.randomUUID()`。
- 測試程式（unit test、SIT、fixture）也一樣：測試資料的 ID 要和正式環境是同一種。固定值的 `UUID.fromString("…")` 不受影響。
- bounded context 的正式程式由架構規則 BC-63 檢查；整個後端（含測試與共用模組）由 `./scripts/verify-architecture.sh` 檢查。`architecture-rules` 裡故意違規的 fixture 是唯一例外。

## Database migrations

- 系統還沒上線：要改資料表，直接改 `database/migrations` 裡那個模組的建表檔，不要新增 `ALTER` 的 migration；新的模組才新增檔案。
- 改完用 `./scripts/verify-migrations.sh` 驗證，並告訴使用者既有的開發資料庫要重建（做法見 `database/README.md`）。
- 有正式環境之後這條作廢，改回「只新增版本 migration」；以 `database/README.md` 的「上線前的規則」為準。

## Integration Event boundaries

- Application／Domain business code不得直接依賴 versioned Integration Event contract、
  `IntegrationEventPublication` 或 `IntegrationEventPublisher`。
- 由 business state transition 產生的 outbound event 使用：
  `Application Event → application.port.*Publisher → infrastructure.messaging.*IntegrationEventAdapter`。
- Application Event 使用已發生事實的過去式名稱；Publisher port 一次接收一個完整 event。
- 同一個完整 Application Event 可以由一個 Adapter 原子轉成多個、面向不同 audience 的 Integration Event；
  不要只為了不同外部表示，讓 Usecase 重複發布多個 Application Event。所有 publication 仍須在原 business
  transaction 內同步交給 `IntegrationEventPublisher`。
- 跨 bounded context 的複雜語意轉換可抽成 `infrastructure.messaging.*Translator`；Translator 必須是純轉換，
  不查資料庫、不修改 Domain、不直接發布。簡單一對一 mapping 留在 Adapter。
- 收到 Integration Event 後必須產生另一個 Integration Event 時，Consumer 只把 versioned contract 與必要的
  correlation identity 轉成 normalized command；Usecase 在同一 transaction 內透過 Application Event 與
  Publisher port 發布結果。不得讓 Consumer 自行編排 Usecase Result 到 outbound publication。
- `IntegrationEventPublisher` 只由 `*IntegrationEventAdapter` 或 shared messaging infrastructure 使用；bounded
  context 不得直接呼叫 `MessageProducer`。
- Adapter 名稱描述直接銜接的 Integration Event boundary，不使用 Outbox、Kafka、JDBC 等可替換的下層傳輸
  機制命名。
- 上述邊界與 layer 依賴方向由 `backend/archone-framework/architecture-rules` 的 `BoundedContextArchitectureRules`
  以 ArchUnit 強制驗證。每條規則有編號（`BC-xx`），理由與正確做法見該模組的 `README.md`。每個 bounded context
  以 `*SharedBoundaryArchitectureTest` 套用；新增 bounded context 時一併加上這個測試（monolith 的
  `BoundedContextArchitectureTest` 也會自動找出新 context 並檢查）。
- 被架構測試擋住時，依 `backend/archone-framework/architecture-rules/README.md` 的「被規則擋住時」判斷：先改程式；確定需要放寬規則時，停下來說明理由，交給人決定，不得排除類別、放寬條件或停用測試。
- 架構規則與排版的快速檢查：`./scripts/verify-architecture.sh`（約 20 秒）；pre-push hook 與 CI 都使用它。新 clone 執行
  `git config core.hooksPath .githooks` 啟用 hook。
