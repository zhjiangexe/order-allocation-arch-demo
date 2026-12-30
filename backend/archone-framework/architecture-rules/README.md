# architecture-rules

所有 bounded context 共用的 ArchUnit 規則。測試失敗時，錯誤訊息開頭的編號（例如 `[BC-08] inventory｜…`）對應下表；
先看「為什麼」，再照「正確做法」修，**不要放寬規則**。

## 規則如何被執行

| 測試 | 位置 | 作用 |
| --- | --- | --- |
| `BoundedContextArchitectureRulesTest` | 本模組 | 每條規則都有一個「故意違規」的 fixture，證明規則真的會擋；另有合規 fixture 證明不會誤擋 |
| `*SharedBoundaryArchitectureTest` | 每個 context 自己的模組 | 改該 context 時最快的回饋；延後處理的規則在這裡以 freeze 檢查 |
| `BoundedContextArchitectureTest` | `deployments/monolith` | 自動找出所有 context（有 `application` 套件的頂層套件），新 context 即使忘了加自己的測試也會被檢查 |

以上三組（加上各 context 自己的 `*ArchitectureTest`）可以單獨執行：在 `backend` 執行 `./gradlew architectureTest`，
約 20 秒。三個地方都經過同一支 `scripts/verify-architecture.sh`（排版檢查＋`architectureTest`）：

| 時機 | 做法 |
| --- | --- |
| 推送前 | `.githooks/pre-push`：這次推送有 `backend/` 變更時執行，沒過就不推。每個 clone 執行一次 `git config core.hooksPath .githooks` 啟用；單次跳過用 `git push --no-verify` |
| CI | 第一個 Gradle 步驟先跑這支腳本，架構違規在完整 build 之前就失敗 |
| CI 完整 build | `./gradlew build` 的 test 階段仍包含同一批測試 |

## 規則對照表

套件寫法：`<base>` 是 context 根套件（例如 `com.flowzati.archone.inventory`）；`..` 表示中間可以有模組名稱，
所以 `inventory.movement.application` 與 `ordering.application` 都適用同一套規則。

