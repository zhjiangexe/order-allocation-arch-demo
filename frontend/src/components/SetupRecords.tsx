import type { CarrierDetails, CodeAndName, DockDoorDetails, OwnerDetails, SetupRecordView } from '../api/types';
import { RecordList } from './RecordList';

/** 倉庫、儲位、門口、貨主或物流商的異動紀錄。`load` 要用 `useCallback` 固定。 */
export function SetupRecords<T extends CodeAndName>({ noun, load, otherChanges = () => [] }: {
  noun: string; load: (signal: AbortSignal) => Promise<Array<SetupRecordView<T>>>; otherChanges?: (entry: SetupRecordView<T>) => string[];
}) {
  return <RecordList load={load} empty={`這個${noun}由系統預先建立，還沒有異動紀錄。`}
    title={entry => `${entry.before === null ? '新增' : '修改'}${noun}`}
    changes={entry => [
      ...changeOf('代碼', entry.before?.code, entry.after.code),
      ...changeOf('名稱', entry.before?.name, entry.after.name),
      ...otherChanges(entry),
    ]} />;
}

export function facilityChanges({ before, after }: SetupRecordView<OwnerDetails>, facilityName: (facilityId: string) => string): string[] {
  const previous = before?.facilityIds ?? [];
  return [
    ...after.facilityIds.filter(facilityId => !previous.includes(facilityId)).map(facilityId => `開始使用倉庫：${facilityName(facilityId)}`),
    ...previous.filter(facilityId => !after.facilityIds.includes(facilityId)).map(facilityId => `不再使用倉庫：${facilityName(facilityId)}`),
  ];
}

export function carrierChanges({ before, after }: SetupRecordView<CarrierDetails>): string[] {
  return [
    ...changeOf('每一箱都要填重量', yesNo(before?.weightRequired), yesNo(after.weightRequired)!),
    ...changeOf('多個箱子共用一個物流單號', allowed(before?.sharedTrackingNoAllowed), allowed(after.sharedTrackingNoAllowed)!),
    ...disabledChanges({ before, after }),
  ];
}

/** 新增的一律是啟用的，因此只在修改時列出。 */
export function disabledChanges({ before, after }: Pick<SetupRecordView<DockDoorDetails>, 'before' | 'after'>): string[] {
  return before ? changeOf('狀態', statusOf(before.disabled), statusOf(after.disabled)) : [];
}

const yesNo = (value: boolean | undefined) => (value === undefined ? undefined : value ? '要' : '不用');
const allowed = (value: boolean | undefined) => (value === undefined ? undefined : value ? '可以' : '不可以');
const statusOf = (disabled: boolean) => (disabled ? '停用' : '啟用');

function changeOf(label: string, before: string | undefined, after: string): string[] {
  if (before === undefined) return [`${label}：${after}`];
  return before === after ? [] : [`${label}：${before} → ${after}`];
}
