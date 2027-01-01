import { useMemo, useState } from 'react';
import { Link } from 'react-router';

import {
  expediteShipment, releaseWave, takeOverPickingWork, unreleaseShipment,
  type ReleaseQueueEntry, type ReleaseWaveResult,
} from '../api/outbound';
import type { OwnerView } from '../api/types';
import { useCurrentUser, usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { OutboundLoads } from '../components/OutboundLoads';
import { ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { Select, SelectOption } from '../components/Select';
import { useFacilities } from '../hooks/useFacilities';
import { useReleaseQueue } from '../hooks/useReleaseQueue';
import { useUserNames } from '../hooks/useUserNames';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';

type Dialog = { kind: 'release'; entries: ReleaseQueueEntry[] } | { kind: 'unrelease' | 'expedite' | 'takeover'; entry: ReleaseQueueEntry };

/** 派工：決定哪些出貨單現在交給倉庫揀，看得到每一張正在揀、等著包裝的單，並把包好的單排進班車。同一位倉庫人員處理所有貨主的單，因此不跟著頁首選的貨主篩選。 */
export function ShipmentsPage() {
  const owners = useOwnerSession()?.owners ?? [];
  const { facilities, error } = useFacilities();
  const [facilityId, setFacilityId] = useState('');
  const [ownerId, setOwnerId] = useState('');
  const [until, setUntil] = useState('');
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>出貨</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!facilities}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(facilities ?? []).map(facility =>
          <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
      <Select aria-label="貨主" value={ownerId} onValueChange={setOwnerId}>
        <SelectOption value="">全部貨主</SelectOption>
        {owners.map(owner => <SelectOption key={owner.ownerId} value={owner.ownerId}>{owner.name}（{owner.code}）</SelectOption>)}
      </Select>
      <label className={`${styles.row} ${styles.search}`}>出貨期限到這天為止
        <input type="date" value={until} onChange={event => setUntil(event.target.value)} />
      </label>
    </div>
    {error ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !facilities ? <p role="status">載入倉庫中…</p>
        : facilityId ? <Queue key={`${facilityId}:${ownerId}`} facilityId={facilityId} ownerId={ownerId} until={until} owners={owners} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Queue({ facilityId, ownerId, until, owners }: {
  facilityId: string; ownerId: string; until: string; owners: readonly OwnerView[];
}) {
  const { releaseShipments, pickShipments, packShipments } = usePermissions();
  const currentUserId = useCurrentUser()?.userId ?? null;
  const { entries, error, reload } = useReleaseQueue(facilityId, ownerId);
  const { carriers } = useCarriers();
  const userName = useUserNames(useMemo(() => (entries ?? []).map(entry => entry.pickerId), [entries]));
  const [picked, setPicked] = useState<ReadonlySet<string>>(new Set());
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const cutoff = until ? endOfDay(until) : null;
  const beforeRelease = (entries ?? []).filter(entry =>
    (entry.status === 'CREATED' || entry.status === 'WAITING_FOR_STOCK') && (!cutoff || new Date(entry.dispatchBy) <= cutoff));
  const released = (entries ?? []).filter(entry => entry.status === 'RELEASED');
  const picking = (entries ?? []).filter(entry => entry.status === 'PICKING');
  const packing = (entries ?? []).filter(entry => entry.status === 'PICKED' || entry.status === 'PACKING');
  const releasable = beforeRelease.filter(entry => entry.status === 'CREATED');
  const pickedEntries = releasable.filter(entry => picked.has(entry.shipmentId));
  const ownerName = (id: string) => owners.find(owner => owner.ownerId === id)?.name ?? id;

  // 關閉視窗也重新讀取：別人可能剛處理過同一張單。
  function finish(message: string | null) {
    setDialog(null);
    setNotice(message);
    setPicked(new Set());
    reload();
  }

  function toggle(shipmentId: string) {
    const next = new Set(picked);
    if (!next.delete(shipmentId)) next.add(shipmentId);
    setPicked(next);
  }

  function cells(entry: ReleaseQueueEntry) {
    const overdue = new Date(entry.dispatchBy).getTime() < Date.now();
    return [
      entry.externalOrderNo,
      ownerName(entry.ownerId),
      deliveryLabel(entry, carriers),
      <>{formatTime(entry.dispatchBy)}{overdue ? <span className={styles.bad}>　逾期</span> : null}</>,
      `${entry.lineCount} 項 ${entry.unitCount} 件`,
    ];
  }

  if (error && !entries) return <p role="alert">出貨單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!entries) return <p role="status">載入出貨單中…</p>;
  return <>
    {error ? <p role="alert">出貨單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    {notice ? <p role="status" className={styles.note}>{notice}</p> : null}
    <section className={styles.box}>
      <div className={styles.row}>
        <h3>待放行 {beforeRelease.length} 張</h3>
        {releaseShipments && releasable.length > 0 ? <span className={styles.push}>
          <button type="button" onClick={() => setPicked(new Set(
            pickedEntries.length === releasable.length ? [] : releasable.map(entry => entry.shipmentId)))}>
            {pickedEntries.length === releasable.length ? '全部取消' : '全部勾選'}
          </button>
          <button type="button" className={styles.main} disabled={pickedEntries.length === 0}
            onClick={() => setDialog({ kind: 'release', entries: pickedEntries })}>
            放行勾選的 {pickedEntries.length} 張
          </button>
        </span> : null}
      </div>
      <p className={styles.muted}>由上到下是建議的處理順序：調到最前面的、優先度高的、出貨期限早的排前面。放行後倉庫才會開始揀。</p>
      <DataTable label="待放行的出貨單" empty={until ? '這個期限以前沒有待放行的出貨單。' : '沒有待放行的出貨單。'}
        headers={releaseShipments ? ['勾選', '訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態', '操作'] : ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態']}
        rows={beforeRelease.map(entry => {
          const waiting = entry.status === 'WAITING_FOR_STOCK';
          const state = <>
            {waiting ? <span className={styles.warn}>等待補貨</span> : '可以放行'}
            {entry.expeditedAt ? <span className={styles.ok}>　已調到最前面</span> : null}
          </>;
          return {
            key: entry.shipmentId,
            cells: releaseShipments ? [
              waiting ? null : <input type="checkbox" aria-label={`勾選 ${cells(entry)[0] as string}`}
                checked={picked.has(entry.shipmentId)} onChange={() => toggle(entry.shipmentId)} />,
              ...cells(entry), state,
              entry.expeditedAt ? null : <button type="button" onClick={() => setDialog({ kind: 'expedite', entry })}>調到最前面</button>,
            ] : [...cells(entry), state],
          };
        })} />
    </section>
    <section className={styles.box}>
      <h3>已放行，等待揀貨 {released.length} 張</h3>
      <p className={styles.muted}>開始揀貨以後就不能收回；要停止出貨請取消訂單。</p>
      <DataTable label="已放行的出貨單" empty="沒有已放行、等待揀貨的出貨單。"
        headers={releaseShipments ? ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態', '操作'] : ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態']}
        rows={released.map(entry => {
          const state = entry.pickingWorkReady ? '可以開始揀' : '正在決定儲位';
          return {
            key: entry.shipmentId,
            cells: releaseShipments
              ? [...cells(entry), state, <button type="button" onClick={() => setDialog({ kind: 'unrelease', entry })}>收回</button>]
              : [...cells(entry), state],
          };
        })} />
    </section>
    <section className={styles.box}>
      <h3>揀貨中 {picking.length} 張</h3>
      <p className={styles.muted}>一張單由一個人揀到完。原本的人不能繼續時，由另一個人接手，已經揀好的部分照算。缺貨停下來的單，補貨上架後會自動回到待揀清單。</p>
      <DataTable label="揀貨中的出貨單" empty="沒有正在揀的出貨單。"
        headers={pickShipments ? ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '揀貨人', '進度', '操作'] : ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '揀貨人', '進度']}
        rows={picking.map(entry => {
          const progress = pickingProgress(entry);
          const picker = entry.waitingForStock ? '沒有人' : userName(entry.pickerId);
          const mine = entry.pickerId === currentUserId;
          return {
            key: entry.shipmentId,
            cells: pickShipments ? [
              ...cells(entry), picker, progress,
              entry.waitingForStock ? null : mine ? <span className={styles.muted}>在你手上</span>
                : <button type="button" onClick={() => setDialog({ kind: 'takeover', entry })}>接手</button>,
            ] : [...cells(entry), picker, progress],
          };
        })} />
    </section>
    <section className={styles.box}>
      <h3>待包裝 {packing.length} 張</h3>
      <p className={styles.muted}>揀完的出貨單在這裡等裝箱。箱子都建好、數量和揀到的一樣，才能完成包裝。</p>
      <DataTable label="待包裝的出貨單" empty="沒有等著包裝的出貨單。"
        headers={packShipments ? ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態', '操作'] : ['訂單', '貨主', '怎麼送', '出貨期限', '數量', '狀態']}
        rows={packing.map(entry => {
          const state = packingStateLabel(entry);
          return {
            key: entry.shipmentId,
            cells: packShipments
              ? [...cells(entry), state, <Link to={`/packing/${entry.shipmentId}`}>包裝</Link>]
              : [...cells(entry), state],
          };
        })} />
    </section>
    <OutboundLoads facilityId={facilityId} entries={entries} carriers={carriers} ownerName={ownerName} onChanged={reload} />
    {dialog?.kind === 'release' ? <ReleaseDialog entries={dialog.entries} facilityId={facilityId} ownerId={ownerId} cutoff={cutoff}
      onDone={result => finish(releaseSummary(result))} onClose={() => finish(null)} /> : null}
    {dialog && dialog.kind !== 'release' ? <ReasonDialog kind={dialog.kind} orderNo={dialog.entry.externalOrderNo} entry={dialog.entry}
      onDone={finish} onClose={() => finish(null)} /> : null}
  </>;
}

function ReleaseDialog({ entries, facilityId, ownerId, cutoff, onDone, onClose }: {
  entries: readonly ReleaseQueueEntry[]; facilityId: string; ownerId: string; cutoff: Date | null;
  onDone: (result: ReleaseWaveResult) => void; onClose: () => void;
}) {
  // 送出失敗後重送仍是同一次放行，不會放行兩次。
  const [waveId] = useState(() => crypto.randomUUID());
  const units = entries.reduce((sum, entry) => sum + entry.unitCount, 0);
  return <SaveDialog title="放行出貨單" submitLabel="放行" onSaved={onDone} onClose={onClose}
    save={() => releaseWave({
      waveId, facilityId, shipmentIds: entries.map(entry => entry.shipmentId),
      ...(ownerId ? { ownerId } : {}), ...(cutoff ? { dispatchByCutoff: cutoff.toISOString() } : {}),
    })}>
    <p className={styles.big}>{entries.length} 張出貨單，共 {units} 件</p>
    <p className={styles.full}>放行後系統會決定每一件從哪個儲位拿，倉庫就可以開始揀。還沒開始揀的單可以再收回。</p>
  </SaveDialog>;
}

const REASON_DIALOGS = {
  unrelease: {
    title: '收回出貨單', submitLabel: '收回', send: (entry: ReleaseQueueEntry, reason: string) => unreleaseShipment(entry.shipmentId, reason),
    explain: '收回後這張單回到待放行，已決定的儲位會取消，保留給這張訂單的庫存不變。',
    done: (orderNo: string) => `已收回 ${orderNo}。`, unchanged: ' 已經不是「已放行」，沒有收回。',
  },
  expedite: {
    title: '調到最前面', submitLabel: '調到最前面', send: (entry: ReleaseQueueEntry, reason: string) => expediteShipment(entry.shipmentId, reason),
    explain: '這張單會排在待放行清單的最上面；有好幾張調過時，先調的排前面。',
    done: (orderNo: string) => `已把這張單調到最前面：${orderNo}。`, unchanged: ' 已經調到最前面了。',
  },
  takeover: {
    title: '接手揀貨', submitLabel: '接手',
    // 揀貨中的單一定有揀貨工作。
    send: (entry: ReleaseQueueEntry, reason: string) => takeOverPickingWork(entry.pickingWorkId ?? '', reason),
    explain: '接手後這張單改由你揀，原本的人不能再確認；已經揀好的部分照算。你手上還有沒揀完的單時不能接手。',
    done: (orderNo: string) => `已接手 ${orderNo}，請到「揀貨」頁繼續。`, unchanged: ' 已經在你手上了。',
  },
} as const;

function ReasonDialog({ kind, orderNo, entry, onDone, onClose }: {
  kind: keyof typeof REASON_DIALOGS; orderNo: string; entry: ReleaseQueueEntry; onDone: (message: string) => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  const text = REASON_DIALOGS[kind];
  return <SaveDialog title={text.title} submitLabel={text.submitLabel} save={(): Promise<{ changed: boolean }> => text.send(entry, reason.trim())}
    onSaved={result => onDone(result.changed ? text.done(orderNo) : `${orderNo}${text.unchanged}`)} onClose={onClose}>
    <p className={styles.big}>{orderNo}</p>
    <p className={styles.full}>{text.explain}</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function releaseSummary({ releasedShipmentIds, skippedShipmentIds }: ReleaseWaveResult) {
  return `已放行 ${releasedShipmentIds.length} 張。`
    + (skippedShipmentIds.length > 0 ? `另外 ${skippedShipmentIds.length} 張在送出前已被別人放行或取消，沒有放行。` : '');
}

/** 揀到第幾筆；缺貨時說缺幾件、已揀的貨放在哪裡，以及是不是補到貨了。 */
function pickingProgress(entry: ReleaseQueueEntry) {
  const done = `已揀 ${entry.confirmedPickTaskCount}／${entry.pickTaskCount} 筆`;
  const place = entry.holdingPlace ? `，已揀的放在 ${entry.holdingPlace}` : '';
  if (entry.waitingForStock && entry.shortUnitCount === 0) return <span className={styles.ok}>補到貨了，等人接著揀{place}</span>;
  if (entry.shortUnitCount === 0) return done;
  return <>{done}　<span className={styles.bad}>缺 {entry.shortUnitCount} 件</span>{entry.waitingForStock ? `，等補貨${place}` : ''}</>;
}

/** 還沒有人開始包、或已經建了幾箱。 */
export function packingStateLabel(entry: ReleaseQueueEntry) {
  return entry.status === 'PICKED' ? '還沒開始包' : `包裝中，已建 ${entry.cartonCount} 箱`;
}

/** 使用者選的那一天在本地時間的最後一刻。 */
function endOfDay(date: string) {
  return new Date(`${date}T23:59:59.999`);
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}
