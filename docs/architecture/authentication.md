# 登入與貨主權限規格

更新日期：2026-12-25

> Implemented · Monolith 的登入、角色與貨主權限，以及操作台登入頁和依角色顯示的功能都已完成。

## 目標

使用者以帳號密碼登入，之後每次呼叫 API 都要帶 Access Token，而且只能看到、操作自己有權限的貨主。
第一版不綁定外部登入系統；日後改用 Keycloak 等 OIDC provider 時，業務程式與貨主權限不需要修改。

用詞見 [Ubiquitous language](../ddd/ubiquitous-language.md)。

## 範圍

| 項目 | 第一版 |
| --- | --- |
| 部署 | 只有 Monolith |
| 登入方式 | 自製登入頁與登入 API，帳號由示範資料預先建立 |
| 角色 | Warehouse Staff、Owner Staff、System Support |

**Microservice 部署仍然沒有登入保護，不能對外開放。** 納入時需要另外決定服務之間如何驗證。

第一版不做：

- 自行註冊、忘記密碼、使用者管理畫面、簡訊驗證、Google 登入。
- 貨主 ERP 等系統對系統的登入。
- System Support 緊急提高權限的流程。
- 連續輸錯密碼的鎖定。**正式對外開放前必須補上。**
- 自動換發 Access Token；過期後重新登入。

## 做法

| 部分 | 決定 | 理由 |
| --- | --- | --- |
| 檢查通行證 | `spring-boot-starter-security-oauth2-resource-server` | 只管驗證，不在乎由誰簽發 |
| 簽發通行證 | 登入 API 用 Spring Security 的 JWT 工具簽發 | 不需要架設完整的 authorization server |
| 密碼 | 只存 Spring Security 產生的雜湊值 | 資料庫外洩時不會直接露出密碼 |
| 簽章金鑰 | 由環境設定提供，正式環境沒有設定就不啟動 | 重啟後通行證仍有效，也不會誤用公開 repo 內的金鑰 |
| 前端保存 | `sessionStorage` | 重新整理後仍是登入狀態，關閉分頁後要重新登入 |

Access Token 只放簽發者、使用者 ID、簽發時間與到期時間，有效 8 小時。**角色與貨主權限不放進去**，每次請求都從
資料庫讀取，所以停用使用者或調整權限會立即生效。

## 資料

| 資料 | 內容 |
| --- | --- |
| User | ID、帳號（不可重複）、顯示名稱、密碼雜湊、角色、是否啟用 |
| Owner Access | User 與 Owner 的對應；一個 Owner Staff 可以對應多個 Owner |

- Warehouse Staff 與 System Support 可存取所有 Owner，不建立 Owner Access；System Support 只能查看。
- Owner Staff 沒有任何 Owner Access 時，查詢結果是空的。**空的權限清單不得被當成「不限貨主」。**

## 新增的 API

| API | 需要登入 | 輸入 | 成功時回傳 |
| --- | --- | --- | --- |
| `POST /auth/login` | 否 | `username`、`password` | `accessToken`、`expiresAt` |
| `GET /auth/me` | 是 | 無 | 使用者 ID、顯示名稱、角色 |

## 現有 API 的權限

沒有列在表內的 endpoint 一律拒絕。新增 endpoint 時，要在 `ApiSecurityConfiguration` 加上允許的角色；會讀寫貨主資料的，
另外在 REST 入口以 `CurrentUserAccess` 檢查貨主。

