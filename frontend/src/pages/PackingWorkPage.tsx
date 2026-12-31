import { useCallback, useEffect, useId, useMemo, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { Link, useParams } from 'react-router';

import {
  changeCartonShippingDetails, completePacking, getPacking, listCartonRecords, packCartons, removeCartons, startPacking,
  type Carton, type CartonRecord, type Packing, type PackingProblem,
} from '../api/outbound';
import type { OwnerView } from '../api/types';
import { DataTable } from '../components/DataTable';
import { Field, ReasonField } from '../components/Field';
import { RecordList } from '../components/RecordList';
import dialogStyles from '../components/FormDialog.module.css';
import { SaveDialog } from '../components/SaveDialog';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { useCatalogState } from '../hooks/useCatalog';
import { useUserNames } from '../hooks/useUserNames';
import { cartonRecordTypeLabel, cartonStatusLabel, errorLabel, weightLabel } from '../i18n/labels';
import inbound from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';
import styles from './Packing.module.css';

type Dialog = { kind: 'edit' | 'records'; carton: Carton } | { kind: 'remove'; cartons: Carton[] };

/** 一張出貨單的包裝：把揀到的貨分進箱子，填物流單號與重量，數量對了才能完成。 */
export function PackingWorkPage() {
  const { shipmentId = '' } = useParams();
  const { packing, error, reload, show } = usePacking(shipmentId);
  return <div className={inbound.page}>
    <div className={inbound.row}>
      <h2>包裝</h2>
      <Link to="/packing">回到待包裝清單</Link>
    </div>
    {error && !packing ? <p role="alert">包裝資料載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p>
      : !packing ? <p role="status">載入包裝資料中…</p>
        : <>
          {error ? <p role="alert">包裝資料載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p> : null}
          <Work packing={packing} onChanged={show} onReload={reload} />
        </>}
  </div>;
}

function Work({ packing, onChanged, onReload }: { packing: Packing; onChanged: (packing: Packing) => void; onReload: () => void }) {
  const owner = useOwner(packing.ownerId);
  const { catalog, error: catalogError } = useCatalogState(owner);
  const { carriers } = useCarriers();
  const userName = useUserNames(useMemo(() => packing.cartons.map(carton => carton.packedBy), [packing.cartons]));
  const [picked, setPicked] = useState<ReadonlySet<string>>(new Set());
  const [dialog, setDialog] = useState<Dialog | null>(null);
  // 建箱成功後換一張新的表單：欄位清空，下一次送出是另一次請求。
  const [formCount, setFormCount] = useState(0);
  const { state: starting, run: start } = useAsyncAction(() => startPacking(packing.shipmentId));
  const { state: completing, run: complete } = useAsyncAction(() => completePacking(packing.shipmentId));

  const productName = (skuCode: string) => {
    const sku = catalog.findSku(packing.ownerId, skuCode);
    return sku ? `${sku.productName} ${sku.specName}（${skuCode}）` : skuCode;
  };
  const open = packing.status === 'IN_PROGRESS' && !packing.stoppedByCancellation;
  const usesCarrier = packing.carrierId !== null;
  const packedCartons = packing.cartons.filter(carton => carton.status === 'PACKED');
  const goneCartons = packing.cartons.filter(carton => carton.status !== 'PACKED');
  const pickedCartons = packedCartons.filter(carton => picked.has(carton.cartonId));
  const remaining = packing.lines.filter(line => line.packedQuantity < line.pickedQuantity);

  function changed(next: Packing) {
    setDialog(null);
    setPicked(new Set());
    onChanged(next);
  }

  function toggle(cartonId: string) {
    const next = new Set(picked);
    if (!next.delete(cartonId)) next.add(cartonId);
    setPicked(next);
  }

  const contents = (carton: Carton) => <ul className={inbound.lines}>
    {carton.lines.map(line => <li key={line.skuCode}>{productName(line.skuCode)} {line.quantity} 件</li>)}
  </ul>;

  const cartonTable = (label: string, cartons: Carton[]) =>
    <DataTable label={label} empty="目前沒有箱子。"
      headers={[...(open ? ['勾選'] : []), '第幾箱', '箱號', '內容', ...(usesCarrier ? ['物流單號'] : []), '重量', '裝箱人', '狀態', '操作']}
      rows={cartons.map(carton => {
        const packed = carton.status === 'PACKED';
        return {
          key: carton.cartonId,
          cells: [
            ...(open ? [packed ? <input type="checkbox" aria-label={`勾選 ${carton.cartonNo}`}
              checked={picked.has(carton.cartonId)} onChange={() => toggle(carton.cartonId)} /> : null] : []),
            packed ? `${carton.sequenceNo}／${carton.cartonCount}` : '',
            <span className={packed ? undefined : styles.gone}>{carton.cartonNo}</span>,
            contents(carton),
            ...(usesCarrier ? [carton.trackingNo ?? <span className={inbound.muted}>未填</span>] : []),
            carton.weightGrams === null ? <span className={inbound.muted}>未填</span> : weightLabel(carton.weightGrams),
            userName(carton.packedBy),
            packed ? cartonStatusLabel(carton.status) : <span className={inbound.muted}>{cartonStatusLabel(carton.status)}</span>,
            <span className={inbound.rowActions}>
              {open && packed ? <button type="button" onClick={() => setDialog({ kind: 'edit', carton })}>
                {usesCarrier ? '修改單號與重量' : '修改重量'}</button> : null}
              <button type="button" onClick={() => setDialog({ kind: 'records', carton })}>紀錄</button>
            </span>,
          ],
        };
      })} />;

  return <>
    <section className={inbound.box}>
      <div className={inbound.row}>
        <h3>{packing.externalOrderNo}</h3>
        <span>{owner.name}</span>
        <span>{deliveryLabel(packing, carriers)}</span>
        <span>出貨期限 {formatTime(packing.dispatchBy)}</span>
        <span className={inbound.status}>{packingStatusLabel(packing)}</span>
        <span className={inbound.push}><button type="button" onClick={onReload}>重新整理</button></span>
      </div>
      <p className={styles.shipTo}>送到：{packing.shipToZone} {packing.shipToAddress}</p>
      {catalogError ? <p role="alert">商品資料載入失敗，暫時只能顯示編碼：{catalogError}</p> : null}
      {packing.stoppedByCancellation ? <p role="alert" className={inbound.bad}>這張訂單已經取消，請停止包裝。</p> : null}
      {packing.status === 'NOT_STARTED' && !packing.stoppedByCancellation ? <>
        <div className={inbound.row}>
          <button type="button" className={inbound.main} disabled={starting.status === 'pending'}
            onClick={() => void start().then(started => { if (started) onChanged(started); })}>開始包裝</button>
        </div>
        {starting.status === 'failure' ? <p role="alert">{errorLabel(starting.message)}</p> : null}
      </> : null}
      <DataTable label="要裝的貨" headers={['商品', '揀到', '已裝箱', '還沒裝']}
        rows={packing.lines.map(line => {
          const left = line.pickedQuantity - line.packedQuantity;
          return {
            key: line.skuCode,
            cells: [
              productName(line.skuCode), `${line.pickedQuantity} 件`, `${line.packedQuantity} 件`,
              left === 0 ? <span className={inbound.ok}>裝完了</span> : <span className={inbound.warn}>{left} 件</span>,
            ],
          };
        })} />
    </section>

    {open && remaining.length > 0 ? <section className={inbound.box}>
      <CartonForm key={formCount} packing={packing} productName={productName}
        onPacked={next => { setFormCount(count => count + 1); changed(next); }} />
    </section> : null}

    <section className={inbound.box}>
      <div className={inbound.row}>
        <h3>箱子 {packedCartons.length} 箱</h3>
        <span className={inbound.push}>
          {open && packedCartons.length > 0 ? <>
            <button type="button" onClick={() => setPicked(new Set(
              pickedCartons.length === packedCartons.length ? [] : packedCartons.map(carton => carton.cartonId)))}>
              {pickedCartons.length === packedCartons.length ? '全部取消' : '全部勾選'}
            </button>
            <button type="button" disabled={pickedCartons.length === 0} onClick={() => setDialog({ kind: 'remove', cartons: pickedCartons })}>
              移除勾選的 {pickedCartons.length} 箱
            </button>
          </> : null}
          {packedCartons.length > 0 ? <Link to={`/packing/${packing.shipmentId}/labels`}>列印箱號標籤</Link> : null}
        </span>
      </div>
      <p className={inbound.muted}>箱子的內容建好就不能改。裝錯了請移除那一箱再重新建，移除的箱子和原因都會留著。</p>
      {cartonTable('這張出貨單的箱子', packedCartons)}
      {goneCartons.length > 0 ? <details open={packing.status === 'CANCELLED'}>
        <summary>不再使用的箱子 {goneCartons.length} 箱</summary>
        {cartonTable('不再使用的箱子', goneCartons)}
      </details> : null}
    </section>

    {packing.status === 'IN_PROGRESS' ? <section className={inbound.box}>
      <h3>完成包裝</h3>
      {packing.problems.length > 0 ? <>
        <p className={inbound.warn}>還不能完成，要先處理這些：</p>
        <ul className={styles.problems} aria-label="還不能完成的原因">
          {problemMessages(packing.problems, productName).map(message => <li key={message}>{message}</li>)}
        </ul>
      </> : <p className={inbound.ok}>數量都對了，可以完成。完成後不能再改箱子。</p>}
      <div className={inbound.row}>
        <button type="button" className={inbound.main}
          disabled={!open || packing.problems.length > 0 || completing.status === 'pending'}
          onClick={() => void complete().then(completed => { if (completed) changed(completed); })}>完成包裝</button>
      </div>
      {completing.status === 'failure' ? <p role="alert">{errorLabel(completing.message)}</p> : null}
    </section> : null}
    {packing.status === 'COMPLETED' ? <section className={inbound.box}>
      <p className={inbound.big}>{packing.externalOrderNo} 包裝完成，共 {packedCartons.length} 箱。</p>
      <div className={inbound.row}>
        <Link to={`/packing/${packing.shipmentId}/labels`}>列印箱號標籤</Link>
        <Link to="/packing">包下一張</Link>
      </div>
    </section> : null}

    {dialog?.kind === 'edit' ? <EditDialog packing={packing} carton={dialog.carton} onSaved={changed} onClose={() => setDialog(null)} /> : null}
    {dialog?.kind === 'remove'
      ? <RemoveDialog packing={packing} cartons={dialog.cartons} onSaved={changed} onClose={() => setDialog(null)} /> : null}
    {dialog?.kind === 'records' ? <RecordsDialog carton={dialog.carton} onClose={() => setDialog(null)} /> : null}
  </>;
}

/** 建箱：填每一箱裝什麼、內容相同的一次建幾箱。例如 960 件、每箱 12 件，箱數填 80。 */
function CartonForm({ packing, productName, onPacked }: {
  packing: Packing; productName: (skuCode: string) => string; onPacked: (packing: Packing) => void;
}) {
  const remaining = packing.lines.filter(line => line.packedQuantity < line.pickedQuantity);
  // 送出失敗後重送仍是同一次建箱，不會多建。
  const [requestId] = useState(() => crypto.randomUUID());
  const [quantities, setQuantities] = useState<Record<string, string>>(
    () => Object.fromEntries(remaining.map(line => [line.skuCode, String(line.pickedQuantity - line.packedQuantity)])));
  const [cartonCount, setCartonCount] = useState('1');
  const [trackingNo, setTrackingNo] = useState('');
  const [weight, setWeight] = useState('');
  const [nothing, setNothing] = useState(false);
  const { state, run } = useAsyncAction(packCartons);
  const pending = state.status === 'pending';

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending) return;
    const lines = remaining
      .map(line => ({ skuCode: line.skuCode, quantity: Number(quantities[line.skuCode] ?? 0) }))
      .filter(line => line.quantity > 0);
    setNothing(lines.length === 0);
    if (lines.length === 0) return;
    const weightGrams = toGrams(weight);
    const packed = await run(packing.shipmentId, {
      requestId, cartonCount: Number(cartonCount), lines,
      ...(trackingNo.trim() === '' ? {} : { trackingNo: trackingNo.trim() }),
      ...(weightGrams === null ? {} : { weightGrams }),
    });
    if (packed) onPacked(packed);
  }

  return <form onSubmit={event => void submit(event)}>
    <fieldset disabled={pending} className={styles.cartonForm}>
      <legend>建箱</legend>
      <p className={inbound.full}>填一箱裝幾件；這箱不裝的商品填 0。內容一樣的箱子可以一次建好幾箱。</p>
      {remaining.map(line => <Field key={line.skuCode} label={`${productName(line.skuCode)} 每箱幾件`}
        hint={`還沒裝 ${line.pickedQuantity - line.packedQuantity} 件`}>
        <input type="number" required min={0} max={line.pickedQuantity - line.packedQuantity} className={styles.number}
          value={quantities[line.skuCode] ?? ''} onChange={event => setQuantities({ ...quantities, [line.skuCode]: event.target.value })} />
      </Field>)}
      <Field label="箱數">
        <input type="number" required min={1} max={200} className={styles.number} value={cartonCount}
          onChange={event => setCartonCount(event.target.value)} />
      </Field>
      {packing.carrierId !== null ? <Field label="物流單號"
        hint={packing.sharedTrackingNoAllowed ? '可以之後再填' : '這家物流商每箱要不同的單號；一次建好幾箱時請之後逐箱填'}>
        <input maxLength={64} value={trackingNo} onChange={event => setTrackingNo(event.target.value)} />
      </Field> : null}
      <Field label="每箱重量（公斤）" hint={packing.weightRequired ? '這家物流商要求每箱都填，可以之後再填' : '可以不填'}>
        <input type="number" min={0.001} step={0.001} className={styles.number} value={weight} onChange={event => setWeight(event.target.value)} />
      </Field>
      <button type="submit" className={inbound.main}>建箱</button>
      {nothing ? <p role="alert" className={`${inbound.full} ${inbound.bad}`}>至少要有一個商品的數量大於 0。</p> : null}
      {state.status === 'failure' ? <p role="alert" className={`${inbound.full} ${inbound.bad}`}>{errorLabel(state.message)}</p> : null}
    </fieldset>
  </form>;
}

