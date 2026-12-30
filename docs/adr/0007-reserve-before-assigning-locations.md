# ADR-0007：收單時保留數量，放行時才指定儲位

- Status: `Accepted — Current`
- Date: 2026-12-30
- Decision owners: `Open — assign before production ownership`
- Decision register: DEC-004
- Quality scenarios: QA-001、QA-002、QA-006、QA-009

修訂 [ADR-0003](0003-inventory-commitment-model.md) 的承諾時機；該 ADR 的模型與其他決定仍有效。

## Context and forces

原本收單時就決定從哪個儲位拿哪一批。從收單到開始揀貨可能隔好幾個小時，這段時間會有新貨進來、舊貨過期，原先選的批次不一定還
適合。之後要把多張訂單合在一起揀，也需要在開始揀貨前才決定儲位。

同時不能放鬆原有保證：不超賣、整張單一起成功或一起等待、Events 與 Temporal 的結果相同。

## Considered options

### 什麼時候決定儲位

1. **收單時保留數量，出貨單放行時指定儲位**：接受。
2. **維持收單時就指定，揀貨前再重新分配**：要先釋放再重配，中間會被其他訂單拿走，拒絕。
3. **收單時不保留，放行時才檢查**：會答應出不了的貨，拒絕。

### 怎麼知道還能答應多少

1. **加總已保留的搬運**：沒有第二份數字，但同一個商品要排隊計算，接受。
2. **新增保留總數表**：查詢較快，但多一份要保持一致的數字，與 ADR-0003 拒絕第三份餘額的理由相同，拒絕。

## Decision

- `StockOperation` 與 `StockMove` 新增 `RESERVED`。它只代表數量已答應，沒有 `StockMoveLine`，也不增加 `StockQuant` 的
  reserved；`ASSIGNED` 才代表已決定從哪些儲位的哪一批拿。
- 還能答應的數量以貨主＋倉庫＋SKU 計算，不另外保存：

  ```text
  倉庫未過期的現貨 − 已指定儲位的數量 − 已保留、還沒指定儲位的數量
  ```

- 保留、指定、更正數量或效期前，都先依相同順序鎖住這個 SKU 在這座倉庫的庫存列，再計算。
- 出貨單在保留後建立，只記商品與數量；放行後庫存指定儲位，再由 Outbound 產生揀貨工作。
- 指定時貨不夠（例如保留後過期），整張單退回 `CONFIRMED` 重新排隊，出貨單標為 `WAITING_FOR_STOCK` 並離開原波次。
- `OrderAllocationCommittedIntegrationEvent` 只代表已指定儲位；已保留、保留失效與出貨單放行各有自己的事件。

## Consequences

### Positive

- 放行時才選批次，拿的是當下最早到期的貨。
- 取消還沒放行的訂單只需改狀態，不必退回批次。
- 保留與指定使用同一個公式，兩種模式共用。

### Negative

- 同一座倉庫的同一個熱門商品，保留必須一張接一張處理。
- 每次保留都要加總這個 SKU 尚未指定的搬運；已保留而長時間沒放行的訂單越多，加總越慢。
- 已保留的數量過期後，還能答應的數量會是負數，直到補貨或退回等待。畫面把它顯示為缺少的數量。
- 訂單的「已分配」不保證放行時貨一定還在；退回等待時，訂單仍顯示已分配。

### Neutral / follow-up

- 新舊版本不能同時執行，步驟見[部署說明](../operations/deployment.md#升級到-v22)。
- 訂單放行後才發現缺貨的人工處理，由出貨計畫第 3 段完成。

## Validation evidence

- [Inventory 架構](../architecture/inventory.md)、[出貨計畫 1b](../development/outbound-plan.md)。
- 整合測試：兩張單搶最後 10 箱、保留後先拿較早到期的新貨、保留後過期再補貨、寫入失敗整張回滾。
- 熱門商品量測（2026-12-30，開發機，兩版交錯執行）：

  | 情境 | 改前 | 改後 |
  | --- | --- | --- |
  | 1,000 張單同時搶同一商品，收單到配好貨的中位數 | 4.2～8.0 秒 | 4.0～6.4 秒 |
  | 同上，全部交運 | 31～37 秒 | 35～39 秒 |
  | 同一商品連續處理 5,000 張，都還沒放行 | 48～49 秒 | 36～37 秒 |

  改後的配貨只含保留數量，指定儲位改在放行後。第三種情境中，加總已保留數量的查詢平均每次 2.7 毫秒，隨未放行的張數增加。

## Revisit triggers

- 熱門商品的保留時間超過可接受範圍；屆時先比較保留總數表。
- 允許部分出貨或跨倉調貨。

## Related decisions

- ADR-0003：Inventory commitment model
- ADR-0004：Dual orchestration drivers
- ADR-0006：Outbound 管貨、Order Fulfillment 管單
