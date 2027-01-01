import { useMemo, useState } from 'react';
import type { FormEvent } from 'react';

import { confirmGoodsFound, putBackGoods, reportUnreturnedGoods, type PutbackLine, type PutbackWork } from '../api/outbound';
import { DataTable } from '../components/DataTable';
import { Field, ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { Select, SelectOption } from '../components/Select';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { useCatalogState } from '../hooks/useCatalog';
import { useOwner } from '../hooks/useOwner';
import { usePutbackWorks } from '../hooks/usePutbackWorks';
import { useUserNames } from '../hooks/useUserNames';
import { useWarehouses, type Warehouse } from '../hooks/useWarehouses';
import { errorLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { formatTime } from './PackingWorkPage';

/** 放回：訂單取消時已經拿走的貨，先找到，再一筆一筆放回儲位。 */
export function PutbackPage() {
  const { warehouses, error } = useWarehouses();
  const [facilityId, setFacilityId] = useState('');
  const warehouse = warehouses?.find(candidate => candidate.facilityId === facilityId);
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>放回</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!warehouses}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(warehouses ?? []).map(candidate =>
          <SelectOption key={candidate.facilityId} value={candidate.facilityId}>{candidate.name}（{candidate.code}）</SelectOption>)}
      </Select>
    </div>
    {error && !warehouses ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !warehouses ? <p role="status">載入倉庫中…</p>
        : warehouse ? <Putback key={warehouse.facilityId} warehouse={warehouse} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Putback({ warehouse }: { warehouse: Warehouse }) {
  const { works, error, reload } = usePutbackWorks(warehouse.facilityId);
  /** 剛做完的動作回傳的內容比清單新，先用它。 */
  const [current, setCurrent] = useState<PutbackWork | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);

  if (error && !works) return <p role="alert">取消的訂單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!works) return <p role="status">載入取消的訂單中…</p>;
  const selected = current?.putbackWorkId === selectedId ? current : works.find(work => work.putbackWorkId === selectedId);
  const refresh = () => { setCurrent(null); reload(); };
  return <>
    {selected && selected.status !== 'COMPLETED' ? <Work key={selected.putbackWorkId} work={selected} warehouse={warehouse} onReload={refresh}
      onChanged={changed => { setCurrent(changed); reload(); }} /> : null}
    {selected?.status === 'COMPLETED' ? <p role="status" className={styles.note}>{selected.externalOrderNo} 的貨都處理好了。
      {selected.lines.some(line => line.unreturnedQuantity > 0 || line.foundQuantity! < line.pickedQuantity)
        ? '沒找到或放不回去的已經列入「複查」，原來的儲位要重新數過才更正庫存。' : ''}</p> : null}
    <section className={styles.box}>
      {error ? <p role="alert">取消的訂單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
      <div className={styles.row}>
        <h3>有貨要放回的訂單 {works.length} 張</h3>
        <span className={styles.push}><button type="button" onClick={refresh}>重新整理</button></span>
      </div>
      <p className={styles.muted}>訂單取消時已經拿走的貨才會出現在這裡。放回儲位以前，這些貨不會賣給別的訂單。</p>
      <DataTable label="有貨要放回的訂單" empty="沒有要放回的貨。" headers={['訂單', '取消時間', '取消原因', '數量', '進度', '操作']}
        rows={works.map(work => ({
          key: work.putbackWorkId,
          cells: [
            work.externalOrderNo, formatTime(work.cancellationRequestedAt), work.cancellationReason,
            `${total(work.lines, line => line.pickedQuantity)} 件`, progressLabel(work),
            <button type="button" aria-label={`處理 ${work.externalOrderNo}`} disabled={work.putbackWorkId === selected?.putbackWorkId}
              onClick={() => { setCurrent(null); setSelectedId(work.putbackWorkId); }}>處理</button>,
          ],
        }))} />
    </section>
  </>;
}

function Work({ work, warehouse, onChanged, onReload }: {
  work: PutbackWork; warehouse: Warehouse; onChanged: (work: PutbackWork) => void; onReload: () => void;
}) {
  const owner = useOwner(work.ownerId);
  const { catalog, error: catalogError } = useCatalogState(owner);
  const userName = useUserNames(useMemo(() => work.lines.map(line => line.pickedBy), [work.lines]));
  const [unreturned, setUnreturned] = useState<PutbackLine | null>(null);
  const locationCode = (locationId: string) =>
    warehouse.locations.find(location => location.locationId === locationId)?.code ?? locationId;
  const productName = (skuCode: string) => {
    const sku = catalog.findSku(work.ownerId, skuCode);
    return sku ? `${sku.productName} ${sku.specName}（${skuCode}）` : skuCode;
  };
  const lines = [...work.lines].sort((left, right) =>
    locationCode(left.sourceLocationId).localeCompare(locationCode(right.sourceLocationId)) || left.skuCode.localeCompare(right.skuCode));
  const next = lines.find(line => remaining(line) > 0);

  return <section className={styles.box}>
    <div className={styles.row}>
      <h3>{work.externalOrderNo}</h3>
      <span>{owner.name}</span>
      <span className={styles.status}>{progressLabel(work)}</span>
      <span className={styles.push}><button type="button" onClick={onReload}>重新整理</button></span>
    </div>
    {catalogError ? <p role="alert">商品資料載入失敗，暫時只能顯示編碼，條碼也要改掃規格編碼：{catalogError}</p> : null}
    {work.status === 'FINDING'
      ? <FoundForm work={work} lines={lines} productName={productName} userName={userName} onConfirmed={onChanged} />
      : next ? <PutBackForm key={`${next.pickTaskId}/${remaining(next)}`} work={work} line={next}
        locationCode={locationCode(next.sourceLocationId)} productName={productName(next.skuCode)}
        resolveLocation={code => warehouse.locations.find(location => location.code.toUpperCase() === code.toUpperCase())?.locationId}
        resolveSku={scanned => catalog.findSkuByScan(work.ownerId, scanned)?.skuCode ?? scanned}
        onPutBack={onChanged} onUnreturned={() => setUnreturned(next)} /> : null}
    {work.status === 'FINDING' ? null : <DataTable label="要放回的貨" headers={['原來的儲位', '商品', '效期', '找到', '已放回', '放不回去']}
      rows={lines.map(line => ({
        key: line.pickTaskId,
        cells: [
          locationCode(line.sourceLocationId), productName(line.skuCode), line.expiryDate ?? '無',
          `${line.foundQuantity}／${line.pickedQuantity} 件`, `${line.putBackQuantity} 件`, `${line.unreturnedQuantity} 件`,
        ],
      }))} />}
    {unreturned ? <UnreturnedDialog work={work} line={unreturned} productName={productName(unreturned.skuCode)}
      onReported={onChanged} onClose={() => setUnreturned(null)} /> : null}
  </section>;
}

/** 第 1 步：找到貨。數量預設就是揀走的數量，少了才要改並寫原因。 */
function FoundForm({ work, lines, productName, userName, onConfirmed }: {
  work: PutbackWork; lines: PutbackLine[]; productName: (skuCode: string) => string;
  userName: (userId: string | null) => string; onConfirmed: (work: PutbackWork) => void;
}) {
  const [quantities, setQuantities] = useState<Record<string, string>>(
    () => Object.fromEntries(work.lines.map(line => [line.pickTaskId, String(line.pickedQuantity)])));
  const [reasons, setReasons] = useState<Record<string, string>>({});
  const { state, run } = useAsyncAction((found: Parameters<typeof confirmGoodsFound>[1]) => confirmGoodsFound(work.putbackWorkId, found));
  const pending = state.status === 'pending';
  const isFewer = (line: PutbackLine) => quantities[line.pickTaskId] !== '' && Number(quantities[line.pickTaskId]) < line.pickedQuantity;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending) return;
    const confirmed = await run(work.lines.map(line => ({
      pickTaskId: line.pickTaskId, quantity: Number(quantities[line.pickTaskId]),
      ...(isFewer(line) ? { reason: (reasons[line.pickTaskId] ?? '').trim() } : {}),
    })));
    if (confirmed) onConfirmed(confirmed);
  }

  return <form onSubmit={event => void submit(event)}>
    <fieldset disabled={pending} className={styles.putaway}>
      <legend>第 1 步：找到貨</legend>
      {work.cartons.length > 0 ? <p className={styles.full}>已經裝箱的在這裡：
        {work.cartons.map(carton => `${carton.cartonNo}（${cartonPlace(carton)}）`).join('、')}。拆箱後標籤請丟掉。</p>
        : work.holdingPlace ? <p className={styles.full}>缺貨時先放在這裡：<strong>{work.holdingPlace}</strong></p>
          : <p className={styles.full}>還沒裝箱，請問揀貨的人放在哪裡。</p>}
      <table className={styles.entry}>
        <thead><tr><th>商品</th><th>效期</th><th>揀走</th><th>揀貨人</th><th>找到</th></tr></thead>
        <tbody>{lines.map(line => <tr key={line.pickTaskId}>
          <td data-label="商品">{productName(line.skuCode)}</td>
          <td data-label="效期">{line.expiryDate ?? '無'}</td>
          <td data-label="揀走">{line.pickedQuantity} 件</td>
          <td data-label="揀貨人">{userName(line.pickedBy)}</td>
          <td data-label="找到"><input type="number" required min={0} max={line.pickedQuantity} className={styles.quantity}
            aria-label={`${productName(line.skuCode)} 找到的數量`} value={quantities[line.pickTaskId]}
            onChange={event => setQuantities(previous => ({ ...previous, [line.pickTaskId]: event.target.value }))} /></td>
        </tr>)}</tbody>
      </table>
      {lines.filter(isFewer).map(line => <ReasonField key={line.pickTaskId} label={`${productName(line.skuCode)} 比揀走的少，原因`}
        value={reasons[line.pickTaskId] ?? ''} onChange={value => setReasons(previous => ({ ...previous, [line.pickTaskId]: value }))} />)}
      <button type="submit" className={styles.main}>確認找到貨</button>
      <p className={styles.muted}>確認後訂單就取消完成；貨放回儲位以前還不能賣。{lines.some(isFewer) ? '沒找到的會列入「複查」。' : ''}</p>
      {state.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(state.message)}</p> : null}
    </fieldset>
  </form>;
}