function EditDialog({ packing, carton, onSaved, onClose }: {
  packing: Packing; carton: Carton; onSaved: (packing: Packing) => void; onClose: () => void;
}) {
  const [trackingNo, setTrackingNo] = useState(carton.trackingNo ?? '');
  const [weight, setWeight] = useState(carton.weightGrams === null ? '' : String(carton.weightGrams / 1000));
  return <SaveDialog title={`修改 ${carton.cartonNo}`} submitLabel="儲存" onSaved={onSaved} onClose={onClose}
    save={() => changeCartonShippingDetails(packing.shipmentId, carton.cartonId, {
      trackingNo: trackingNo.trim() === '' ? null : trackingNo.trim(), weightGrams: toGrams(weight),
    })}>
    {packing.carrierId !== null ? <Field label="物流單號">
      <input maxLength={64} value={trackingNo} onChange={event => setTrackingNo(event.target.value)} />
    </Field> : null}
    <Field label="重量（公斤）" hint={packing.weightRequired ? '這家物流商要求每箱都填' : undefined}>
      <input type="number" min={0.001} step={0.001} value={weight} onChange={event => setWeight(event.target.value)} />
    </Field>
    <p className={inbound.full}>改之前和改之後的值都會留在這個箱子的紀錄裡。</p>
  </SaveDialog>;
}