| API | Warehouse Staff | Owner Staff | System Support |
| --- | --- | --- | --- |
| `POST /orders` | 可 | 只限有權限的 `ownerId` | 不可 |
| `GET /orders`、`GET /stock-operations` | 可 | 只列出有權限的 Owner | 可 |
| `GET /orders/{orderId}`、`GET /demo/orders/{orderId}/fulfillment` | 可 | 只限有權限 Owner 的訂單 | 可 |
| `GET /orders/{orderId}/records` | 可 | 只限有權限 Owner 的訂單 | 可 |
| `POST /orders/{orderId}/cancellation-requests` | 可 | 只限有權限 Owner 的訂單 | 不可 |
| `GET /orders/{orderId}/cancellation-requests/{requestId}` | 可 | 只限有權限 Owner 的訂單 | 可 |
| `GET /user-names?userId=` | 可 | 可；只能用編號查姓名，不能列出所有人 | 可 |
| `GET /stock-quants` | 可 | 只限有權限的 `ownerId` | 可 |
| `GET /recounts` | 可 | 只列出有權限的 Owner | 可 |
| `POST /stock-quants/{stockQuantId}/recount-requests`、`POST /recounts/{recountId}/counts` | 可；記下登入的人 | 不可 | 不可 |
| `POST /recounts/{recountId}/counts/{countId}/confirmation`、`/rejection` | 可；不能確認自己數的 | 只限有權限 Owner 的貨 | 不可 |
| `GET /owners` | 可 | 只列出有權限的 Owner | 可 |
| `POST /owners`、`PUT /owners/{ownerId}` | 可 | 不可 | 不可 |
| `GET /owners/{ownerId}/records` | 可 | 不可 | 可 |
| 其他 `GET /owners/{ownerId}/**` | 可 | 只限有權限的 `ownerId` | 可 |
| `POST`、`PUT /owners/{ownerId}/products/**` | 可 | 只限有權限的 `ownerId` | 不可 |
| `GET /facilities/{facilityId}/locations` | 可 | 只限有權限的 Owner 使用的 Facility | 可 |
| `GET /facilities`、`GET /facilities/{facilityId}/records`、`GET /facilities/{facilityId}/locations/{locationId}/records` | 可 | 不可 | 可 |
| `POST`、`PUT` 倉庫 `/facilities` 與儲位 `/facilities/{facilityId}/locations` | 可 | 不可 | 不可 |
| `GET /facilities/{facilityId}/dock-doors/**`、`GET /facilities/{facilityId}/outbound-settings/**` | 可 | 不可 | 可 |
| `POST`、`PUT` 門口 `/facilities/{facilityId}/dock-doors`，`PUT /facilities/{facilityId}/outbound-settings` | 可；記下登入的人 | 不可 | 不可 |
| `GET /facilities/{facilityId}/outbound-loads/**` | 可 | 不可 | 可 |
| `POST`、`PUT` 班車、上車與交接 `/facilities/{facilityId}/outbound-loads/**` | 可；記下登入的人 | 不可 | 不可 |
| `GET`、`POST /facilities/{facilityId}/cartons/{cartonNo}/staging` | 可；記下登入的人 | 不可 | 不可 |
| `GET /carriers` | 可 | 可；下單時要選物流商 | 可 |
| `POST /carriers`、`PUT /carriers/{carrierId}` | 可 | 不可 | 不可 |
| `GET /carriers/{carrierId}/records` | 可 | 不可 | 可 |
| `POST /inbound-orders` | 可 | 只限有權限的 `ownerId` | 不可 |
| `GET /inbound-orders` | 可 | 只列出有權限的 Owner | 可 |
| `GET /inbound-orders/{inboundOrderId}` | 可 | 只限有權限 Owner 的入庫單 | 可 |
| `POST /inbound-orders/{inboundOrderId}/cancellation` | 可 | 只限有權限 Owner 的入庫單 | 不可 |
| 其他 `/inbound-orders/**` 操作 | 可 | 不可 | 不可 |
| `POST /stock-receipts` | 可 | 不可 | 不可 |
| `GET /shipments` | 可 | 只列出有權限 Owner 的出貨單，且限於這些 Owner 使用的 Facility | 可 |
| `POST /waves`、`POST /shipments/{shipmentId}/unrelease`、`POST /shipments/{shipmentId}/expedite` | 可 | 不可 | 不可 |
| `GET /short-dated-stock`、`GET /short-dated-shipments` | 可 | 只限有權限的 `ownerId` | 可 |
| `POST /shipments/{shipmentId}/short-dated-acceptances` | 不可；倉庫不能替貨主放寬要求 | 只限有權限 Owner 的出貨單；記下登入的人 | 不可 |
| `POST /picking-works/start`、`GET /picking-works/current`、`POST /pick-tasks/{pickTaskId}/confirm`、`POST /picking-works/{pickingWorkId}/pause`、`POST /picking-works/{pickingWorkId}/takeover` | 可；領到的單記在登入的人名下 | 不可 | 不可 |
| `GET /facilities/{facilityId}/putback-works`、`POST /putback-works/{putbackWorkId}/found`、`/putbacks`、`/unreturned-goods` | 可；找到與放回記在登入的人名下 | 不可 | 不可 |
| `GET /shipments/{shipmentId}/packing`、`POST /shipments/{shipmentId}/packing/**`、`PUT /shipments/{shipmentId}/packing/cartons/{cartonId}/shipping-details` | 可；開始、建箱、修改、移除與完成都記下登入的人 | 不可 | 不可 |
| `GET /cartons/{cartonId}/records` | 可 | 不可 | 可 |
| `GET /demo/dead-letters/**` | 不可 | 不可 | 可 |
| `/internal/**` | 不可 | 不可 | 不可 |
| 健康檢查；management port 的監控指標 | 不需登入 | 不需登入 | 不需登入 |