| 編號 | 規則 | 為什麼 | 正確做法 |
| --- | --- | --- | --- |
| BC-01 | `domain` 只能依賴 JDK（`java.*`）、`foundation`、`domain-contract` 與 `domain` | 業務規則要能脫離框架與流程單獨測試與理解；用「只能依賴」寫法，Spring、JPA、messaging，以及 `bootstrap`、`api` 這些層都自動排除 | 需要外部資料或技術能力時，由 application 先取得再傳給 domain |
| BC-02 | `application` 在 context 內只能依賴 `application`、`domain` | 業務流程不應知道是誰呼叫它、資料存在哪裡 | 在 `application.store`／`application.port` 定義介面，由 infrastructure 實作 |
| BC-03 | `entrypoint` 在 context 內只能依賴 `entrypoint`、`application`、`domain` 與 context 對外的 `api` | 入口只負責轉換輸入並呼叫 Usecase，不直接碰資料庫或外部系統 | 改呼叫 Usecase |
| BC-04 | `infrastructure` 在 context 內只能依賴 `infrastructure`、`application`、`domain` | 技術實作不應反過來依賴入口的請求格式 | 共用的資料放到 application（Command／Result） |
| BC-05 | 只有 `entrypoint.messaging`、`infrastructure.messaging`、`bootstrap` 可以使用版本化的 Integration Event contract 與 messaging 框架 | 對外訊息格式會改版；只有 messaging 邊界認得它，業務程式只認自己的 Application Event，persistence、REST、Temporal 也不碰對外格式 | 發布 Application Event，交給 `application.port.*Publisher`，由 `infrastructure.messaging` 的 Adapter 轉成 contract |
| BC-06 | 只有 `infrastructure.messaging` 的 `*IntegrationEventAdapter` 可使用 `IntegrationEventPublisher` | 對外發布只有一個出口，才能保證格式轉換與交易一致 | 新增或擴充對應的 `*IntegrationEventAdapter` |
| BC-07 | 不得直接使用 `MessageProducer` | 直接送訊息會繞過 outbox，交易回滾時訊息照樣送出 | 透過 `*IntegrationEventAdapter` → `IntegrationEventPublisher` |
| BC-08 | `*IntegrationEventAdapter` 必須在 `infrastructure.messaging`、實作 `application.port.*Publisher`、並呼叫 `IntegrationEventPublisher` | 讓「業務事件 → 對外訊息」的轉換點固定且可找 | 依此三點補齊；不發布的類別不要用這個字尾 |
| BC-09 | `*IntegrationEventAdapter` 不得以 Outbox、Kafka、JDBC 命名 | 名稱描述業務邊界，傳輸方式可替換 | 以事件邊界命名，例如 `StockOperationAssignedIntegrationEventAdapter` |
| BC-10 | `infrastructure.messaging` 的 `*Translator` 在 context 內只能依賴 `application.event`、`application.enums`、`domain` | Translator 是純轉換，才能單獨測試、不帶副作用；不能用 store、port、Usecase，發布則另由 BC-06、BC-07 限制 | 需要查資料時，由 Usecase 先查好放進 Application Event |
| BC-11 | 只有 `infrastructure.messaging` 可以建立 `IntegrationEventPublication` | 對外事件只能由 Integration Event Adapter／Translator 產生；狀態改變與發布在同一交易內，由 Usecase 經 Publisher port 負責 | Consumer 只轉成 Command 呼叫 Usecase；Usecase 發布 Application Event |
| BC-12 | `application.port.*Publisher` 的每個方法只能收一個參數，而且是 `application.event` 的 Application Event | 一次發布一個完整的已發生事實；不直接發布 Usecase 的 Result，也不把事件拆成零散欄位 | 建一個過去式命名的 Application Event record 傳進去 |
| BC-13 | 同一模組內的 domain 子套件（`aggregate`、`entity`、`valueobject`…）不得循環依賴 | 循環代表分類錯誤，例如 value object 反過來知道 aggregate | 依 DDD 分類由外往內依賴：aggregate → entity → valueobject |
| BC-14 | 同一 context 內的模組之間不得循環依賴 | 循環讓模組無法單獨理解與修改 | 找出被雙方共用的型別，移到真正擁有它的模組，並保持單向依賴 |
| BC-15 | 每個類別都必須在 `domain`、`application`、`entrypoint`、`infrastructure`、`bootstrap` 之下，或在 context 最上層的 `api` | 不屬於任何一層的類別不受上述規則保護 | 依職責放進對應的 layer；`api` 只用於對外公開的 `*-api` 模組 |

### 各套件的角色與命名（BC-16～BC-35、BC-46～BC-50）

分類以 DDD 戰術分類為骨幹（aggregate／entity／valueobject／service／policy），再加上「enum 一律放
`enums`」這個專案慣例；後者不是 DDD 的要求。Domain 類別依下列順序判斷，第一個符合的就是它的位置：
enum → `enums`；有身分且為主體 → `aggregate`；隸屬主體的身分物件 → `entity`；無身分、以內容相等 →
`valueobject`；無狀態計算 → `service`；具名可替換的業務規則 class → `policy`；都不符合時先討論，不要另開套件。