function RemoveDialog({ packing, cartons, onSaved, onClose }: {
  packing: Packing; cartons: Carton[]; onSaved: (packing: Packing) => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  return <SaveDialog title="移除箱子" submitLabel="移除" onSaved={onSaved} onClose={onClose}
    save={() => removeCartons(packing.shipmentId, cartons.map(carton => carton.cartonId), reason.trim())}>
    <p className={inbound.big}>{cartonNosLabel(cartons.map(carton => carton.cartonNo))}</p>
    <p className={inbound.full}>移除後，箱子裡的數量回到「還沒裝」，可以重新建箱。箱號不會再用，原本的標籤請丟掉。</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

/** 用視窗顯示：箱子多的時候，放在清單下面會看不到。 */
function RecordsDialog({ carton, onClose }: { carton: Carton; onClose: () => void }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const element = dialog.current!;
    element.showModal();
    return () => element.close();
  }, []);
  return <dialog ref={dialog} className={dialogStyles.dialog} aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); onClose(); }}>
    <header className={dialogStyles.header}><h2 id={titleId}>{carton.cartonNo} 的紀錄</h2></header>
    <div className={dialogStyles.content}><CartonRecords cartonId={carton.cartonId} /></div>
    <footer className={dialogStyles.footer}><button type="button" onClick={onClose}>關閉</button></footer>
  </dialog>;
}

