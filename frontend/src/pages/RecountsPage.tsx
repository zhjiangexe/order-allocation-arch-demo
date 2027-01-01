import { useMemo, useState } from 'react';
import type { FormEvent } from 'react';

import { confirmCount, countStock, rejectCount } from '../api/stock';
import type { StockCount, StockRecount } from '../api/types';
import { useCurrentUser, usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { ReasonField, TextField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { Select, SelectOption } from '../components/Select';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { useCatalogState } from '../hooks/useCatalog';
import { useOwner } from '../hooks/useOwner';
import { useOwnerFacilities } from '../hooks/useOwnerFacilities';
import { useRecounts } from '../hooks/useRecounts';
import { useUserNames } from '../hooks/useUserNames';
import type { Warehouse } from '../hooks/useWarehouses';
import { errorLabel, recountCauseLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';
import { formatTime } from './PackingWorkPage';

/** 複查：有人發現數量不對的那幾格，到架上重新數過才更正庫存；差太多時由另一個人確認。 */
export function RecountsPage() {
  const { facilities, error } = useOwnerFacilities();
  const [facilityId, setFacilityId] = useState('');
  const facility = facilities?.find(candidate => candidate.facilityId === facilityId);
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>複查</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!facilities}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(facilities ?? []).map(candidate =>
          <SelectOption key={candidate.facilityId} value={candidate.facilityId}>{candidate.name}（{candidate.code}）</SelectOption>)}
      </Select>
    </div>
    {error ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !facilities ? <p role="status">載入倉庫中…</p>
        : facility ? <Recounts key={facility.facilityId} facility={facility} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Recounts({ facility }: { facility: Warehouse }) {
  const { countStock: canCount, confirmCounts } = usePermissions();
  const owners = useOwnerSession()?.owners ?? [];
  const { recounts, error, reload } = useRecounts(facility.facilityId);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [result, setResult] = useState<string | null>(null);
  const userName = useUserNames(useMemo(() => (recounts ?? []).flatMap(recount => [
    ...recount.reports.map(report => report.reportedBy), ...recount.counts.flatMap(count => [count.countedBy, count.decidedBy])]), [recounts]));

  if (error && !recounts) return <p role="alert">複查清單載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p>;
  if (!recounts) return <p role="status">載入複查清單中…</p>;
  const locationCode = (locationId: string) => facility.locations.find(location => location.locationId === locationId)?.code ?? locationId;
  const ownerName = (ownerId: string) => owners.find(owner => owner.ownerId === ownerId)?.name ?? ownerId;
  const open = recounts.filter(recount => recount.closedAt === null);
  const closed = recounts.filter(recount => recount.closedAt !== null);
  const selected = open.find(recount => recount.recountId === selectedId);

  function finish(message: string) {
    setResult(message);
    reload();
  }

  return <>
    {result ? <p role="status" className={styles.note}>{result}</p> : null}
    {selected ? <Recount key={`${selected.recountId}/${selected.shelfVersion}/${selected.counts.length}`} recount={selected}
      locationCode={locationCode(selected.locationId)} userName={userName} onDone={finish} onReload={reload} /> : null}
    <section className={styles.box}>
      {error ? <p role="alert">複查清單載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p> : null}
      <div className={styles.row}>
        <h3>等複查的儲位 {open.length} 格</h3>
        <span className={styles.push}><button type="button" onClick={reload}>重新整理</button></span>
      </div>
      <p className={styles.muted}>複查完之前，那一格的那個商品不會配給新的訂單。</p>
      <DataTable label="等複查的儲位" empty="沒有要複查的儲位。" headers={['儲位', '商品', '貨主', '為什麼要複查', '狀況', '操作']} rows={open.map(recount => {
        const place = `${locationCode(recount.locationId)} ${recount.sku}`;
        const waiting = awaiting(recount);
        return {
          key: recount.recountId,
          cells: [
            locationCode(recount.locationId), recount.sku, ownerName(recount.ownerId),
            <Reports recount={recount} userName={userName} />,
            waiting ? <span className={styles.warn}>數完了，{differenceLabel(waiting)}，等別人確認</span> : '等人去數',
            (waiting ? confirmCounts : canCount) ? <button type="button" aria-label={`處理 ${place}`} disabled={recount === selected}
              onClick={() => { setResult(null); setSelectedId(recount.recountId); }}>處理</button> : null,
          ],
        };
      })} />
    </section>
    <section className={styles.box}>
      <h3>最近複查完的</h3>
      <DataTable label="最近複查完的" empty="還沒有複查完的。" headers={['完成時間', '儲位', '商品', '貨主', '為什麼要複查', '每次數到的結果']} rows={closed.map(recount => ({
        key: recount.recountId,
        cells: [
          formatTime(recount.closedAt!), locationCode(recount.locationId), recount.sku, ownerName(recount.ownerId),
          <Reports recount={recount} userName={userName} />, <CountHistory counts={recount.counts} userName={userName} />,
        ],
      }))} />
    </section>
  </>;
}

interface RecountProps {
  recount: StockRecount; locationCode: string; userName: (userId: string | null) => string; onDone: (message: string) => void; onReload: () => void;
}

function Recount({ recount, locationCode, userName, onDone, onReload }: RecountProps) {
  const owner = useOwner(recount.ownerId);
  const { catalog, loading, error } = useCatalogState(owner);
  const waiting = awaiting(recount);
  const sku = catalog.findSku(recount.ownerId, recount.sku);
  return <section className={styles.box}>
    <div className={styles.row}>
      <h3>{locationCode}　{sku ? `${sku.productName} ${sku.specName}（${recount.sku}）` : recount.sku}</h3>
      <span>{owner.name}</span>
      <span className={styles.push}><button type="button" onClick={onReload}>重新整理</button></span>
    </div>
    {error ? <p role="alert">商品資料載入失敗，請重新載入頁面：{error}</p>
      : loading ? <p role="status">載入商品中…</p>
        : waiting ? <Confirmation count={waiting} userName={userName} onDone={onDone} />
          : <CountForm recount={recount} hasExpiryDate={sku?.hasExpiryDate ?? true} onDone={onDone} />}
    {recount.counts.length > (waiting ? 1 : 0) ? <>
      <p className={styles.muted}>之前數過：</p>
      <CountHistory counts={recount.counts.filter(count => count !== waiting)} userName={userName} />
    </> : null}
  </section>;
}

interface Row { expiryDate: string | null; added: boolean; good: string; damaged: string }

/** 故意不顯示帳上數量，只說要分開數哪幾種效期。 */
function CountForm({ recount, hasExpiryDate, onDone }: { recount: StockRecount; hasExpiryDate: boolean; onDone: (message: string) => void }) {
  const [countId] = useState(() => crypto.randomUUID());
  const [rows, setRows] = useState<Row[]>(() => (recount.expiryDates.length === 0 && !hasExpiryDate ? [null] : recount.expiryDates)
    .map(expiryDate => ({ expiryDate, added: false, good: '', damaged: '0' })));
  const [note, setNote] = useState('');
  const { state, run } = useAsyncAction((counted: Parameters<typeof countStock>[1]) => countStock(recount.recountId, counted));

  const change = (index: number, next: Partial<Row>) => setRows(rows.map((row, i) => (i === index ? { ...row, ...next } : row)));
  const duplicated = new Set(rows.map(row => row.expiryDate)).size < rows.length;

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (state.status === 'pending' || duplicated) return;
    const count = await run({
      countId, shelfVersion: recount.shelfVersion, note: note.trim() || null,
      lines: rows.map(row => ({ expiryDate: row.expiryDate, goodQuantity: Number(row.good), damagedQuantity: Number(row.damaged) })),
    });
    if (count) onDone(count.status === 'APPLIED' ? `${appliedLabel(count)}這一格已經可以賣了。`
      : `和帳上${differenceLabel(count)}，要由另一個人確認後才會更正庫存。這一格先不能賣。`);
  }

  return <form onSubmit={event => void submit(event)}>
    <fieldset className={styles.choice} disabled={state.status === 'pending'}>
      <legend>現在架上有幾件</legend>
      <p className={styles.full}>只數還在這一格的，已經被揀走的不算。壞的會從庫存扣掉，請另外放，不要放回這一格。</p>
      {rows.length === 0 ? <p className={styles.full}>帳上這一格已經沒有貨。架上還有的話，請加上效期和件數；真的沒有就直接送出。</p> : null}
      {rows.map((row, index) => {
        const name = row.added ? `第 ${index + 1} 種` : row.expiryDate ? `效期 ${row.expiryDate}` : '';
        return <fieldset key={index} className={styles.putaway}>
          {name ? <legend>{name}</legend> : null}
          {row.added ? <label>效期　<input type="date" required aria-label={`${name}的效期`} value={row.expiryDate ?? ''}
            onChange={event => change(index, { expiryDate: event.target.value })} /></label> : null}
          <label>好的　<input type="number" required min={0} max={999999999} className={styles.quantity} aria-label={`${name} 好的幾件`.trim()} value={row.good}
            onChange={event => change(index, { good: event.target.value })} /></label>
          <label>壞的　<input type="number" required min={0} max={999999999} className={styles.quantity} aria-label={`${name} 壞的幾件`.trim()} value={row.damaged}
            onChange={event => change(index, { damaged: event.target.value })} /></label>
          {row.added ? <button type="button" onClick={() => setRows(rows.filter((_, i) => i !== index))}>移除</button> : null}
        </fieldset>;
      })}
      {hasExpiryDate ? <div><button type="button" onClick={() => setRows([...rows, { expiryDate: '', added: true, good: '', damaged: '0' }])}>架上還有別的效期</button></div> : null}
      <TextField label="說明" value={note} onChange={setNote} required={false} maxLength={512} hint="可不填，例如在哪裡找到、怎麼壞的" wide />
      <div className={styles.row}><button type="submit" className={styles.main}>送出</button></div>
      {duplicated ? <p role="alert" className={`${styles.full} ${styles.bad}`}>有兩列的效期一樣，請合在一起。</p> : null}
      {state.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(state.message)}</p> : null}
    </fieldset>
  </form>;
}

function Confirmation({ count, userName, onDone }: {
  count: StockCount; userName: (userId: string | null) => string; onDone: (message: string) => void;
}) {
  const userId = useCurrentUser()?.userId;
  const [rejecting, setRejecting] = useState(false);
  const { state, run } = useAsyncAction(() => confirmCount(count));
  const mine = count.countedBy !== null && count.countedBy === userId;

  async function confirm() {
    const confirmed = await run();
    if (confirmed) onDone(`${appliedLabel(confirmed)}這一格已經可以賣了。`);
  }

  return <>
    <p>{userName(count.countedBy)} 在 {formatTime(count.countedAt)} 數的{count.note ? `：${count.note}` : ''}</p>
    <DataTable label="數到的結果" headers={['效期', '帳上應該在架上', '好的', '壞的', '確認後庫存']} rows={count.lines.map(line => ({
      key: line.expiryDate ?? '',
      cells: [line.expiryDate ?? '無', `${line.shelfQuantity} 件`, `${line.goodQuantity} 件`, `${line.damagedQuantity} 件`, changeLabel(line.difference)],
    }))} />
    <div className={styles.row}>
      {mine ? <p className={styles.warn}>超過可以自己確認的件數，要由別的倉庫人員或貨主確認。數錯了可以自己退回重數。</p>
        : <button type="button" className={styles.main} disabled={state.status === 'pending'} onClick={() => void confirm()}>確認，更正庫存</button>}
      <button type="button" disabled={state.status === 'pending'} onClick={() => setRejecting(true)}>退回重數</button>
    </div>
    {state.status === 'failure' ? <p role="alert" className={styles.bad}>{errorLabel(state.message)}</p> : null}
    {rejecting ? <RejectDialog count={count} onClose={() => setRejecting(false)} onRejected={() => onDone('已經退回，請重新數一次。庫存沒有改變。')} /> : null}
  </>;
}

function RejectDialog({ count, onRejected, onClose }: { count: StockCount; onRejected: () => void; onClose: () => void }) {
  const [reason, setReason] = useState('');
  return <SaveDialog title="退回重數" submitLabel="退回" save={() => rejectCount(count, reason.trim())} onSaved={onRejected} onClose={onClose}>
    <p className={styles.full}>庫存不會改變，這一格繼續停用，等人重新數過。</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function Reports({ recount, userName }: { recount: StockRecount; userName: (userId: string | null) => string }) {
  return <ul className={styles.lines}>{recount.reports.map(report => <li key={`${report.reportedAt}/${report.cause}`}>
    {recountCauseLabel(report.cause)}{report.quantity === null ? '' : ` ${report.quantity} 件`}{report.reason ? `：${report.reason}` : ''}
    <span className={styles.muted}>　{userName(report.reportedBy)}　{formatTime(report.reportedAt)}</span>
  </li>)}</ul>;
}

function CountHistory({ counts, userName }: { counts: StockCount[]; userName: (userId: string | null) => string }) {
  return <ul className={styles.lines}>{counts.map(count => <li key={count.countId}>
    {userName(count.countedBy)} 在 {formatTime(count.countedAt)} 數的，{differenceLabel(count)}{count.note ? `（${count.note}）` : ''}
    {count.decidedAt === null ? '' : count.status === 'REJECTED'
      ? `；${userName(count.decidedBy)} 退回：${count.rejectionReason}` : `；${userName(count.decidedBy)} 確認`}
  </li>)}</ul>;
}

const awaiting = (recount: StockRecount) => recount.counts.find(count => count.status === 'AWAITING_CONFIRMATION');

/** 多的和少的分開講；互相抵消的話看不出有問題。 */
function differenceLabel(count: StockCount) {
  const more = count.lines.reduce((sum, line) => sum + Math.max(line.difference, 0), 0);
  const fewer = count.lines.reduce((sum, line) => sum + Math.max(-line.difference, 0), 0);
  return [more ? `多 ${more} 件` : '', fewer ? `少 ${fewer} 件` : ''].filter(Boolean).join('、') || '相符';
}

const appliedLabel = (count: StockCount) => (differenceLabel(count) === '相符' ? '和帳上相符，庫存沒有改變。' : `庫存已經更正：${differenceLabel(count)}。`);

const changeLabel = (difference: number) => (difference === 0 ? '不變' : difference > 0 ? `加 ${difference} 件` : `減 ${-difference} 件`);
