import { useEffect, useMemo, useState } from 'react';

import { listProductRecords } from '../api/client';
import type { ProductRecordView } from '../api/types';
import { useUserNames } from '../hooks/useUserNames';
import { productRecordTypeLabel, recordedFieldLabel, recordedValueLabel } from '../i18n/labels';
import styles from './ProductRecords.module.css';

/** 一款商品的新增與修改紀錄，由新到舊；`version` 改變時重新讀取。 */
export function ProductRecords({ ownerId, productCode, version }: { ownerId: string; productCode: string; version: number }) {
  const [records, setRecords] = useState<ProductRecordView[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const nameOf = useUserNames(useMemo(() => (records ?? []).map(entry => entry.userId), [records]));

  useEffect(() => {
    const controller = new AbortController();
    setError(null);
    listProductRecords(ownerId, productCode, controller.signal).then(setRecords).catch((cause: unknown) => {
      if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
    });
    return () => controller.abort();
  }, [ownerId, productCode, version]);

  if (error) return <p role="alert">異動紀錄載入失敗：{error}</p>;
  if (records === null) return <p role="status">載入異動紀錄中…</p>;
  if (records.length === 0) return <p className={styles.muted}>這個商品由系統預先建立，還沒有異動紀錄。</p>;
  return <ol className={styles.records} aria-label="異動紀錄">
    {records.map((entry, index) => <li key={index}>
      <p>
        <time dateTime={entry.at}>{new Date(entry.at).toLocaleString('zh-TW', { hour12: false })}</time>{' '}
        <strong>{productRecordTypeLabel(entry.type)}{entry.skuCode ? ` ${entry.skuCode}` : ''}</strong>{' '}
        <span className={styles.muted}>{nameOf(entry.userId)}</span>
      </p>
      <ul>
        {entry.changes.map(change => <li key={change.field}>
          {recordedFieldLabel(change.field)}：{change.before === null ? '' : `${recordedValueLabel(change.field, change.before)} → `}
          {recordedValueLabel(change.field, change.after)}
        </li>)}
      </ul>
      {entry.reason ? <p>原因：{entry.reason}</p> : null}
    </li>)}
  </ol>;
}