| 編號 | 規則 | 為什麼 | 正確做法 |
| --- | --- | --- | --- |
| BC-16 | Domain 類別只能放在 `aggregate`、`entity`、`valueobject`、`enums`、`service`、`policy` | 固定的分類才能一眼看出角色；`type`、`error` 這類依形狀分的套件會變成雜物堆 | 依上面的判斷順序選一個 |
| BC-17 | Domain／application 的 enum 必須是獨立檔案，放在同層 `enums`；`enums` 只能放 enum | enum 是固定選項，與有內容的值不同；分層放才不會讓 domain 依賴 application | `domain.enums` 或 `application.enums`；寫在其他類別內部的 enum 要拆出來 |
| BC-18 | `domain.valueobject` 只能是 record，或 final class＋全部欄位 final＋覆寫 `equals`／`hashCode` | Value object 以內容決定相等、建立後不可改 | 優先用 record；需要隱藏內部表示時用 final class |
| BC-19 | `domain.service` 不得有子套件 | 介面與實作放一起，才看得出有哪些做法 | 不開 `impl`，實作直接放在 `domain.service` |
| BC-20 | 類別名稱不得以 `Impl` 結尾 | `Impl` 沒有說明實作的做法或技術 | 用做法命名（`PriorityCapacityWavePlanner`），store 實作用 `*StoreAdapter` |
| BC-21 | `domain.service` 的實作名稱＝做法描述＋介面名稱，且欄位全部 final | 名稱說明是哪一種做法；domain service 是無狀態計算 | 例如 `WavePlanner` → `PriorityCapacityWavePlanner` |
| BC-22 | `domain.service` 的實作只能由 `infrastructure.configuration` 引用 | 換做法時只改組裝一處；其他程式依賴介面 | 在 `infrastructure.configuration` 建立實作，其他地方注入介面 |
| BC-23 | `domain.service` 的每個介面都至少有一個實作 | 沒有實作的介面是空殼 | 補實作，或刪掉介面 |
| BC-24 | `application.store` 只能放以 `Store` 結尾的純介面 | 資料存取的契約與實作分開，application 不知道資料存在哪裡 | 實作放 `infrastructure.persistence.*.store` |
| BC-25 | `application.invocation` 只能放 `*Command`／`*Query` record，或被它們欄位使用的組成 record | 輸入型別集中且不可變；明細行（例如 `MovementLine`）屬於指令的一部分 | 不被任何 Command／Query 使用的型別，放到它真正的角色套件 |
| BC-26 | Entrypoint 類別只能放在 `rest`、`messaging`、`temporal`、`schedule`、`event` | 依觸發來源分資料夾，一眼看出程式從哪裡被呼叫 | 依觸發來源放；同一 context 內的 Application Event 入口放 `event`；不要放在 entrypoint 根或另開 `consumer` |
| BC-27 | `entrypoint.rest` 根只放 `@RestController` 的 `*Rest`；`rest.request` 只放 `*Request` record；`rest.response` 只放 `*Response` record | 控制器、請求格式、回應格式分開，HTTP 介面一目了然 | 依角色放進三個位置；HTTP 狀態碼的判斷寫在 Response 的方法裡 |
| BC-28 | `entrypoint.messaging` 只放 `*EventConsumer` 與每個模組唯一的 `*EventSubscriptions`（只能有常數） | 每個模組的 Inbox 訂閱名稱集中一處；這些**值**寫進去重紀錄，永遠不能改 | 新訂閱加進該模組既有的 `<Module>EventSubscriptions` |
| BC-29 | `entrypoint.schedule` 只放 `*Scheduler` | 資料夾表觸發來源、字尾表角色 | 排程入口命名為 `*Scheduler` |
| BC-30 | `entrypoint.temporal` 只放 `*Adapter` | 同上 | Temporal Activity 入口命名為 `*Adapter` |
| BC-47 | `entrypoint.event` 只放 `*EventListener` | 同一 context 內的 Application Event 也是觸發來源，和 HTTP、訊息一樣只負責轉成 Command 交給 Usecase | 用同步 `@EventListener`，讓 Usecase 在發布事件的交易內執行 |
| BC-31 | `@Entity`、`@Embeddable` 只能在 `jpa.model`；`jpa.model` 只放 `@Entity` 的 `*Entity` 與以 `@EmbeddedId` 使用的 `@Embeddable` `*PrimaryKey` | `entity` 會和 `domain.entity` 撞名；多欄位主鍵用 `@EmbeddedId`，主鍵欄位只寫一次 | 多欄位主鍵獨立成 `*PrimaryKey` 檔；不使用 `@IdClass` |
| BC-32 | `jpa.repository` 只放繼承 `JpaRepository` 的 `Jpa*Repository` 介面 | 名稱與種類一致：Jpa 開頭的一定是 Spring Data 介面 | 命名 `Jpa<Entity 名稱>Repository` |
| BC-33 | `jpa.store`／`jdbc.store` 的 public 類別＝所實作的 `application.store` 介面名＋`Adapter`；輔助類別 package-private | 看名字就知道它實作哪個 Store；技術看資料夾，不寫進名稱 | `StockQuantStore` → `StockQuantStoreAdapter`；不要 `Jpa`／`Jdbc` 前綴或 `Impl` |
| BC-34 | Persistence 類別只能放在 `jpa.model`、`jpa.repository`、`jpa.mapper`、`jpa.store`、`jdbc.store` | 固定位置，新類別不會各自開資料夾 | JDBC 的 row 類別放 `jdbc.store` 並設為 package-private |
| BC-35 | `jpa.mapper` 只放 `*Mapper` | 角色與命名一致 | 命名 `*Mapper` |
| BC-48 | `infrastructure.event` 只放實作 `application.port` `*Publisher` 的 `*ApplicationEventAdapter` | 發布端和 Integration Event 一樣經過 Publisher port；名稱說明它銜接的是 Application Event，不寫 Spring 等下層機制 | 例如 `OutboundApplicationEventAdapter` 實作多個 Publisher port，以 Spring `ApplicationEventPublisher` 發布 |
| BC-49 | 只有 `entrypoint.event` 可以接收 Spring Application Event（`@EventListener`） | 事件反應和 HTTP、訊息一樣是觸發來源，必須從入口進來再交給 Usecase；不能在 service 或 Usecase 裡直接掛 Listener | 在 `entrypoint.event` 的 `*EventListener` 轉成 Command 交給 Usecase |
| BC-50 | 只有 `infrastructure.event` 可以使用 Spring `ApplicationEventPublisher` | 發布一律經過 `application.port` 的 `*Publisher`，業務程式不直接依賴 Spring 的發布機制 | Usecase 依賴 Publisher port，由 `*ApplicationEventAdapter` 實作 |
| BC-46 | `@RestController` 的 public method 只能回傳 `rest.response` 的 `*Response`、context 對外 `api` 套件的型別，或 `void`；可包在 `ResponseEntity`、`List` 裡 | 對外格式與內部結構分開：內部改欄位不會悄悄改到 API。包裝型別只列實際用到的，需要新的再加入 | 新增 `*Response` 並用 `from(...)` 轉換；實作 `*-api` 介面的 RPC 入口直接回傳 `api` 的型別 |

