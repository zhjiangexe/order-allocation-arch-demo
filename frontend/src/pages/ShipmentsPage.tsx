import { useCallback, useEffect, useState } from 'react';

import { listRecentOrders } from '../api/client';
import {
  expediteShipment, listReleaseQueue, releaseWave, unreleaseShipment, type ReleaseQueueEntry, type ReleaseWaveResult,
} from '../api/outbound';
import type { FacilityView, OwnerView } from '../api/types';
import { listAllFacilities } from '../api/warehouseSetup';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { Select, SelectOption } from '../components/Select';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';

/** 訂單 API 一次最多回傳的筆數。 */
const ORDER_LIMIT = 100;

type Dialog = { kind: 'release'; entries: ReleaseQueueEntry[] } | { kind: 'unrelease' | 'expedite'; entry: ReleaseQueueEntry };

/** 派工：決定哪些出貨單現在交給倉庫揀。同一位倉庫人員處理所有貨主的單，因此不跟著頁首選的貨主篩選。 */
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
  const { dispatchShipments } = usePermissions();
  const { entries, orderNos, error, reload } = useReleaseQueue(facilityId, ownerId);
  const [picked, setPicked] = useState<ReadonlySet<string>>(new Set());
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const cutoff = until ? endOfDay(until) : null;
  const beforeRelease = (entries ?? []).filter(entry => entry.status !== 'RELEASED' && (!cutoff || new Date(entry.dispatchBy) <= cutoff));
  const released = (entries ?? []).filter(entry => entry.status === 'RELEASED');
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
      orderNos.get(entry.orderId) ?? `訂單 ${entry.orderId.slice(0, 8)}`,
      ownerName(entry.ownerId),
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
        {dispatchShipments && releasable.length > 0 ? <span className={styles.push}>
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
        headers={dispatchShipments ? ['勾選', '訂單', '貨主', '出貨期限', '數量', '狀態', '操作'] : ['訂單', '貨主', '出貨期限', '數量', '狀態']}
        rows={beforeRelease.map(entry => {
          const waiting = entry.status === 'WAITING_FOR_STOCK';
          const state = <>
            {waiting ? <span className={styles.warn}>等待補貨</span> : '可以放行'}
            {entry.expeditedAt ? <span className={styles.ok}>　已調到最前面</span> : null}
          </>;
          return {
            key: entry.shipmentId,
            cells: dispatchShipments ? [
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
        headers={dispatchShipments ? ['訂單', '貨主', '出貨期限', '數量', '狀態', '操作'] : ['訂單', '貨主', '出貨期限', '數量', '狀態']}
        rows={released.map(entry => {
          const state = entry.pickingWorkReady ? '可以開始揀' : '正在決定儲位';
          return {
            key: entry.shipmentId,
            cells: dispatchShipments
              ? [...cells(entry), state, <button type="button" onClick={() => setDialog({ kind: 'unrelease', entry })}>收回</button>]
              : [...cells(entry), state],
          };
        })} />
    </section>
    {dialog?.kind === 'release' ? <ReleaseDialog entries={dialog.entries} facilityId={facilityId} ownerId={ownerId} cutoff={cutoff}
      onDone={result => finish(releaseSummary(result))} onClose={() => finish(null)} /> : null}
    {dialog?.kind === 'unrelease' || dialog?.kind === 'expedite' ? <ReasonDialog kind={dialog.kind}
      orderNo={cells(dialog.entry)[0] as string} shipmentId={dialog.entry.shipmentId}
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
    title: '收回出貨單', submitLabel: '收回', send: (shipmentId: string, reason: string) => unreleaseShipment(shipmentId, reason),
    explain: '收回後這張單回到待放行，已決定的儲位會取消，保留給這張訂單的庫存不變。',
    done: '已收回 ', unchanged: ' 已經不是「已放行」，沒有收回。',
  },
  expedite: {
    title: '調到最前面', submitLabel: '調到最前面', send: (shipmentId: string, reason: string) => expediteShipment(shipmentId, reason),
    explain: '這張單會排在待放行清單的最上面；有好幾張調過時，先調的排前面。',
    done: '已把這張單調到最前面：', unchanged: ' 已經調到最前面了。',
  },
} as const;

function ReasonDialog({ kind, orderNo, shipmentId, onDone, onClose }: {
  kind: keyof typeof REASON_DIALOGS; orderNo: string; shipmentId: string; onDone: (message: string) => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  const text = REASON_DIALOGS[kind];
  return <SaveDialog title={text.title} submitLabel={text.submitLabel} save={() => text.send(shipmentId, reason.trim())}
    onSaved={result => onDone(result.changed ? `${text.done}${orderNo}。` : `${orderNo}${text.unchanged}`)} onClose={onClose}>
    <p className={styles.big}>{orderNo}</p>
    <p className={styles.full}>{text.explain}</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function releaseSummary({ releasedShipmentIds, skippedShipmentIds }: ReleaseWaveResult) {
  return `已放行 ${releasedShipmentIds.length} 張。`
    + (skippedShipmentIds.length > 0 ? `另外 ${skippedShipmentIds.length} 張在送出前已被別人放行或取消，沒有放行。` : '');
}

/** 使用者選的那一天在本地時間的最後一刻。 */
function endOfDay(date: string) {
  return new Date(`${date}T23:59:59.999`);
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}

function useFacilities() {
  const [state, setState] = useState<{ facilities: FacilityView[] | null; error: string | null }>({ facilities: null, error: null });
  useEffect(() => {
    const controller = new AbortController();
    listAllFacilities(controller.signal)
      .then(facilities => setState({ facilities, error: null }))
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState({ facilities: null, error: cause instanceof Error ? cause.message : String(cause) });
      });
    return () => controller.abort();
  }, []);
  return state;
}

/** 重新讀取時保留原本的清單，畫面不閃動。出貨單只帶訂單編號，貨主單號另外向訂單查；查不到時顯示訂單編號的前幾碼。 */
function useReleaseQueue(facilityId: string, ownerId: string) {
  const [state, setState] = useState<{ entries: ReleaseQueueEntry[] | null; orderNos: ReadonlyMap<string, string>; error: string | null }>(
    { entries: null, orderNos: new Map(), error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    const orders = listRecentOrders(ORDER_LIMIT, controller.signal, ownerId || undefined).catch(() => []);
    Promise.all([listReleaseQueue(facilityId, ownerId, controller.signal), orders])
      .then(([entries, recent]) => {
        if (!controller.signal.aborted)
          setState({ entries, orderNos: new Map(recent.map(order => [order.orderId, order.externalOrderNo])), error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, ownerId, version]);
  return { ...state, reload };
}
