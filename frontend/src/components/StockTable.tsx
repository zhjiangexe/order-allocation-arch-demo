import { useState } from 'react';
import type { ReactNode } from 'react';

import type { StockLine } from '../api/stockLines';
import type { StockBatchView } from '../api/types';
import styles from './StockTable.module.css';

/**
 * 一列一個規格，可展開看它的批。
 *
 * <p>順序照傳進來的，**不重排**。那是主檔的款 → 規格順序，而且刻意不隨數量變動，更正之後那一列
 * 才不會跳走。
 *
 * <p>**在手含過期、可承諾不含。** 在手是物理事實，可承諾是還能答應新訂單的量；差額由
 * 「已保留」「已指定」與「已過期」三欄解釋。該貨主的每一個規格都在，這個倉沒有的顯示 0——那些零就是這個倉缺什麼。
 *
 * @param onCorrect 目前使用者不能更正時不傳
 * @param supplyLink 每個規格補貨的入口；不能建立入庫單時不傳
 */
export function StockTable({ lines, locationName, onCorrect, supplyLink }: {
  lines: readonly StockLine[];
  locationName: (locationId: string) => string;
  onCorrect?: ((line: StockLine, batch: StockBatchView) => void) | undefined;
  supplyLink?: ((line: StockLine) => ReactNode) | undefined;
}) {
  const [expanded, setExpanded] = useState<ReadonlySet<string>>(new Set());

  if (lines.length === 0) {
    // 這個貨主一個規格都沒有——與「倉是空的」不同，後者仍然列得出每一個規格。
    return <p className={styles.resultFor}>這個貨主的主檔裡沒有任何規格。</p>;
  }

  function toggle(skuCode: string) {
    const next = new Set(expanded);
    if (!next.delete(skuCode)) {
      next.add(skuCode);
    }
    setExpanded(next);
  }

  return (
    <div className={styles.scroller}>
      <table className={styles.table}>
        <thead>
          <tr>
            <th>貨品</th>
            <th className={styles.numberCell}>在手</th>
            <th className={styles.numberCell}>已保留，還沒指定儲位</th>
            <th className={styles.numberCell}>已指定儲位</th>
            <th className={styles.numberCell}>可承諾</th>
            <th className={styles.numberCell}>已過期</th>
            <th />
          </tr>
        </thead>
        {lines.map((line) => (
          <tbody key={line.skuCode}>
            <tr>
              <td>
                <button
                  type="button"
                  className={styles.expander}
                  onClick={() => toggle(line.skuCode)}
                  aria-expanded={expanded.has(line.skuCode)}
                >
                  <span aria-hidden="true">{expanded.has(line.skuCode) ? '▾' : '▸'}</span>{' '}
                  {/*
                    主檔查不到時只顯示代碼。壓測用的貨就是這樣——有庫存、沒主檔；漏掉它等於
                    畫面上少報倉庫裡真實存在的貨。
                  */}
                  {line.sku === undefined
                    ? line.skuCode
                    : `${line.sku.productName}・${line.sku.specName}`}{' '}
                  <span className={styles.skuValue}>{line.skuCode}</span>
                </button>
              </td>
              <td className={styles.numberCell}>{line.onHandQuantity}</td>
              <td className={styles.numberCell}>{line.reservedWithoutLocation}</td>
              <td className={styles.numberCell}>{line.assignedQuantity}</td>
              <td className={styles.numberCell}>
                {line.committableQuantity < 0 ? `缺 ${-line.committableQuantity}` : line.committableQuantity}
              </td>
              {/* 在手與可承諾對不起來時，差額就在這裡——那正是要報廢還是要進貨的分歧點。 */}
              <td className={`${styles.numberCell} ${line.expiredQuantity > 0 ? styles.expiredCell : ''}`}>
                {line.expiredQuantity}
              </td>
              <td>
                {supplyLink?.(line)}
              </td>
            </tr>
            {expanded.has(line.skuCode) ? (
              <tr>
                <td colSpan={7} className={styles.batchCell}>
                  <BatchTable batches={line.batches} locationName={locationName}
                    onCorrect={onCorrect && (batch => onCorrect(line, batch))} />
                </td>
              </tr>
            ) : null}
          </tbody>
        ))}
      </table>
    </div>
  );
}

/**
 * 一個規格的批。
 *
 * <p>過期的列**顯示出來並標記**，不是濾掉：倉庫裡真的有那些貨，而「有貨但出不了」與「什麼都
 * 沒有」要引導出不同的動作（報廢 vs 進貨）。
 *
 * <p>沒有「為什麼不能配」這一欄——「已過期」與「未指定」合起來就分得出是過期還是被指定光，
 * 第三個欄位只是轉述。
 *
 * <p>順序照後端給的，**不重排**。那就是配貨會取用的順序，而 tie-break 一路排到批的識別碼——
 * 前端重現不了，自己排只會顯示一個永遠不會發生的取用順序。
 *
 * <p>沒有倉庫欄：整份結果已經鎖在一個倉裡，每一列再印一次只是把查詢條件抄回來。
 */
function BatchTable({ batches, locationName, onCorrect }: {
  batches: readonly StockBatchView[];
  locationName: (locationId: string) => string;
  onCorrect?: ((batch: StockBatchView) => void) | undefined;
}) {
  if (batches.length === 0) {
    return <p className={styles.resultFor}>這個倉沒有這個規格的任何批次。</p>;
  }

  return (
    <table className={styles.batchTable}>
      <thead>
        <tr>
          <th>儲位</th>
          <th>入庫日</th>
          <th>效期</th>
          <th className={styles.numberCell}>在手</th>
          <th className={styles.numberCell}>已指定</th>
          <th className={styles.numberCell}>未指定</th>
          <th>狀態</th>
          {onCorrect ? <th /> : null}
        </tr>
      </thead>
      <tbody>
        {batches.map((batch) => (
          <tr key={batch.stockQuantId} className={batch.expired ? styles.expiredRow : undefined}>
            <td>{locationName(batch.locationId)}</td>
            <td className={styles.dateCell}>{batch.inDate}</td>
            <td className={styles.dateCell}>{batch.expiryDate ?? '沒有效期'}</td>
            <td className={styles.numberCell}>{batch.onHandQuantity}</td>
            <td className={styles.numberCell}>{batch.reservedQuantity}</td>
            <td className={styles.numberCell}>{batch.availableToPromise}</td>
            <td>
              {batch.expired ? (
                <span className={styles.expiredTag}>已過期</span>
              ) : batch.awaitingRecount ? (
                <span className={styles.expiredTag}>等複查，先不配貨</span>
              ) : batch.availableToPromise === 0 ? (
                <span className={styles.exhaustedTag}>已指定完</span>
              ) : (
                <span className={styles.usableTag}>可配</span>
              )}
            </td>
            {onCorrect ? <td><button type="button" onClick={() => onCorrect(batch)}>更正</button></td> : null}
          </tr>
        ))}
      </tbody>
    </table>
  );
}
