import { useCallback } from 'react';

import { listProductRecords } from '../api/client';
import type { ProductRecordView } from '../api/types';
import { productRecordTypeLabel, recordedFieldLabel, recordedValueLabel } from '../i18n/labels';
import { RecordList } from './RecordList';

/** 一款商品的新增與修改紀錄；重新讀取時換一個 `key`。 */
export function ProductRecords({ ownerId, productCode }: { ownerId: string; productCode: string }) {
  const load = useCallback((signal: AbortSignal) => listProductRecords(ownerId, productCode, signal), [ownerId, productCode]);
  return <RecordList load={load} empty="這個商品由系統預先建立，還沒有異動紀錄。"
    title={entry => `${productRecordTypeLabel(entry.type)}${entry.skuCode ? ` ${entry.skuCode}` : ''}`}
    changes={entry => entry.changes.map(change => changeLabel(change, entry.type.endsWith('UPDATED')))} />;
}

/** 修改時寫出改前與改後，沒有內容的一邊寫「無」；新增時只有內容。 */
function changeLabel({ field, before, after }: ProductRecordView['changes'][number], updated: boolean) {
  return `${recordedFieldLabel(field)}：${updated ? `${recordedValueLabel(field, before)} → ` : ''}${recordedValueLabel(field, after)}`;
}