/** 第 2 步：放回儲位。儲位標籤壞了可以直接輸入代碼，商品掃不了才需要寫原因。 */
function PutBackForm({ work, line, locationCode, productName, resolveLocation, resolveSku, onPutBack, onUnreturned }: {
  work: PutbackWork; line: PutbackLine; locationCode: string; productName: string;
  resolveLocation: (code: string) => string | undefined; resolveSku: (scanned: string) => string;
  onPutBack: (work: PutbackWork) => void; onUnreturned: () => void;
}) {
  const [putbackId] = useState(() => crypto.randomUUID());
  const [location, setLocation] = useState('');
  const [product, setProduct] = useState('');
  const [quantity, setQuantity] = useState(String(remaining(line)));
  const [unscannable, setUnscannable] = useState(false);
  const [reason, setReason] = useState('');
  const [unknownLocation, setUnknownLocation] = useState<string | null>(null);
  const { state, run } = useAsyncAction((putback: Parameters<typeof putBackGoods>[1]) => putBackGoods(work.putbackWorkId, putback));
  const pending = state.status === 'pending';
  const scannedCode = location.trim();
  const elsewhere = resolveLocation(scannedCode) !== undefined && resolveLocation(scannedCode) !== line.sourceLocationId;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending) return;
    const locationId = resolveLocation(scannedCode);
    setUnknownLocation(locationId ? null : scannedCode);
    if (!locationId) return;
    const saved = await run({
      putbackId, pickTaskId: line.pickTaskId, locationId, quantity: Number(quantity),
      ...(unscannable ? { unscannableReason: reason.trim() } : { scannedSkuCode: resolveSku(product.trim()) }),
    });
    if (saved) onPutBack(saved);
  }

  return <form onSubmit={event => void submit(event)}>
    <fieldset disabled={pending} className={styles.putaway}>
      <legend>第 2 步：放回儲位</legend>
      <p className={styles.big}>把 {productName} {remaining(line)} 件放回 {locationCode}</p>
      {line.expiryDate ? <p className={styles.full}>效期 {line.expiryDate}</p> : null}
      <Field label="掃商品">
        <input autoFocus required={!unscannable} disabled={unscannable} maxLength={64} placeholder="條碼或規格編碼" value={product}
          onChange={event => setProduct(event.target.value)}
          onKeyDown={event => {
            if (event.key === 'Enter' && scannedCode === '') {
              event.preventDefault();
              event.currentTarget.form?.querySelector<HTMLInputElement>('[name=location]')?.focus();
            }
          }} />
      </Field>
      <Field label="掃儲位">
        <input name="location" required maxLength={64} value={location} onChange={event => setLocation(event.target.value)} />
      </Field>
      <Field label="數量">
        <input type="number" required min={1} max={remaining(line)} className={styles.quantity} value={quantity}
          onChange={event => setQuantity(event.target.value)} />
      </Field>
      {elsewhere ? <p className={`${styles.full} ${styles.warn}`}>這不是原來的儲位 {locationCode}。確定放在 {scannedCode} 就繼續，庫存會記在那一格。</p> : null}
      <label className={`${styles.pick} ${styles.full}`}>
        <input type="checkbox" checked={unscannable} onChange={event => setUnscannable(event.target.checked)} />
        商品無法掃描（標籤破損、掃碼槍故障）
      </label>
      {unscannable ? <ReasonField label="無法掃描的原因" value={reason} onChange={setReason} /> : null}
      <button type="submit" className={styles.main}>確認放回</button>
      <button type="button" onClick={onUnreturned}>放不回去</button>
      {unknownLocation ? <p role="alert" className={`${styles.full} ${styles.bad}`}>這座倉庫沒有儲位「{unknownLocation}」，請再掃一次。</p> : null}
      {state.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(state.message)}</p> : null}
    </fieldset>
  </form>;
}