### Application 的角色與呼叫方向（BC-36～BC-45）

一個請求從外面進來的路徑固定是：**entrypoint → Usecase／Interactor → Service／Coordinator → store／port**。

- **Usecase**：一件完整的業務動作，自己開交易。會改變狀態的只收一個 `*Command`。
- **Interactor**：把 Usecase 串起來的流程，自己只讀不寫。例如「排程撈出一批，逐筆交給 Usecase，某筆失敗不影響其他筆」。
- **Service**：被多個 Usecase 共用的一段 application 邏輯。它沒有自己的入口，只被 Usecase 或 Coordinator 呼叫。
- **Coordinator**：把幾個 Service 串起來。

查詢 Usecase 以 `Get`／`List` 開頭，可以直接收識別碼，但只能讀。

| 編號 | 規則 | 為什麼 | 正確做法 |
| --- | --- | --- | --- |
| BC-36 | Application 類別只能放在 `enums`、`event`、`invocation`、`policy`、`port`、`result`、`service`、`state`、`store`、`usecase` | 固定位置才看得出角色；直接放在 `application` 根的類別沒有角色 | 依角色選一個；例如 `StockReceiptRequest` 這種「識別碼＋Command」的包裝，應把識別碼併進 Command |
| BC-37 | `application.usecase` 只放 `*Usecase`、`*Interactor`；這兩種類別也只能放在這裡 | 找業務動作只要看一個資料夾 | 不要用 `*Facade` 等其他名稱包裝 Usecase |
| BC-38 | `*Usecase`／`*Interactor` 只有一個 public operation。會改變狀態的只收一個 `application.invocation` 的 `*Command`，或在排程批次時不收參數；`Get`／`List` 開頭的查詢可以直接收識別碼 | 一個類別一件事；Command 是輸入的唯一契約，加欄位不必改簽名 | 兩個入口就拆成兩個 Usecase；共用的核心邏輯抽成 `application.service` 的 `*Service` |
| BC-39 | `Get`／`List` 查詢 Usecase 只能讀：不得依賴 `*Publisher` 或 Application Event；呼叫或以 method reference 使用 store 時只能用 `find` 開頭的 method | 名稱是查詢，就保證沒有副作用，可以放心重試或快取。讀取動詞只列 store 實際使用的 | 需要寫入就不要用 `Get`／`List` 命名，改收 Command |
| BC-40 | 不收參數的 Usecase／Interactor operation 只能由 `entrypoint.schedule` 呼叫 | 不收參數代表「自己去撈該處理的資料」，這只該由排程觸發 | 其他入口要觸發時，定義 Command 傳入要處理的對象 |
| BC-41 | `*Interactor` 必須組合至少一個 Usecase 或 Interactor；`*Usecase` 不得依賴 Interactor | Interactor 是 Usecase 之上的流程，方向只能往下 | 沒有組合 Usecase 的 Interactor 改名 `*Usecase` |
| BC-42 | `application.service` 只放 `*Service`、`*Coordinator`；這兩種類別也只能放在這裡 | 名稱即角色；`*Registrar`、`*Completer`、`*Transactions` 這類名稱說不出它在哪一層 | 改名 `*Service`（例如 `InboundReceiptRegistrar` → `InboundReceiptRegistrationService`） |
| BC-43 | `*Coordinator` 必須組合至少一個 Service 或 Coordinator；`*Service` 不得依賴 Coordinator | Coordinator 在 Service 之上，兩者之間單向 | 需要組合多個 Service 時放在 Coordinator，Service 之間不互相編排 |
| BC-44 | Entrypoint 只能透過 Usecase 進入 application：只能用 `usecase`、`invocation`、`result`、`enums`、`state`、`event`；Usecase／Interactor 只能被 entrypoint、其他 Usecase／Interactor 與 `infrastructure.configuration` 使用 | 入口不繞過 Usecase（不直接用 service、store、port），交易邊界與檢查才只有一處；Service 也不能反過來呼叫 Usecase，交易與事件發布的責任才不會混在一起 | 查詢也建一個 `Get*`／`List*` Usecase；Service 需要 Usecase 裡的一段邏輯時，把那段抽成 Service |
| BC-45 | `*Interactor` 只能讀：不得依賴 `*Publisher` 或 Application Event；呼叫或以 method reference 使用 store 時只能用 `find` 開頭的 method（同 BC-39） | Interactor 只負責撈清單、逐筆轉交、隔離失敗；寫入若分散在 Interactor 與 Usecase 兩處，直接呼叫 Usecase 的人就會漏掉那段寫入 | 寫入（包含冪等登記）移進 Usecase；例如收貨編號的登記在 `ConfirmStockReceiptUsecase` 同一交易內完成 |