function CartonRecords({ cartonId }: { cartonId: string }) {
  const load = useCallback((signal: AbortSignal) => listCartonRecords(cartonId, signal), [cartonId]);
  return <RecordList label="箱子紀錄" load={load} empty="這個箱子還沒有紀錄。"
    title={entry => cartonRecordTypeLabel(entry.type)} changes={recordChanges} />;
}

function recordChanges(entry: CartonRecord): string[] {
  if (entry.type !== 'SHIPPING_DETAILS_CHANGED') {
    return [`物流單號：${entry.trackingNo ?? '未填'}`, `重量：${weightLabel(entry.weightGrams)}`];
  }
  return [
    ...(entry.trackingNoBefore === entry.trackingNo ? [] : [`物流單號：${entry.trackingNoBefore ?? '未填'} → ${entry.trackingNo ?? '未填'}`]),
    ...(entry.weightGramsBefore === entry.weightGrams ? [] : [`重量：${weightLabel(entry.weightGramsBefore)} → ${weightLabel(entry.weightGrams)}`]),
  ];
}

/** 缺重量常常是整批一起漏填，合併成一行；其他的一項一行。 */
function problemMessages(problems: PackingProblem[], productName: (skuCode: string) => string): string[] {
  const missingWeight = problems.flatMap(problem => problem.type === 'WEIGHT_MISSING' ? [problem.cartonNo ?? ''] : []);
  return [
    ...problems.flatMap(problem => {
      switch (problem.type) {
        case 'QUANTITY_MISMATCH':
          return [`${productName(problem.skuCode ?? '')}：揀到 ${problem.pickedQuantity} 件，裝箱 ${problem.packedQuantity} 件，數量要一樣。`];
        case 'TRACKING_NO_SHARED':
          return [`物流單號 ${problem.trackingNo} 用在不只一箱，這家物流商每箱要有自己的單號。`];
        case 'WEIGHT_MISSING':
          return [];
      }
    }),
    ...(missingWeight.length > 0 ? [`還沒填重量，這家物流商要求每箱都填。${cartonNosLabel(missingWeight)}`] : []),
  ];
}