function UnreturnedDialog({ work, line, productName, onReported, onClose }: {
  work: PutbackWork; line: PutbackLine; productName: string; onReported: (work: PutbackWork) => void; onClose: () => void;
}) {
  const [reportId] = useState(() => crypto.randomUUID());
  const [quantity, setQuantity] = useState('');
  const [reason, setReason] = useState('');
  return <SaveDialog title="放不回去" submitLabel="送出" onSaved={onReported} onClose={onClose}
    save={() => reportUnreturnedGoods(work.putbackWorkId, { reportId, pickTaskId: line.pickTaskId, quantity: Number(quantity), reason: reason.trim() })}>
    <p className={styles.big}>{productName}</p>
    <p className={styles.full}>例如搬回來才發現壞了。原來儲位的這個商品會先停用，到「複查」頁重新數過，庫存才會更正。</p>
    <Field label="數量">
      <input type="number" required min={1} max={remaining(line)} className={styles.quantity} value={quantity}
        onChange={event => setQuantity(event.target.value)} />
    </Field>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function remaining(line: PutbackLine) {
  return line.foundQuantity === null ? 0 : line.foundQuantity - line.putBackQuantity - line.unreturnedQuantity;
}

function total(lines: PutbackLine[], quantity: (line: PutbackLine) => number) {
  return lines.reduce((sum, line) => sum + quantity(line), 0);
}

function progressLabel(work: PutbackWork) {
  return work.status === 'FINDING' ? '還沒找到貨' : `還有 ${total(work.lines, remaining)} 件要放回`;
}

function cartonPlace(carton: PutbackWork['cartons'][number]) {
  if (carton.loaded) return '已經搬上車';
  return carton.dockDoorCode ? `在門口 ${carton.dockDoorCode}` : '在包裝區';
}