`/internal/**` 是模組之間的查詢，只憑訂單編號就會回傳資料，因此 Monolith 不對外提供。

## 錯誤回應

登入失敗與業務程式檢查出的錯誤沿用現有的 `ProblemDetail` 格式；在進入業務程式前就擋下的請求（沒有有效的 Access Token、
路徑不開放）只回狀態碼，沒有內容。

| 情況 | 狀態碼 | 說明 |
| --- | --- | --- |
| 沒有 Access Token、已過期、簽章不符或使用者已停用 | 401 | 前端清除登入狀態並回到登入頁 |
| 帳號不存在、密碼錯誤或使用者已停用 | 401 | 三種情況的訊息相同，不透露帳號是否存在 |
| 指定沒有權限的 `ownerId`，或角色不能使用該功能 | 403 | |
| 以編號查詢或操作沒有權限的訂單、入庫單 | 404 | 與編號不存在的回應相同 |
| 查詢沒有權限的 Facility 有哪些庫位 | 200 | 空清單，與 Facility 不存在的回應相同 |

## 程式邊界

- Domain 與 Application 不得依賴 Spring Security 或 JWT；只接收「目前使用者是誰、可存取哪些 Owner」。
- Kafka consumer、排程與 Temporal activity 不是由使用者發起，不套用使用者權限。
- 第一條由架構規則 `BC-66` 檢查：只有部署的 `bootstrap` 可以使用 Spring Security。
- Microservice 部署沒有登入的使用者，明確設定為不限貨主。

## 驗收情境

| 情境 | 預期結果 |
| --- | --- |
| 正確帳密登入，再帶通行證查訂單 | 成功 |
| 不帶通行證呼叫任一業務 API | 401 |
| 貨主 A 的人員不指定貨主查訂單 | 只有貨主 A 的訂單 |
| 貨主 A 的人員指定貨主 B 查庫存或下單 | 403，沒有建立任何資料 |
| 貨主 A 的人員用編號查詢或取消貨主 B 的訂單 | 404，訂單狀態不變 |
| 沒有 Owner Access 的 Owner Staff 查訂單 | 空清單 |
| Owner Staff 或 System Support 收貨 | 403，庫存不變 |
| Warehouse Staff 查看 DLT | 403 |
| 登入後帳號被停用，再呼叫 API | 401 |
| 服務重啟後使用尚未過期的通行證 | 成功 |

## 會受影響的部分

- 操作台：新增登入頁、登出，以及依角色顯示的選單；驗收、上架、更正庫存與複查時去數只有 Warehouse Staff 看得到，DLT 只有 System Support 看得到。
- 示範資料：一名 Warehouse Staff、一名 System Support，以及兩名屬於不同 Owner 的 Owner Staff。示範帳密只能用於 demo 環境。
- Karate：Monolith 先登入再呼叫 API；Microservice 維持不登入。

## 換成 Keycloak 時

| 部分 | 要做的事 |
| --- | --- |
| API | 刪除 `bootstrap/security/passwordlogin` 與 `/auth/login` 的公開規則，改為信任 Keycloak 簽發的通行證，並把 Keycloak 使用者對應到 User |
| 前端 | 移除自製登入頁，改用 Keycloak 登入 |
| 帳號 | 搬到 Keycloak，本系統不再保存密碼 |
| Owner Access 與業務程式 | 不變 |
