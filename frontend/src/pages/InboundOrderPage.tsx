import { useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router';

import { retryStockUpdate, withdrawArrival } from '../api/inbound';
import type { ArrivalView, InboundOrderRecordView, InboundOrderView } from '../api/types';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { useCatalogState } from '../hooks/useCatalog';
import { useUserNames } from '../hooks/useUserNames';
import { arrivalStatusLabel, errorLabel, inboundRecordTypeLabel, putawayStatusLabel, receivingClosureLabel } from '../i18n/labels';
import { refreshInboundCounts } from '../inbound/counts';
import { CreateOrderDialog, type OrderDraft } from '../inbound/CreateOrderDialog';
import styles from '../inbound/Inbound.module.css';
import { InboundDialog, productNameOf, type InboundAction } from '../inbound/InboundDialog';
import { acceptsArrival, activeArrivals, remainingToPutAway } from '../inbound/progress';
import { useInboundOrder } from '../inbound/useInboundOrder';
import { useOwnerSession } from '../owner/OwnerSession';
import { OrderStatus } from './InboundPage';

export function InboundOrderPage() {
  const { inboundOrderId = '' } = useParams();
  const list = (useLocation().state as { list?: string } | null)?.list ?? '';
  const { order, records, error, reload } = useInboundOrder(inboundOrderId);
  return <div className={styles.page}>
    <div><Link to={`/inbound${list}`}>← 回入庫清單</Link></div>
    {error ? <p role="alert">入庫單載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    {order ? <OrderDetail key={order.inboundOrderId} order={order} records={records} reload={reload} />
      : error ? null : <p role="status">載入入庫單中…</p>}
  </div>;
}

function OrderDetail({ order, records, reload }: { order: InboundOrderView; records: readonly InboundOrderRecordView[]; reload: () => void }) {
  const owners = useOwnerSession()?.owners ?? [];
  const found = owners.find(owner => owner.ownerId === order.ownerId);
  const fallback = useMemo(() => ({ ownerId: order.ownerId, code: '', name: order.ownerId }), [order.ownerId]);
  const owner = found ?? fallback;
  const { catalog, error: catalogError, reload: reloadCatalog } = useCatalogState(owner);
  const { handleInbound, createInboundOrder } = usePermissions();
  const navigate = useNavigate();
  const [action, setAction] = useState<InboundAction | null>(null);
  const [draft, setDraft] = useState<OrderDraft | null>(null);
  const [sending, setSending] = useState(false);
  const [failure, setFailure] = useState<string | null>(null);
  const productName = productNameOf(catalog, order.ownerId);
  const locationName = (locationId: string) =>
    catalog.locationsOf(order.facilityId).find(location => location.locationId === locationId)?.name ?? locationId;

  function finish() {
    setAction(null);
    setFailure(null);
    reload();
    void refreshInboundCounts();
  }

  async function send(request: () => Promise<unknown>) {
    if (sending) return;
    setSending(true);
    setFailure(null);
    try {
      await request();
    } catch (cause) {
      setFailure(errorLabel(cause instanceof Error ? cause.message : String(cause)));
    } finally {
      setSending(false);
      reload();
      void refreshInboundCounts();
    }
  }

  const arrivals = activeArrivals(order);
  const withdrawn = order.arrivals.length - arrivals.length;
  const toInspect = arrivals.find(arrival => arrival.status === 'AWAITING_INSPECTION');
  const open = acceptsArrival(order);
  const shortages = order.lines.filter(line => line.outstandingQuantity > 0);

  return <>
    <div className={styles.row}>
      <h2>{order.externalOrderNo}</h2>
      <span>{owner.name}</span>
      <span className={styles.muted}>{catalog.findFacility(order.ownerId, order.facilityId)?.name}</span>
      <span className={styles.muted}>預定到倉日 {order.expectedArrivalDate}</span>
      {order.overdue ? <span className={styles.bad}>逾期</span> : null}
      <OrderStatus order={order} />
      <span className={styles.push}>
        {handleInbound && open ? <button type="button" onClick={() => setAction({ kind: 'arrive' })}>
          {toInspect ? '另一車到倉' : '先記錄到倉，稍後驗收'}</button> : null}
        {handleInbound && order.status === 'PARTIALLY_ARRIVED' && !toInspect
          ? <button type="button" onClick={() => setAction({ kind: 'close-receiving' })}>不會再送，結束</button> : null}
        {createInboundOrder && order.status === 'AWAITING_ARRIVAL'
          ? <button type="button" onClick={() => setAction({ kind: 'cancel' })}>取消入庫單</button> : null}
        {handleInbound && toInspect
          ? <button type="button" className={styles.main} onClick={() => setAction({ kind: 'inspect', arrival: toInspect })}>驗收第 {toInspect.sequence} 車</button>
          : handleInbound && open
            ? <button type="button" className={styles.main} onClick={() => setAction({ kind: 'inspect', arrival: null })}>到倉並完成驗收</button> : null}
      </span>
    </div>
    {catalogError ? <p role="alert">商品與儲位載入失敗，暫時只能顯示編號：{catalogError} <button type="button" onClick={reloadCatalog}>重試</button></p> : null}
    {failure ? <p role="alert" className={styles.bad}>{failure}</p> : null}
    {order.cancelled ? <p className={styles.note}>已取消，原因：{order.cancelled.reason}</p> : null}
    {order.receivingClosed ? <div className={`${styles.note} ${styles.row}`}>
      <span>這張單已不再收貨（{receivingClosureLabel(order.receivingClosed.type)}{order.receivingClosed.reason ? `：${order.receivingClosed.reason}` : ''}）。
        {shortages.length > 0 ? '之後又送來的貨，請另開一張入庫單。' : ''}</span>
      {createInboundOrder && shortages.length > 0 && found ? <button type="button" onClick={() => setDraft({
        ownerId: order.ownerId, facilityId: order.facilityId, externalOrderNo: order.externalOrderNo,
        quantities: Object.fromEntries(shortages.map(line => [line.skuCode, String(line.outstandingQuantity)])),
      })}>另開一張（帶入還差的數量）</button> : null}
    </div> : null}
    <div className={styles.row}>
      <span>備註：{order.note ?? '無'}</span>
      {handleInbound ? <button type="button" onClick={() => setAction({ kind: 'edit-note' })}>修改備註</button> : null}
    </div>

    <section className={styles.box}>
      <h3>商品</h3>
      <DataTable label="商品" headers={['商品', '預告', '良品', '不良', '已上架', '還差']} rows={order.lines.map(line => ({
        key: line.skuCode,
        cells: [productName(line.skuCode), line.expectedQuantity, line.acceptedQuantity, line.damagedQuantity, line.putawayQuantity,
          line.excessQuantity > 0 ? <span className={styles.warn}>多 {line.excessQuantity}</span>
            : line.outstandingQuantity > 0 ? `${line.outstandingQuantity}${open ? '' : '（不再送）'}` : '到齊'],
      }))} />
    </section>

    {arrivals.length === 0 ? <section className={styles.box}><p className={styles.muted}>還沒有車到倉。</p></section> : null}
    {arrivals.map(arrival => <ArrivalSection key={arrival.arrivalId} arrival={arrival} stockPageState={{ selectedOwnerId: order.ownerId, facilityId: order.facilityId }}
      canHandle={handleInbound} sending={sending}
      productName={productName} locationName={locationName} onAction={setAction}
      onWithdraw={() => void send(() => withdrawArrival(order.inboundOrderId, arrival.arrivalId))}
      onRetry={putawayId => void send(() => retryStockUpdate(order.inboundOrderId, arrival.arrivalId, putawayId))} />)}
    {withdrawn > 0 ? <p className={styles.muted}>另有 {withdrawn} 車按錯而撤回，不列入計算。</p> : null}

    <OrderHistory order={order} records={records} productName={productName} locationName={locationName} />

    {action ? <InboundDialog action={action} order={order} ownerName={owner.name} catalog={catalog} onDone={finish} onClose={finish} /> : null}
    {draft ? <CreateOrderDialog owners={owners} draft={draft} onClose={() => setDraft(null)}
      onCreated={created => { void refreshInboundCounts(); void navigate(`/inbound/${created.inboundOrderId}`); }} /> : null}
  </>;
}

function ArrivalSection({ arrival, stockPageState, canHandle, sending, productName, locationName, onAction, onWithdraw, onRetry }: {
  arrival: ArrivalView; stockPageState: { selectedOwnerId: string; facilityId: string }; canHandle: boolean; sending: boolean;
  productName: (skuCode: string) => string; locationName: (locationId: string) => string;
  onAction: (action: InboundAction) => void; onWithdraw: () => void; onRetry: (putawayId: string) => void;
}) {
  const nameOf = useUserNames(useMemo(() => [arrival.arrived.userId], [arrival.arrived.userId]));
  const remaining = remainingToPutAway(arrival);
  const headingId = `arrival-${arrival.arrivalId}`;
  return <section className={styles.box} aria-labelledby={headingId}>
    <div className={styles.row}>
      <h3 id={headingId}>第 {arrival.sequence} 車</h3>
      <span className={styles.muted}>{timeLabel(arrival.arrived.at)} 到倉　{nameOf(arrival.arrived.userId)}</span>
      <span className={arrival.status === 'STOCKED' ? styles.ok : styles.warn}>{arrivalStatusLabel(arrival.status)}</span>
      {canHandle ? <span className={styles.push}>
        {arrival.status === 'AWAITING_INSPECTION'
          ? <button type="button" disabled={sending} onClick={onWithdraw}>按錯了，撤回到倉</button> : null}
        {arrival.inspected && arrival.putaways.length === 0 && !arrival.putawayClosed
          ? <button type="button" onClick={() => onAction({ kind: 'inspect', arrival })}>重新驗收</button> : null}
        {remaining > 0 ? <>
          <button type="button" onClick={() => onAction({ kind: 'close-putaway', arrival })}>剩下的不上架</button>
          <button type="button" className={styles.main} onClick={() => onAction({ kind: 'put-away', arrival })}>上架（剩 {remaining} 件）</button>
        </> : null}
      </span> : null}
    </div>
    {arrival.inspected ? <ul className={styles.plain}>{arrival.lines.map(line => <li key={line.skuCode} className={styles.row}>
      <strong>{productName(line.skuCode)}</strong>
      <span>已上架 {line.putawayQuantity}／良品 {line.acceptedQuantity}</span>
      <span className={styles.muted}>不良 {line.damagedQuantity}</span>
      {canHandle && arrival.putaways.length > 0 && remaining > 0
        ? <button type="button" aria-label={`更正 ${productName(line.skuCode)} 的良品數量`}
          onClick={() => onAction({ kind: 'adjust', arrival, skuCode: line.skuCode })}>更正良品數量</button> : null}
    </li>)}</ul> : <p className={styles.muted}>車已到倉，等待驗收。</p>}
    {arrival.putawayClosed ? <p className={styles.note}>剩下的不上架，原因：{arrival.putawayClosed.reason}</p> : null}
    {arrival.putaways.some(putaway => putaway.status === 'NEEDS_ATTENTION')
      ? <p className={styles.note}>貨不用再搬，只是庫存還沒加上。按「再試一次」後如果又變回「需要處理」，請把貨主單號告訴系統維運人員。</p> : null}
    {arrival.putaways.length > 0 ? <DataTable label={`第 ${arrival.sequence} 車上架紀錄`}
      headers={['上架紀錄', '件數', '儲位', '入庫日', '效期', '庫存']} rows={arrival.putaways.map(putaway => ({
        key: putaway.putawayId,
        cells: [productName(putaway.skuCode), putaway.quantity, locationName(putaway.locationId), putaway.inDate, putaway.expiryDate ?? '沒有效期',
          <span className={styles.row}>
            <span className={putaway.status === 'STOCKED' ? styles.ok : putaway.status === 'NEEDS_ATTENTION' ? styles.bad : styles.warn}>
              {putawayStatusLabel(putaway.status)}</span>
            {canHandle && putaway.status === 'NEEDS_ATTENTION'
              ? <button type="button" disabled={sending} onClick={() => onRetry(putaway.putawayId)}>再試一次</button> : null}
            {canHandle && putaway.status === 'STOCKED'
              ? <Link to="/stock" state={stockPageState}>上架記錯了？到庫存更正</Link> : null}
          </span>],
      }))} /> : null}
  </section>;
}

function OrderHistory({ order, records, productName, locationName }: {
  order: InboundOrderView; records: readonly InboundOrderRecordView[];
  productName: (skuCode: string) => string; locationName: (locationId: string) => string;
}) {
  const nameOf = useUserNames(useMemo(() => records.map(entry => entry.userId), [records]));
  const newestFirst = records.map((entry, index) => ({ entry, index })).reverse();

  function content(entry: InboundOrderRecordView): ReactNode {
    const arrival = order.arrivals.find(candidate => candidate.arrivalId === entry.arrivalId);
    const putaway = arrival?.putaways.find(candidate => candidate.putawayId === entry.putawayId);
    const lines = [
      ...(entry.type === 'ORDER_CREATED' ? [order.lines.map(line => `${productName(line.skuCode)} ${line.expectedQuantity}`).join('、')] : []),
      ...(putaway ? [`${productName(putaway.skuCode)} ${putaway.quantity} 件 → ${locationName(putaway.locationId)}`] : []),
      ...entry.changes.map(change => changeLabel(change, productName)),
    ];
    return <>{arrival ? `第 ${arrival.sequence} 車` : null}
      {lines.length > 0 ? <ul className={styles.lines}>{lines.map(line => <li key={line}>{line}</li>)}</ul> : null}</>;
  }

  return <section className={styles.box}>
    <h3>操作紀錄</h3>
    <p className={styles.muted}>只會新增，不能修改或刪除。</p>
    <DataTable label="操作紀錄" headers={['時間', '操作人', '動作', '內容（改前 → 改後）', '原因']} rows={newestFirst.map(({ entry, index }) => ({
      key: String(index),
      cells: [timeLabel(entry.at), nameOf(entry.userId), inboundRecordTypeLabel(entry.type), content(entry), entry.reason],
    }))} />
  </section>;
}

function changeLabel(change: InboundOrderRecordView['changes'][number], productName: (skuCode: string) => string): string {
  if (change.field === 'RECEIVING_CLOSURE') return `${receivingClosureLabel(change.before)} → ${receivingClosureLabel(change.after)}`;
  const subject = change.field === 'NOTE' ? '備註'
    : `${change.skuCode === null ? '' : `${productName(change.skuCode)} `}${change.field === 'ACCEPTED_QUANTITY' ? '良品' : '不良'}`;
  return change.before === null && change.field !== 'NOTE' ? `${subject} ${change.after}`
    : `${subject} ${change.before ?? '無'} → ${change.after ?? '無'}`;
}

function timeLabel(at: string) {
  return new Date(at).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' });
}