### 技術機制、資料形狀與方向（BC-51～BC-69）

| 編號 | 規則 | 為什麼 | 正確做法 |
| --- | --- | --- | --- |
| BC-51 | 只有 `infrastructure.persistence` 可以使用 JPA、JDBC、Spring Data | 資料怎麼存是可替換的技術細節；Usecase 直接用 `JdbcTemplate` 會繞過 store 介面 | 在 `application.store` 加方法，由 persistence 的 `*StoreAdapter` 實作 |
| BC-52 | 只有 `entrypoint.rest` 與 context 對外的 `api` 可以使用 Spring Web／HTTP | HTTP 是其中一種入口；Usecase 拋 HTTP 例外，從 messaging 或排程呼叫時就沒有意義 | Usecase 拋業務例外，由 `entrypoint.rest` 轉成 HTTP 狀態 |
| BC-53 | 只有 `entrypoint.schedule` 可以宣告 `@Scheduled` | 排程是觸發來源，和 HTTP、訊息一樣從入口進來 | 在 `entrypoint.schedule` 的 `*Scheduler` 掛 `@Scheduled`，呼叫 Usecase／Interactor |
| BC-54 | 只有 `entrypoint.temporal`、`infrastructure.temporal`、`infrastructure.configuration` 可以使用 Temporal SDK | Workflow 引擎是可替換的編排機制；業務程式只認 `application.port` | Usecase 依賴 port，由 `infrastructure.temporal` 實作；activity 由 `entrypoint.temporal` 的 Adapter 接 |
| BC-55 | 交易只能在 `application.usecase`、`application.service`、`infrastructure.persistence` 宣告，且一律用 Spring 的 `@Transactional` | 交易邊界在 Usecase；Consumer 的交易由 messaging 框架連同 inbox 管理，自己再開會打亂邊界。兩種 annotation 混用時，傳播與 rollback 寫法不同，容易看錯 | 入口不掛 `@Transactional`；用 `org.springframework.transaction.annotation.Transactional` |
| BC-56 | `*EventConsumer` 必須是 `@Configuration`，並標註 `@ConditionalOnIntegrationEventConsumption` | 不消費訊息的部署不該建立訂閱（messaging README 的組裝方式） | 新 Consumer 照既有 Consumer 加上兩個 annotation |
| BC-57 | Infrastructure 類別只能放在 `aop`、`configuration`、`event`、`messaging`、`observability`、`persistence`、`temporal` | 和 domain（BC-16）、entrypoint（BC-26）、application（BC-36）一樣，固定位置才看得出角色 | 依角色選一個；真的是新技術（例如呼叫外部 HTTP API）時，依「被規則擋住時」提案新增 |
| BC-58 | `infrastructure.messaging` 只放 `*IntegrationEventAdapter`、`*Translator`、`*Resolver` | messaging 只負責對外事件的轉換與發布 | 其他輔助程式放進使用它的類別（package-private），或放到對應的 infrastructure 子套件 |
| BC-59 | `application.port` 只放 interface；`application.event`、`application.result` 只放 record，或只由 record 實作的 interface | port 由 infrastructure 實作；事件與結果是不可變資料。「二選一」的結果可用 sealed interface＋record | 把 class 改成 record；port 抽成 interface |
| BC-60 | Domain 內的方向：`valueobject` 只依賴 `valueobject`、`enums`；`entity` 只依賴 `entity`、`valueobject`、`enums`；`aggregate` 只依賴 `aggregate`、`entity`、`valueobject`、`enums` | Value object 是最底層的值；aggregate 守住自己的一致性，需要 domain service 時由 application 呼叫 service 再把結果交給 aggregate | 把需要的值當參數傳入，而不是持有上層物件 |
| BC-61 | `entrypoint` 各通道互不依賴；`infrastructure` 各子套件互不依賴，只有 `configuration` 可以依賴其他子套件來組裝 | 每個通道各自轉成 Command 呼叫 Usecase；技術實作彼此獨立才能單獨替換 | 共用的轉換放進 application（Command／Result）；組裝放在 `infrastructure.configuration` |
| BC-62 | 不得呼叫 `java.time` 的 `now()`（直接呼叫或 `Instant::now` 都算） | 系統時鐘無法在測試中控制，也不一定是業務時間。曾有 adapter 用 `Instant.now()` 當對外事件時間，取消 10:00 完成、10:05 才發布時，對外送出的會是 10:05 | 現在時間注入 `BusinessClock`；發布事件時用 Application Event 帶的業務時間（例如 `resolvedAt`），事件缺時間就補上欄位 |
| BC-63 | 不得呼叫 `UUID.randomUUID()` | `IdGenerator` 產生時間有序的 UUIDv7，資料庫索引插入集中在尾端；隨機 UUID 會讓索引分散寫入 | 用 `IdGenerator.nextId()` |
| BC-64 | `application.store` 只由 `infrastructure.persistence` 實作；`application.port` 只由 infrastructure 的 `messaging`、`event`、`temporal` 實作 | Port／store 是 application 對外部技術的需求，由 infrastructure 提供；Usecase 自己實作 port 等於把技術細節放回業務層 | 實作放進對應的 infrastructure 子套件（store → `*StoreAdapter`，port → `*IntegrationEventAdapter`／`*ApplicationEventAdapter`／temporal adapter） |
| BC-65 | `@Configuration` 只能是 `infrastructure.configuration` 的類別或 `*EventConsumer`；`@Bean` 只能宣告在 `@Configuration` 類別裡 | Bean 怎麼組裝集中在一處才找得到；`@Component` 裡的 `@Bean`（lite mode）不經代理，互相呼叫時會建立多個實例 | 組裝寫在 `infrastructure.configuration` 的 `*Configuration`；Consumer 照 BC-56 |
| BC-66 | 只有部署的 `bootstrap` 可以使用 Spring Security | 登入方式之後會換（例如 Keycloak），而且訊息、排程與微服務部署沒有登入的使用者 | REST 入口注入 `foundation.access` 的 `CurrentUserAccess`，把 `AccessibleOwners` 傳給 Usecase |
| BC-67 | 只有 `entrypoint` 與 `infrastructure.configuration` 可以依 Events／Temporal 模式或設定決定是否啟用（Spring 的條件 annotation、模式標記、`FulfillmentOrchestrationMode`） | 兩種模式共用同一份業務規則；Usecase 或發布端自己判斷模式，另一種模式的結果就可能不同 | 由入口決定要不要呼叫。Usecase 與 adapter 兩種模式都建立，沒有被呼叫就沒有作用；兩種模式要用不同實作時，在 `infrastructure.configuration` 選擇 |
| BC-68 | 只在一種模式啟用時，標註 `@EnabledInEventsMode` 或 `@EnabledInTemporalMode` 其中一個，不直接用設定值判斷 | 設定值判斷每處要寫四行，也容易漏掉「沒有設定時使用 Events」；兩種模式互斥，同時標註就永遠不會啟用 | 兩種模式都要執行時不標；兩種模式各自接手同一件事時，使用相同的訂閱名稱，漏標會在啟動時失敗 |
| BC-69 | 只在 Temporal 模式啟用的入口與組裝類別，名稱以 `Temporal` 開頭並標註 `@EnabledInTemporalMode` | 名稱與實際啟用的模式一致，不開檔也看得出來；只有名稱而漏標時，兩種模式都會執行 | 補上標註，或改成符合實際模式的名稱 |

