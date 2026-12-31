import { useCallback, useState } from 'react';
import type { ReactNode } from 'react';

import {
  addShipmentsToLoad, changeLoad, listLoadRecords, openLoad,
  type AddShipmentsResult, type LoadRecord, type LoadShipment, type OutboundLoad, type ReleaseQueueEntry,
} from '../api/outbound';
import type { CarrierView, DockDoorView } from '../api/types';
import { usePermissions } from '../auth/AuthGate';
import { deliveryLabel } from '../hooks/useCarriers';
import { useLoads } from '../hooks/useLoads';
import { deliveryMethodLabel, loadRecordTypeLabel, shipmentStatusLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { DataTable } from './DataTable';
import { Field, ReasonField } from './Field';
import { LoadHandoverActions } from './LoadHandoverActions';
import { RecordList } from './RecordList';
import { RecordsDialog } from './RecordsDialog';
import { RemoveShipmentDialog } from './RemoveShipmentDialog';
import { SaveDialog } from './SaveDialog';
import { Select, SelectOption } from './Select';

type Dialog = { kind: 'open' } | { kind: 'change' | 'add' | 'records'; load: OutboundLoad }
  | { kind: 'remove'; load: OutboundLoad; shipment: LoadShipment };

const CARRIER_PREFIX = 'CARRIER:';

/**
 * 「出貨」頁的班車：開車、決定載哪些單，並看得到每班車還差什麼。
 *
 * @param entries 出貨頁已經讀到的出貨單；還沒排班車的從這裡挑
 * @param onChanged 排單或移出後，讓出貨頁重新讀取
 */
export function OutboundLoads({ facilityId, entries, carriers, ownerName, onChanged }: {
  facilityId: string; entries: readonly ReleaseQueueEntry[]; carriers: readonly CarrierView[] | null;
  ownerName: (ownerId: string) => string; onChanged: () => void;
}) {
  const { planLoads } = usePermissions();
  const { loads, dockDoors, error, reload } = useLoads(facilityId);
  const [shownId, setShownId] = useState<string | null>(null);
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const [notice, setNotice] = useState<ReactNode>(null);

  // 關閉視窗也重新讀取：別人可能剛處理過同一班車。
  function finish(message: ReactNode) {
    setDialog(null);
    setNotice(message);
    reload();
    onChanged();
  }

  if (error && !loads) return <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!loads) return <p role="status">載入班車中…</p>;
  const shown = loads.find(load => load.loadId === shownId);
  const packedWithoutLoad = entries.filter(entry => entry.loadId === null && (entry.status === 'PACKED' || entry.status === 'STAGED')).length;
  const usableDoors = dockDoors.filter(dockDoor => !dockDoor.disabled);
  const close = () => finish(null);
  return <>
    <section className={styles.box}>
      {error ? <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
      <div className={styles.row}>
        <h3>班車 {loads.length} 班</h3>
        <span className={styles.push}>
          <button type="button" onClick={() => finish(null)}>重新整理班車</button>
          {planLoads ? <button type="button" className={styles.main} onClick={() => setDialog({ kind: 'open' })}>開班車</button> : null}
        </span>
      </div>
      <p className={styles.muted}>先把出貨單排進班車，倉庫人員才知道箱子要放到哪個門口。還沒包好的也可以先排。</p>
      {packedWithoutLoad > 0 ? <p className={styles.warn}>有 {packedWithoutLoad} 張單包好了，但還沒排進班車。</p> : null}
      {notice ? <p role="status" className={styles.note}>{notice}</p> : null}
      <DataTable label="班車" empty="還沒有班車。" headers={['預計離開', '怎麼送', '門口', '還沒包', '還沒到門口', '已到門口', '已上車', '操作']}
        rows={loads.map(load => ({
          key: load.loadId,
          cells: [
            formatTime(load.plannedDepartureAt), deliveryLabel(load, carriers), load.dockDoorCode,
            `${inProgress(load, 'NOT_PACKED').length} 張`, `${inProgress(load, 'NOT_AT_DOOR').length} 張`, `${inProgress(load, 'AT_DOOR').length} 張`,
            `${inProgress(load, 'LOADED').length} 張`,
            <span className={styles.rowActions}>
              <button type="button" aria-expanded={load.loadId === shownId} aria-label={`查看 ${loadName(load, carriers)}`}
                onClick={() => setShownId(load.loadId === shownId ? null : load.loadId)}>{load.loadId === shownId ? '收起' : '查看'}</button>
              {inProgress(load, 'CANCELLED').length > 0 ? <span className={styles.bad}>有取消的單</span> : null}
              {load.status === 'LOADING_CLOSED' ? <span className={styles.ok}>已停止加箱</span> : null}
            </span>,
          ],
        }))} />
    </section>
    {shown ? <LoadDetail facilityId={facilityId} load={shown} carriers={carriers} ownerName={ownerName} planLoads={planLoads}
      onDialog={setDialog} onChanged={finish} /> : null}
    {dialog?.kind === 'open' ? <OpenLoadDialog facilityId={facilityId} carriers={carriers} dockDoors={usableDoors}
      onOpened={loadId => { setShownId(loadId); finish('已開班車，接著把出貨單加進來。'); }} onClose={close} /> : null}
    {dialog?.kind === 'change' ? <ChangeLoadDialog facilityId={facilityId} load={dialog.load} dockDoors={dockDoors}
      onSaved={changed => finish(changed ? '已修改班車。' : '內容沒有改變。')} onClose={close} /> : null}
    {dialog?.kind === 'add' ? <AddShipmentsDialog facilityId={facilityId} load={dialog.load} carriers={carriers} ownerName={ownerName}
      candidates={entries.filter(entry => entry.loadId === null
        && entry.deliveryMethod === dialog.load.deliveryMethod && entry.carrierId === dialog.load.carrierId)}
      onSaved={result => finish(addedSummary(result))} onClose={close} /> : null}
    {dialog?.kind === 'remove' ? <RemoveShipmentDialog facilityId={facilityId} load={dialog.load} shipment={dialog.shipment}
      onSaved={() => finish(`已把 ${dialog.shipment.externalOrderNo} 移出班車。`)} onClose={close} /> : null}
    {dialog?.kind === 'records' ? <RecordsDialog title={`${loadName(dialog.load, carriers)} 的紀錄`} onClose={() => setDialog(null)}>
      <LoadRecords facilityId={facilityId} loadId={dialog.load.loadId} />
    </RecordsDialog> : null}
  </>;
}

function LoadDetail({ facilityId, load, carriers, ownerName, planLoads, onDialog, onChanged }: {
  facilityId: string; load: OutboundLoad; carriers: readonly CarrierView[] | null; ownerName: (ownerId: string) => string; planLoads: boolean;
  onDialog: (dialog: Dialog) => void; onChanged: (message: ReactNode) => void;
}) {
  const cancelled = inProgress(load, 'CANCELLED');
  const table = (title: string, shipments: LoadShipment[], detail: (shipment: LoadShipment) => string) => <>
    <h4>{title} {shipments.length} 張</h4>
    {shipments.length === 0 ? null : <DataTable label={`這班車${title}的出貨單`}
      headers={['訂單', '貨主', '出貨期限', '目前狀態', '箱子', ...(planLoads ? ['操作'] : [])]}
      rows={shipments.map(shipment => ({
        key: shipment.shipmentId,
        cells: [
          shipment.externalOrderNo, ownerName(shipment.ownerId),
          <>{formatTime(shipment.dispatchBy)}{shipment.progress !== 'CANCELLED' && isLate(shipment, load) ? <span className={styles.bad}>　班車晚於期限</span> : null}</>,
          shipmentStatusLabel(shipment.status), detail(shipment),
          ...(planLoads ? [
            <button type="button" aria-label={`移出 ${shipment.externalOrderNo}`} onClick={() => onDialog({ kind: 'remove', load, shipment })}>移出</button>,
          ] : []),
        ],
      }))} />}
  </>;
  return <section className={styles.box} aria-label="班車內容">
    <div className={styles.row}>
      <h3>{loadName(load, carriers)}</h3>
      <span className={styles.status}>門口 {load.dockDoorCode}</span>
      <span className={styles.push}>
        <button type="button" onClick={() => onDialog({ kind: 'records', load })}>班車紀錄</button>
        {planLoads && load.status === 'OPEN' ? <>
          <button type="button" onClick={() => onDialog({ kind: 'change', load })}>換門口或改時間</button>
          <button type="button" className={styles.main} onClick={() => onDialog({ kind: 'add', load })}>加入出貨單</button>
        </> : null}
        <LoadHandoverActions facilityId={facilityId} load={load} onChanged={onChanged} />
      </span>
    </div>
    {cancelled.length > 0 ? <>
      <p role="alert" className={styles.bad}>這些訂單已經取消，但是箱子還在門口或車上。請把箱子拿走，再按「移出」。</p>
      {table('已取消', cancelled, shipment => `在 ${[...shipment.occupiedDockDoorCodes, ...(shipment.cartonsLoaded > 0 ? [`車上 ${shipment.cartonsLoaded} 箱`] : [])].join('、')}`)}
    </> : null}
    {table('還沒包', inProgress(load, 'NOT_PACKED'), shipment => (shipment.cartonCount === 0 ? '還沒有箱子' : `已建 ${shipment.cartonCount} 箱`))}
    {table('還沒到門口', inProgress(load, 'NOT_AT_DOOR'), shipment => notAtDoorLabel(shipment, load))}
    {table('已到門口', inProgress(load, 'AT_DOOR'), atDoorLabel)}
    {table('已上車', inProgress(load, 'LOADED'), shipment => `${shipment.cartonCount} 箱都上車了`)}
  </section>;
}

function OpenLoadDialog({ facilityId, carriers, dockDoors, onOpened, onClose }: {
  facilityId: string; carriers: readonly CarrierView[] | null; dockDoors: readonly DockDoorView[];
  onOpened: (loadId: string) => void; onClose: () => void;
}) {
  // 送出失敗後重送仍是同一班車，不會開兩班。
  const [loadId] = useState(() => crypto.randomUUID());
  const [delivery, setDelivery] = useState('');
  const [dockDoorId, setDockDoorId] = useState('');
  const [departure, setDeparture] = useState('');
  return <SaveDialog title="開班車" submitLabel="開班車" blocked={!delivery || !dockDoorId} onSaved={() => onOpened(loadId)} onClose={onClose}
    save={() => openLoad(facilityId, {
      loadId, dockDoorId, plannedDepartureAt: new Date(departure).toISOString(),
      ...(delivery.startsWith(CARRIER_PREFIX) ? { deliveryMethod: 'CARRIER', carrierId: delivery.slice(CARRIER_PREFIX.length) } : { deliveryMethod: delivery }),
    })}>
    <Field label="由誰載">
      <Select aria-label="由誰載" value={delivery} onValueChange={setDelivery}>
        <SelectOption value="">請選擇</SelectOption>
        {(carriers ?? []).map(carrier => <SelectOption key={carrier.carrierId} value={`${CARRIER_PREFIX}${carrier.carrierId}`}>
          {`${carrier.name}（${carrier.code}）${carrier.disabled ? '（已停用）' : ''}`}</SelectOption>)}
        <SelectOption value="OWN_FLEET">{deliveryMethodLabel('OWN_FLEET')}</SelectOption>
        <SelectOption value="OWNER_PICKUP">{deliveryMethodLabel('OWNER_PICKUP')}</SelectOption>
      </Select>
    </Field>
    <DoorField dockDoors={dockDoors} value={dockDoorId} onChange={setDockDoorId} />
    <DepartureField value={departure} onChange={setDeparture} />
    {dockDoors.length === 0 ? <p className={`${styles.full} ${styles.warn}`}>這座倉庫沒有可以用的門口，請先到「倉庫與儲位」新增門口。</p> : null}
  </SaveDialog>;
}

function ChangeLoadDialog({ facilityId, load, dockDoors, onSaved, onClose }: {
  facilityId: string; load: OutboundLoad; dockDoors: readonly DockDoorView[]; onSaved: (changed: boolean) => void; onClose: () => void;
}) {
  const [dockDoorId, setDockDoorId] = useState(load.dockDoorId);
  const [departure, setDeparture] = useState(toLocalInput(load.plannedDepartureAt));
  const [reason, setReason] = useState('');
  const moving = load.shipments.reduce((sum, shipment) => sum + (shipment.progress === 'CANCELLED' ? 0 : shipment.cartonsAtDoor), 0);
  return <SaveDialog title="換門口或改時間" submitLabel="儲存" onSaved={({ changed }) => onSaved(changed)} onClose={onClose}
    save={() => changeLoad(facilityId, load.loadId, {
      dockDoorId, reason: reason.trim(),
      // 時間沒有動過就送原本的值，畫面只精確到分鐘。
      plannedDepartureAt: departure === toLocalInput(load.plannedDepartureAt) ? load.plannedDepartureAt : new Date(departure).toISOString(),
    })}>
    <DoorField dockDoors={dockDoors.filter(dockDoor => !dockDoor.disabled || dockDoor.dockDoorId === load.dockDoorId)}
      value={dockDoorId} onChange={setDockDoorId} />
    <DepartureField value={departure} onChange={setDeparture} />
    {dockDoorId !== load.dockDoorId && moving > 0
      ? <p className={`${styles.full} ${styles.warn}`}>已經有 {moving} 箱放在 {load.dockDoorCode}，換門後要搬到新的門口，再掃一次。</p> : null}
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function AddShipmentsDialog({ facilityId, load, carriers, candidates, ownerName, onSaved, onClose }: {
  facilityId: string; load: OutboundLoad; carriers: readonly CarrierView[] | null; candidates: readonly ReleaseQueueEntry[];
  ownerName: (ownerId: string) => string; onSaved: (result: AddShipmentsResult) => void; onClose: () => void;
}) {
  const [picked, setPicked] = useState<ReadonlySet<string>>(new Set());
  const pickedIds = candidates.filter(entry => picked.has(entry.shipmentId)).map(entry => entry.shipmentId);
  function toggle(shipmentId: string) {
    const next = new Set(picked);
    if (!next.delete(shipmentId)) next.add(shipmentId);
    setPicked(next);
  }
  return <SaveDialog title="加入出貨單" submitLabel={`加入勾選的 ${pickedIds.length} 張`} blocked={pickedIds.length === 0} onSaved={onSaved} onClose={onClose}
    save={() => addShipmentsToLoad(facilityId, load.loadId, pickedIds)}>
    <p className={styles.full}>只列出由「{deliveryLabel(load, carriers)}」送、還沒排班車的單。</p>
    {candidates.length === 0 ? <p className={`${styles.full} ${styles.muted}`}>目前沒有可以加入的出貨單。</p>
      : <ul className={styles.skuList} aria-label="可以加入的出貨單">
        {candidates.map(entry => <li key={entry.shipmentId}>
          <label>
            <span className={styles.pick}>
              <input type="checkbox" checked={picked.has(entry.shipmentId)} onChange={() => toggle(entry.shipmentId)} />
              {entry.externalOrderNo}　{ownerName(entry.ownerId)}
            </span>
            <small>{shipmentStatusLabel(entry.status)}，期限 {formatTime(entry.dispatchBy)}
              {isLate(entry, load) ? <span className={styles.bad}>　班車晚於期限</span> : null}</small>
          </label>
        </li>)}
      </ul>}
  </SaveDialog>;
}

function DoorField({ dockDoors, value, onChange }: { dockDoors: readonly DockDoorView[]; value: string; onChange: (dockDoorId: string) => void }) {
  return <Field label="門口">
    <Select aria-label="門口" value={value} onValueChange={onChange}>
      <SelectOption value="">請選擇</SelectOption>
      {dockDoors.map(dockDoor =>
        <SelectOption key={dockDoor.dockDoorId} value={dockDoor.dockDoorId}>{`${dockDoor.name}（${dockDoor.code}）`}</SelectOption>)}
    </Select>
  </Field>;
}

function DepartureField({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  return <Field label="預計離開時間">
    <input type="datetime-local" required value={value} onChange={event => onChange(event.target.value)} />
  </Field>;
}

function LoadRecords({ facilityId, loadId }: { facilityId: string; loadId: string }) {
  const load = useCallback((signal: AbortSignal) => listLoadRecords(facilityId, loadId, signal), [facilityId, loadId]);
  return <RecordList label="班車紀錄" load={load} empty="這班車還沒有紀錄。" title={entry => loadRecordTypeLabel(entry.type)} changes={recordChanges} />;
}

function recordChanges(entry: LoadRecord): string[] {
  switch (entry.type) {
    case 'OPENED':
      return [`門口：${entry.dockDoorCode}`, `預計離開：${formatTime(entry.plannedDepartureAt)}`];
    case 'CHANGED':
      return [
        ...(entry.dockDoorCodeBefore === entry.dockDoorCode ? [] : [`門口：${entry.dockDoorCodeBefore} → ${entry.dockDoorCode}`]),
        ...(entry.plannedDepartureAtBefore === entry.plannedDepartureAt ? []
          : [`預計離開：${formatTime(entry.plannedDepartureAtBefore ?? '')} → ${formatTime(entry.plannedDepartureAt)}`]),
      ];
    case 'SHIPMENT_ADDED':
    case 'SHIPMENT_REMOVED':
      return [`訂單：${entry.externalOrderNo}`];
    case 'HANDED_OVER':
      return entry.receiverName ? [`司機或取貨人：${entry.receiverName}`] : [];
    case 'LOADING_CLOSED':
    case 'CANCELLED':
      return [];
  }
}

const inProgress = (load: OutboundLoad, progress: LoadShipment['progress']) => load.shipments.filter(shipment => shipment.progress === progress);

const loadName = (load: OutboundLoad, carriers: readonly CarrierView[] | null) =>
  `${formatTime(load.plannedDepartureAt)} ${deliveryLabel(load, carriers)}`;

const isLate = (shipment: { dispatchBy: string }, load: OutboundLoad) => new Date(load.plannedDepartureAt) > new Date(shipment.dispatchBy);

function notAtDoorLabel(shipment: LoadShipment, load: OutboundLoad) {
  const elsewhere = shipment.occupiedDockDoorCodes.filter(code => code !== load.dockDoorCode);
  return `已到 ${shipment.cartonsAtDoor + shipment.cartonsLoaded}／${shipment.cartonCount} 箱`
    + (elsewhere.length > 0 ? `，有箱子在 ${elsewhere.join('、')}，要搬過來` : '');
}

function atDoorLabel(shipment: LoadShipment) {
  const arrived = shipment.cartonsAtDoor + shipment.cartonsLoaded === shipment.cartonCount ? '都到了' : '（不用集貨）';
  return `${shipment.cartonCount} 箱${arrived}` + (shipment.cartonsLoaded > 0 ? `，${shipment.cartonsLoaded} 箱已上車` : '');
}

function addedSummary({ addedShipmentIds, skippedShipmentIds }: AddShipmentsResult) {
  return `已加入 ${addedShipmentIds.length} 張。`
    + (skippedShipmentIds.length > 0 ? `另外 ${skippedShipmentIds.length} 張在送出前已經排到別班車、取消或交運，沒有加入。` : '');
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}

/** `datetime-local` 欄位要的格式，用瀏覽器的時區。 */
function toLocalInput(value: string) {
  const date = new Date(value);
  return new Date(date.getTime() - date.getTimezoneOffset() * 60_000).toISOString().slice(0, 16);
}