/** 箱子多的時候只列前幾個箱號。 */
function cartonNosLabel(cartonNos: string[]) {
  const shown = 5;
  return `${cartonNos.length} 箱：${cartonNos.slice(0, shown).join('、')}${cartonNos.length > shown ? ' 等' : ''}`;
}

function packingStatusLabel(packing: Packing) {
  if (packing.stoppedByCancellation || packing.status === 'CANCELLED') return '訂單已取消';
  return { NOT_STARTED: '還沒開始包', IN_PROGRESS: '包裝中', COMPLETED: '包裝完成' }[packing.status];
}

/** 畫面填公斤，系統存公克；沒填是 null。 */
function toGrams(kilograms: string): number | null {
  return kilograms.trim() === '' ? null : Math.round(Number(kilograms) * 1000);
}

export function formatTime(value: string) {
  return new Date(value).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}

/** 倉庫人員看得到所有貨主；清單還沒載入或查不到時先用編號，物件保持同一個才不會重複載入商品。 */
export function useOwner(ownerId: string): OwnerView {
  const owners = useOwnerSession()?.owners;
  return useMemo(
    () => owners?.find(owner => owner.ownerId === ownerId) ?? { ownerId, code: ownerId, name: ownerId }, [owners, ownerId]);
}

/** 重新讀取時保留原本的內容，畫面不閃動。 */
export function usePacking(shipmentId: string) {
  const [state, setState] = useState<{ packing: Packing | null; error: string | null }>({ packing: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  const show = useCallback((packing: Packing) => setState({ packing, error: null }), []);
  useEffect(() => {
    const controller = new AbortController();
    getPacking(shipmentId, controller.signal)
      .then(packing => {
        if (!controller.signal.aborted) setState({ packing, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [shipmentId, version]);
  return { ...state, reload, show };
}