`domain`、`entrypoint`、`infrastructure` 不存在的 context（例如 fulfillment 沒有 domain）可以通過；但 `application`
不存在時 BC-02 一定失敗，避免根套件寫錯讓所有規則空轉通過。

## 延後處理（freeze）

延後處理的規則列在 `BoundedContextArchitectureRules.DEFERRED_RULES`。該 context 自己的
`*SharedBoundaryArchitectureTest` 以 ArchUnit freeze 檢查：既有違規記在該模組的
`src/test/resources/archunit-frozen-violations`，**新增違規一律失敗**，修掉的違規會自動從凍結檔移除。
monolith 的總測試對這些項目標示為 skipped，凍結檔只存一份。

目前沒有延後項目。新增時在這裡以表格登記 Context、規則、原因與何時移除，並在該模組的 test resources 建立
`archunit.properties`，把 `freeze.store.default.path` 指向上述凍結檔資料夾。

必須先登記原因與移除時機才能新增；凍結檔不得手動編輯，`archunit.properties` 也不得開啟
`freeze.refreeze`。

凍結檔以違規的文字（含類別名稱）比對。搬移或改名凍結範圍內的類別時，既有違規會被當成新違規而失敗。這時：

1. 確認違規的「內容」沒有變：模組間的循環組合與跨模組依賴（類別對類別）扣掉改名後完全相同。
2. 刪除該模組的 `archunit-frozen-violations`，暫時把 `allowStoreCreation` 設為 `true` 跑一次該模組測試產生新檔，
   再改回 `false`。
