import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import type { FormEvent } from 'react';

import { confirmPick, getCurrentPickingWork, startPicking, type PickConfirmation, type PickTask, type PickingWork } from '../api/outbound';
import type { OwnerView } from '../api/types';
import { DataTable } from '../components/DataTable';
import { Field, ReasonField } from '../components/Field';
import { Select, SelectOption } from '../components/Select';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { useCatalogState } from '../hooks/useCatalog';
import { useUserNames } from '../hooks/useUserNames';
import { useWarehouses, type Warehouse } from '../hooks/useWarehouses';
import { errorLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';

/** 揀貨：一次領一張出貨單，照畫面走到儲位、掃儲位和商品、確認數量，整張揀完再領下一張。 */
export function PickingPage() {
  const { warehouses, error } = useWarehouses();
  const [facilityId, setFacilityId] = useState('');
  const warehouse = warehouses?.find(candidate => candidate.facilityId === facilityId);
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>揀貨</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!warehouses}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(warehouses ?? []).map(candidate =>
          <SelectOption key={candidate.facilityId} value={candidate.facilityId}>{candidate.name}（{candidate.code}）</SelectOption>)}
      </Select>
    </div>
    {error && !warehouses ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !warehouses ? <p role="status">載入倉庫中…</p>
        : warehouse ? <Picking key={warehouse.facilityId} warehouse={warehouse} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Picking({ warehouse }: { warehouse: Warehouse }) {
  const { work, loaded, error, reload, show } = useCurrentWork(warehouse.facilityId);
  // 包一層物件：沒有單可領（null）和送出失敗要分得出來。
  const { state: starting, run: start } = useAsyncAction(async () => ({ work: await startPicking(warehouse.facilityId) }));
  const [nothingToPick, setNothingToPick] = useState(false);

  async function startNext() {
    setNothingToPick(false);
    const started = await start();
    if (!started) return;
    show(started.work);
    setNothingToPick(started.work === null);
  }

  if (error && !loaded) return <p role="alert">揀貨工作載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!loaded) return <p role="status">載入揀貨工作中…</p>;
  const startButton = (label: string) =>
    <button type="button" className={styles.main} disabled={starting.status === 'pending'} onClick={() => void startNext()}>{label}</button>;
  const startResult = <>
    {nothingToPick ? <p role="status" className={styles.note}>現在沒有可以揀的出貨單。主管放行以後再按一次。</p> : null}
    {starting.status === 'failure' ? <p role="alert">{errorLabel(starting.message)}</p> : null}
  </>;
  if (!work) {
    return <section className={styles.box}>
      <h3>手上沒有揀貨工作</h3>
      <p className={styles.muted}>按下以後，系統會把排最前面的一張出貨單交給你，別人不會領到同一張。</p>
      <div className={styles.row}>{startButton('開始揀貨')}</div>
      {startResult}
    </section>;
  }
  return <>
    {error ? <p role="alert">揀貨工作載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    <Work work={work} warehouse={warehouse} onChanged={show} onReload={reload} />
    {work.status === 'COMPLETED' ? <section className={styles.box}>
      <p className={styles.big}>{work.externalOrderNo} 揀完了。</p>
      <div className={styles.row}>{startButton('領下一張')}</div>
      {startResult}
    </section> : null}
  </>;
}

function Work({ work, warehouse, onChanged, onReload }: {
  work: PickingWork; warehouse: Warehouse; onChanged: (work: PickingWork) => void; onReload: () => void;
}) {
  const owner = useOwner(work.ownerId);
  const { catalog, error: catalogError } = useCatalogState(owner);
  const userName = useUserNames(useMemo(() => work.pickTasks.map(task => task.pickedBy), [work.pickTasks]));
  const locationCode = (locationId: string) =>
    warehouse.locations.find(location => location.locationId === locationId)?.code ?? locationId;
  const productName = (skuCode: string) => {
    const sku = catalog.findSku(work.ownerId, skuCode);
    return sku ? `${sku.productName} ${sku.specName}（${skuCode}）` : skuCode;
  };
  // 照儲位代碼的順序走，不來回折返。
  const tasks = [...work.pickTasks].sort((left, right) =>
    locationCode(left.sourceLocationId).localeCompare(locationCode(right.sourceLocationId)) || left.skuCode.localeCompare(right.skuCode));
  const next = tasks.find(task => task.status === 'PENDING');
  const confirmed = tasks.filter(task => task.status !== 'PENDING').length;

  return <section className={styles.box}>
    <div className={styles.row}>
      <h3>{work.externalOrderNo}</h3>
      <span>{owner.name}</span>
      <span>出貨期限 {formatTime(work.dispatchBy)}</span>
      <span className={styles.status}>已揀 {confirmed}／{tasks.length} 筆</span>
      <span className={styles.push}><button type="button" onClick={onReload}>重新整理</button></span>
    </div>
    {catalogError ? <p role="alert">商品資料載入失敗，暫時只能顯示編碼，條碼也要改掃規格編碼：{catalogError}</p> : null}
    {work.stoppedByCancellation
      ? <p role="alert" className={styles.bad}>這張訂單已經取消，請停止揀貨，把已經拿的貨放回原來的儲位。</p>
      : next ? <ConfirmForm key={next.pickTaskId} task={next} locationCode={locationCode(next.sourceLocationId)}
        productName={productName(next.skuCode)} onConfirmed={onChanged}
        resolveLocation={code => warehouse.locations.find(location => sameCode(location.code, code))?.locationId}
        resolveSku={scanned => catalog.findSkuByScan(work.ownerId, scanned)?.skuCode ?? scanned} /> : null}
    <DataTable label="這張單要揀的貨" headers={['儲位', '商品', '效期', '數量', '狀態', '揀貨人']}
      rows={tasks.map(task => ({
        key: task.pickTaskId,
        cells: [
          locationCode(task.sourceLocationId), productName(task.skuCode), task.expiryDate ?? '無', `${task.requestedQuantity} 件`,
          task.status === 'PENDING' ? '待揀' : <span className={styles.ok}>已揀{task.unscannableReason ? '（沒有掃描）' : ''}</span>,
          task.status === 'PENDING' ? '' : userName(task.pickedBy),
        ],
      }))} />
  </section>;
}

/** 下一筆要揀的貨。掃碼槍掃完會送出 Enter：掃完儲位跳到商品，兩個都掃了才送出。 */
function ConfirmForm({ task, locationCode, productName, resolveLocation, resolveSku, onConfirmed }: {
  task: PickTask; locationCode: string; productName: string;
  resolveLocation: (code: string) => string | undefined; resolveSku: (scanned: string) => string;
  onConfirmed: (work: PickingWork) => void;
}) {
  const [location, setLocation] = useState('');
  const [product, setProduct] = useState('');
  const [quantity, setQuantity] = useState(String(task.requestedQuantity));
  const [expiryConfirmed, setExpiryConfirmed] = useState(false);
  const [unscannable, setUnscannable] = useState(false);
  const [reason, setReason] = useState('');
  const [unknownLocation, setUnknownLocation] = useState<string | null>(null);
  const productInput = useRef<HTMLInputElement>(null);
  const { state, run } = useAsyncAction((confirmation: PickConfirmation) => confirmPick(task.pickTaskId, confirmation));
  const pending = state.status === 'pending';

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending) return;
    setUnknownLocation(null);
    const scannedLocation = location.trim();
    const scannedProduct = product.trim();
    const scannedLocationId = scannedLocation === '' ? undefined : resolveLocation(scannedLocation);
    if (scannedLocation !== '' && !scannedLocationId) {
      setUnknownLocation(scannedLocation);
      return;
    }
    const confirmed = await run({
      quantity: Number(quantity),
      ...(scannedLocationId ? { scannedLocationId } : {}),
      ...(scannedProduct === '' ? {} : { scannedSkuCode: resolveSku(scannedProduct) }),
      ...(task.mixedExpiry && task.expiryDate ? { expiryConfirmed, confirmedExpiryDate: task.expiryDate } : {}),
      ...(unscannable ? { unscannableReason: reason.trim() } : {}),
    });
    if (confirmed) onConfirmed(confirmed);
  }

  return <form onSubmit={event => void submit(event)}>
    <fieldset disabled={pending} className={styles.putaway}>
      <legend>下一筆</legend>
      <p className={styles.big}>到儲位 {locationCode}，拿 {productName} {task.requestedQuantity} 件</p>
      {task.expiryDate ? <p className={styles.full}>效期 {task.expiryDate}</p> : null}
      <Field label="掃儲位">
        <input autoFocus required={!unscannable} maxLength={64} value={location} onChange={event => setLocation(event.target.value)}
          onKeyDown={event => {
            if (event.key === 'Enter' && product.trim() === '' && !unscannable) {
              event.preventDefault();
              productInput.current?.focus();
            }
          }} />
      </Field>
      <Field label="掃商品">
        <input ref={productInput} required={!unscannable} maxLength={64} placeholder="條碼或規格編碼" value={product}
          onChange={event => setProduct(event.target.value)} />
      </Field>
      <Field label="數量">
        <input type="number" required min={0} className={styles.quantity} value={quantity} onChange={event => setQuantity(event.target.value)} />
      </Field>
      {task.mixedExpiry && task.expiryDate ? <label className={`${styles.pick} ${styles.full}`}>
        <input type="checkbox" required checked={expiryConfirmed} onChange={event => setExpiryConfirmed(event.target.checked)} />
        <span><span className={styles.warn}>這個儲位同一個商品有不同效期。</span>我確認拿的是效期 {task.expiryDate} 的貨</span>
      </label> : null}
      <label className={`${styles.pick} ${styles.full}`}>
        <input type="checkbox" checked={unscannable} onChange={event => setUnscannable(event.target.checked)} />
        無法掃描（標籤破損、掃碼槍故障）
      </label>
      {unscannable ? <ReasonField label="無法掃描的原因" value={reason} onChange={setReason} /> : null}
      <button type="submit" className={styles.main}>確認揀貨</button>
      {unknownLocation ? <p role="alert" className={`${styles.full} ${styles.bad}`}>這座倉庫沒有儲位「{unknownLocation}」，請再掃一次。</p> : null}
      {state.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(state.message)}</p> : null}
    </fieldset>
  </form>;
}

function sameCode(left: string, right: string) {
  return left.trim().toUpperCase() === right.trim().toUpperCase();
}

function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}

/** 倉庫人員看得到所有貨主；清單還沒載入或查不到時先用編號，物件保持同一個才不會重複載入商品。 */
function useOwner(ownerId: string): OwnerView {
  const owners = useOwnerSession()?.owners;
  return useMemo(
    () => owners?.find(owner => owner.ownerId === ownerId) ?? { ownerId, code: ownerId, name: ownerId }, [owners, ownerId]);
}

/** 手上的那一張。重新整理後找回同一張；重新讀取時保留原本的內容，畫面不閃動。 */
function useCurrentWork(facilityId: string) {
  const [state, setState] = useState<{ work: PickingWork | null; loaded: boolean; error: string | null }>(
    { work: null, loaded: false, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  const show = useCallback((work: PickingWork | null) => setState({ work, loaded: true, error: null }), []);
  useEffect(() => {
    const controller = new AbortController();
    getCurrentPickingWork(facilityId, controller.signal)
      .then(work => {
        if (!controller.signal.aborted) setState({ work, loaded: true, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, version]);
  return { ...state, reload, show };
}
