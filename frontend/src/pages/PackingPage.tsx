import { useState } from 'react';
import { Link } from 'react-router';

import { DataTable } from '../components/DataTable';
import { Select, SelectOption } from '../components/Select';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { useFacilities } from '../hooks/useFacilities';
import { useReleaseQueue } from '../hooks/useReleaseQueue';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';
import { formatTime } from './PackingWorkPage';
import { packingStateLabel } from './ShipmentsPage';

/** 包裝：列出一座倉庫揀完、等著裝箱的出貨單，點進去處理其中一張。 */
export function PackingPage() {
  const { facilities, error } = useFacilities();
  const [facilityId, setFacilityId] = useState('');
  const [search, setSearch] = useState('');
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>包裝</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!facilities}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(facilities ?? []).map(facility =>
          <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
      <label className={`${styles.row} ${styles.search}`}>找訂單
        <input type="search" placeholder="訂單單號" value={search} onChange={event => setSearch(event.target.value)} />
      </label>
    </div>
    {error ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !facilities ? <p role="status">載入倉庫中…</p>
        : facilityId ? <Waiting key={facilityId} facilityId={facilityId} search={search.trim()} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Waiting({ facilityId, search }: { facilityId: string; search: string }) {
  const owners = useOwnerSession()?.owners ?? [];
  const { entries, error, reload } = useReleaseQueue(facilityId, '');
  const { carriers } = useCarriers();
  if (error && !entries) return <p role="alert">出貨單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!entries) return <p role="status">載入出貨單中…</p>;
  const waiting = entries.filter(entry => entry.status === 'PICKED' || entry.status === 'PACKING');
  const shown = waiting.filter(entry => entry.externalOrderNo.toUpperCase().includes(search.toUpperCase()));
  return <section className={styles.box}>
    {error ? <p role="alert">出貨單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    <div className={styles.row}>
      <h3>待包裝 {waiting.length} 張</h3>
      <span className={styles.push}><button type="button" onClick={reload}>重新整理</button></span>
    </div>
    <p className={styles.muted}>由上到下是建議的處理順序。揀完的出貨單才會出現在這裡。</p>
    <DataTable label="待包裝的出貨單" empty={search ? `沒有單號包含「${search}」的待包裝出貨單。` : '沒有等著包裝的出貨單。'}
      headers={['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態', '操作']}
      rows={shown.map(entry => ({
        key: entry.shipmentId,
        cells: [
          entry.externalOrderNo,
          owners.find(owner => owner.ownerId === entry.ownerId)?.name ?? entry.ownerId,
          deliveryLabel(entry, carriers),
          formatTime(entry.dispatchBy),
          `${entry.lineCount} 項 ${entry.unitCount} 件`,
          packingStateLabel(entry),
          <Link to={`/packing/${entry.shipmentId}`}>{entry.status === 'PICKED' ? '開始包裝' : '繼續包裝'}</Link>,
        ],
      }))} />
  </section>;
}