3. 在 commit 說明裡寫明重新產生的原因與比對結果。

## 被規則擋住時

失敗訊息開頭是規則編號與 context（例如 `[BC-51] outbound｜…`），接著列出違規的類別。先查上表那一列的「為什麼」與
「正確做法」，再判斷是哪一種情況：

| 情況 | 怎麼判斷 | 反應 |
| --- | --- | --- |
| 寫錯位置或寫法（最常見） | 照「正確做法」改得出來，需求不受影響 | 改程式。例如 Usecase 想直接查資料庫：在 store 介面加方法，由 persistence 的 adapter 實作 |
| 出現新的正當需求 | 允許清單只列實際用到的，第一個合理的新用法一定會被擋（例如第一次需要 `infrastructure.http`） | 在同一個 commit 修改規則：允許清單加一項、上表那一列補理由、補違規 fixture。review 看到的是「規則為什麼放寬」 |
| 方案已定、但一時改不完的既有違規 | 修正需要大規模重整，已排定時程 | 登記延後：`DEFERRED_RULES` 加一筆、上方延後表寫明原因與移除時機，再依該節步驟產生凍結檔 |

不可以做的事：

- 排除特定類別、放寬套件條件或加 `allowEmptyShould(true)`，讓程式碼通過。
- 手動編輯凍結檔，或開啟 `freeze.refreeze`。
- 改名或換資料夾騙過規則，但做的事不變（例如把 Listener 改叫 `*Service` 放進 service）。
- 刪除或停用失敗的架構測試。

