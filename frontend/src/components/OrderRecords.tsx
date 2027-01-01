import { useCallback, useState } from 'react';

import { listOrderRecords } from '../api/client';
import type { OrderRecordView } from '../api/types';
import { orderRecordLabel } from '../i18n/labels';
import { RecordList } from './RecordList';

/**
 * 一張訂單從建立到交運的每一步，由新到舊。
 *
 * @param revision 改變時重新讀取；新的回來之前，畫面保留原有的紀錄
 * @param locationName 把儲位編號換成名稱
 */
export function OrderRecords({ orderId, revision, locationName }: {
  orderId: string; revision: unknown; locationName: (locationId: string) => string;
}) {
  const [startedBeforeRecording, setStartedBeforeRecording] = useState(false);
  // `revision` 不在函式裡使用；它改變時換一個 `load`，清單才會重新讀取。
  const load = useCallback(async (signal: AbortSignal) => {
    const records = await listOrderRecords(orderId, signal);
    if (!signal.aborted) setStartedBeforeRecording(records.length > 0 && !records.some(isPlaced));
    return records;
  }, [orderId, revision]);

  return <>
    <RecordList load={load} label="操作紀錄" empty="這張單在開始記錄前建立，沒有操作紀錄。"
      title={entry => orderRecordLabel(entry.source, entry.type)}
      reasonTitle={entry => entry.type === 'PICKING_PAUSED' ? '已揀的貨放在' : '原因'}
      changes={entry => entry.lines.map(line => `${locationName(line.locationId)} · ${line.skuCode} × ${line.quantity}`)} />
    {startedBeforeRecording ? <p>這張單在開始記錄前建立，較早的步驟沒有紀錄。</p> : null}
  </>;
}

const isPlaced = (entry: OrderRecordView) => entry.source === 'ORDER' && entry.type === 'PLACED';
