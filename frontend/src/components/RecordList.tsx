import { useEffect, useMemo, useState } from 'react';

import { useUserNames } from '../hooks/useUserNames';
import styles from './RecordList.module.css';

/**
 * 新增與修改紀錄，由新到舊。`load` 改變時重新讀取，因此呼叫端要用 `useCallback` 固定它。
 *
 * @param changes 每一項改變一行；修改時寫出改前與改後
 * @param label 這份清單在畫面上的稱呼
 * @param reasonTitle `reason` 記的不是原因時，寫出它是什麼
 */
export function RecordList<T extends { at: string; userId: string | null; reason: string | null }>({ load, title, changes, empty, label = '異動紀錄', reasonTitle = () => '原因' }: {
  load: (signal: AbortSignal) => Promise<T[]>; title: (entry: T) => string; changes: (entry: T) => readonly string[]; empty: string;
  label?: string; reasonTitle?: (entry: T) => string;
}) {
  const [records, setRecords] = useState<T[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const nameOf = useUserNames(useMemo(() => (records ?? []).map(entry => entry.userId), [records]));

  useEffect(() => {
    const controller = new AbortController();
    setError(null);
    load(controller.signal).then(loaded => { if (!controller.signal.aborted) setRecords(loaded); }).catch((cause: unknown) => {
      if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
    });
    return () => controller.abort();
  }, [load]);

  if (error) return <p role="alert">{label}載入失敗：{error}</p>;
  if (records === null) return <p role="status">載入{label}中…</p>;
  if (records.length === 0) return <p className={styles.muted}>{empty}</p>;
  return <ol className={styles.records} aria-label={label}>
    {records.map((entry, index) => <li key={index}>
      <p>
        <time dateTime={entry.at}>{new Date(entry.at).toLocaleString('zh-TW', { hour12: false })}</time>{' '}
        <strong>{title(entry)}</strong>{' '}
        <span className={styles.muted}>{nameOf(entry.userId)}</span>
      </p>
      <ul>{changes(entry).map(change => <li key={change}>{change}</li>)}</ul>
      {entry.reason ? <p>{reasonTitle(entry)}：{entry.reason}</p> : null}
    </li>)}
  </ol>;
}