AI agent 也照同一流程：先改程式；判斷需要改規則時，停下來說明理由，交給人決定。

## 寫規則的原則

- **預設用正向寫法**：「X 只能放／只能依賴／只能被誰使用」（`classes().should().onlyDependOnClassesThat(...)`、
  `onlyHaveDependentClassesThat(...)`、「只有 X 可以使用 Y」）。正向寫法只描述允許的範圍，沒想到的變形也會被擋下。
- **只有在被禁止的對象具體、而允許的範圍遠大於它時才用負向寫法**（`noClasses().should()...`），例如任何地方不得使用
  `MessageProducer`（BC-07）、不得呼叫 `now()` 與 `UUID.randomUUID()`（BC-62、BC-63，都曾實際出現後被修正）、不得用 `Impl` 與傳輸機制命名
  （BC-09、BC-20，兩者都曾實際出現後被移除）。
- **只列實際存在的東西**：允許清單（包裝型別、讀取動詞、角色）只放程式裡用到的；不為假想的寫法加檢查。
- **不要過度指定**：執行期行為（例如「在同一個交易內完成」）交給整合測試驗證，不用 annotation 屬性當替代檢查。
- **先讓 ArchUnit 跑出證據再訂允許清單**：只掃 `import` 會漏掉 `import static` 與同套件引用；以實際 build 的結果為準。
- **呼叫與 method reference 都要算**：檢查「呼叫了誰」時用 `getCodeUnitAccessesFromSelf()`／`getAccessesToSelf()`，
  只用 `getMethodCallsFromSelf()`／`getCallsOfSelf()` 會漏掉 `store::save` 這類寫法。

## 修改規則

- 不得為了讓程式碼通過而加入 `allowEmptyShould(true)`、排除特定類別或放寬套件條件。
- 新增或修改規則時，同時：給新編號（不重用舊編號）、補一個違規 fixture 測試、更新上表。
- Context 專屬的命名與角色規則放在該 context 自己的架構測試，不放這裡。
