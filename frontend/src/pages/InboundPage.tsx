import { useEffect, useMemo, useState } from 'react';
import type { ReactNode } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router';

import { INBOUND_ORDER_LIMIT, listInboundOrders } from '../api/inbound';
import type { InboundOrderFilter, InboundOrderView, OwnerView } from '../api/types';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { useCatalogState } from '../hooks/useCatalog';
import { arrivalStatusLabel, inboundOrderStatusLabel } from '../i18n/labels';
import { refreshInboundCounts, useInboundCounts } from '../inbound/counts';
import { CreateOrderDialog, type OrderDraft } from '../inbound/CreateOrderDialog';
import styles from '../inbound/Inbound.module.css';
import { InboundDialog, type InboundAction } from '../inbound/InboundDialog';
import { ArrivalDialog } from '../inbound/OrderDialogs';
import {
  acceptsArrival, activeArrivals, INBOUND_FILTERS, needsAttentionCount, nextStep, remainingToPutAway, type NextStep,
} from '../inbound/progress';
import { useOwnerSession } from '../owner/OwnerSession';

/** 入庫清單：同一位倉庫人員會收所有貨主的貨，因此不跟著頁首選的貨主篩選。 */
export function InboundPage() {
  const session = useOwnerSession();
  const owners = session?.owners ?? [];
  const { handleInbound, createInboundOrder } = usePermissions();
  const [parameters, setParameters] = useSearchParams();
  const location = useLocation();
  const navigate = useNavigate();
  const counts = useInboundCounts();
  const filter = INBOUND_FILTERS.find(option => option.filter === parameters.get('filter'))?.filter ?? 'UNFINISHED';
  const orderNo = parameters.get('orderNo') ?? '';
  const [version, setVersion] = useState(0);
  const { orders, error, loading } = useInboundOrders(filter, orderNo.trim(), version);
  const [picked, setPicked] = useState<ReadonlySet<string>>(new Set());
  // 從缺貨的訂單或庫存頁過來時，直接開啟帶好內容的建立視窗。
  const requested = (location.state as { newOrder?: Partial<OrderDraft> } | null)?.newOrder;
  const [dialog, setDialog] = useState<'create' | 'arrive' | { order: InboundOrderView; action: InboundAction } | null>(requested ? 'create' : null);

  const pickedOrders = orders.filter(order => picked.has(order.inboundOrderId) && canRecordArrival(order));
  const ownerName = (ownerId: string) => owners.find(owner => owner.ownerId === ownerId)?.name ?? ownerId;

  function show(next: { filter?: InboundOrderFilter; orderNo?: string }) {
    setPicked(new Set());
    const updated = new URLSearchParams();
    const nextFilter = next.filter ?? filter;
    if (nextFilter !== 'UNFINISHED') updated.set('filter', nextFilter);
    if (next.orderNo) updated.set('orderNo', next.orderNo);
    setParameters(updated, { replace: true });
  }

  // 關閉視窗也重新讀取：操作可能已經成功一部分。
  function closeAndReload() {
    setDialog(null);
    if (requested) void navigate({ pathname: location.pathname, search: location.search }, { replace: true, state: null });
    setPicked(new Set());
    setVersion(current => current + 1);
    void refreshInboundCounts();
  }

  function row(order: InboundOrderView) {
    const attention = needsAttentionCount(order);
    const arrivals = activeArrivals(order);
    const cells: ReactNode[] = [
      <Link to={`/inbound/${order.inboundOrderId}`} state={{ list: location.search }}>{order.externalOrderNo}</Link>,
      ownerName(order.ownerId),
      <>{order.expectedArrivalDate}{order.overdue ? <span className={styles.bad}>　逾期</span> : null}</>,
      <OrderStatus order={order} />,
      <>
        {arrivals.length === 0 ? '還沒有車到倉' : `${arrivals.length} 車：${arrivals.map(arrival => arrivalStatusLabel(arrival.status)).join('、')}`}
        {attention > 0 ? <span className={styles.bad}>　{attention} 筆需要處理</span> : null}
      </>,
      `${total(order, 'acceptedQuantity')}／${total(order, 'expectedQuantity')} 件`,
    ];
    if (!handleInbound) return { key: order.inboundOrderId, cells };
    const step = nextStep(order);
    return {
      key: order.inboundOrderId,
      cells: [
        canRecordArrival(order) ? <input type="checkbox" aria-label={`勾選 ${order.externalOrderNo}`} checked={picked.has(order.inboundOrderId)}
          onChange={() => {
            const next = new Set(picked);
            if (!next.delete(order.inboundOrderId)) next.add(order.inboundOrderId);
            setPicked(next);
          }} /> : null,
        ...cells,
        step === null ? null : step.kind === 'check-problem'
          ? <Link to={`/inbound/${order.inboundOrderId}`} state={{ list: location.search }}>查看問題</Link>
          : <button type="button" onClick={() => setDialog({ order, action: actionOf(step) })}>{stepLabel(step)}</button>,
      ],
    };
  }

  const headers = ['貨主單號', '貨主', '預定到倉日', '狀態', '各車進度', '良品／預告'];
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>入庫管理</h2>
      {createInboundOrder && owners.length > 0 ? <span className={styles.push}>
        <button type="button" className={styles.main} onClick={() => setDialog('create')}>建立入庫單</button>
      </span> : null}
    </div>
    <div className={styles.tabs} role="group" aria-label="篩選入庫單">
      {INBOUND_FILTERS.map(option => <button key={option.filter} type="button" aria-pressed={orderNo === '' && option.filter === filter}
        onClick={() => show({ filter: option.filter })}>{option.label}{counts ? ` ${counts[option.count]}` : ''}</button>)}
    </div>
    <div className={styles.row}>
      <label className={`${styles.row} ${styles.search}`}>貨主單號
        <input type="search" value={orderNo} placeholder="例如 PO-1024" onChange={event => show({ orderNo: event.target.value })} />
      </label>
      {orderNo ? <span className={styles.muted}>搜尋範圍包含已結束的入庫單</span> : null}
      {pickedOrders.length > 0 ? <button type="button" className={styles.main} onClick={() => setDialog('arrive')}>
        把勾選的 {pickedOrders.length} 張記錄到倉
      </button> : null}
    </div>
    <section className={styles.box}>
      {error ? <p role="alert">入庫單載入失敗：{error} <button type="button" onClick={() => setVersion(current => current + 1)}>重試</button></p>
        : loading && orders.length === 0 ? <p role="status">載入入庫單中…</p>
          : <DataTable label="入庫單" headers={handleInbound ? ['勾選', ...headers, '下一步'] : headers} rows={orders.map(row)}
            empty={orderNo ? '找不到這個貨主單號。' : '這裡沒有要處理的入庫單。'} />}
      {orders.length === INBOUND_ORDER_LIMIT ? <p className={styles.muted}>只顯示前 {INBOUND_ORDER_LIMIT} 張，請用貨主單號搜尋其他的。</p> : null}
    </section>
    {dialog === 'create' ? owners.length === 0 ? null : <CreateOrderDialog owners={owners}
      draft={requested ?? (session?.owner ? { ownerId: session.owner.ownerId } : {})} onClose={closeAndReload}
      onCreated={order => { void refreshInboundCounts(); void navigate(`/inbound/${order.inboundOrderId}`, { state: { list: location.search } }); }} />
      : dialog === 'arrive' ? <ArrivalDialog orders={pickedOrders} ownerName={ownerName} onDone={closeAndReload} onClose={closeAndReload} />
        : dialog ? <OrderAction {...dialog} owner={owners.find(owner => owner.ownerId === dialog.order.ownerId)} onDone={closeAndReload} /> : null}
  </div>;
}

function OrderAction({ order, action, owner, onDone }: {
  order: InboundOrderView; action: InboundAction; owner: OwnerView | undefined; onDone: () => void;
}) {
  const fallback = useMemo(() => ({ ownerId: order.ownerId, code: '', name: order.ownerId }), [order.ownerId]);
  const { catalog, loading, error } = useCatalogState(owner ?? fallback);
  // 沒有商品與儲位資料就無法正確填寫，因此等載入完成才開視窗。
  if (loading) return <p role="status">載入商品與儲位中…</p>;
  if (error) return <p role="alert">商品與儲位載入失敗：{error} <button type="button" onClick={onDone}>關閉</button></p>;
  return <InboundDialog order={order} action={action} ownerName={(owner ?? fallback).name} catalog={catalog} onDone={onDone} onClose={onDone} />;
}

export function OrderStatus({ order }: { order: InboundOrderView }) {
  const tone = order.status === 'COMPLETED' ? styles.ok
    : order.status === 'AWAITING_ARRIVAL' || order.status === 'CANCELLED' ? styles.status : styles.warn;
  return <span className={tone}>{inboundOrderStatusLabel(order.status)}</span>;
}

/** 有車還沒驗收時不能再勾選，避免同一車重複記錄；真的有第二車時從詳情記錄。 */
function canRecordArrival(order: InboundOrderView) {
  return acceptsArrival(order) && !activeArrivals(order).some(arrival => arrival.status === 'AWAITING_INSPECTION');
}

function total(order: InboundOrderView, field: 'acceptedQuantity' | 'expectedQuantity') {
  return order.lines.reduce((sum, line) => sum + line[field], 0);
}

type DialogStep = Exclude<NextStep, { kind: 'check-problem' }>;

function actionOf(step: DialogStep): InboundAction {
  if (step.kind === 'put-away') return step;
  return { kind: 'inspect', arrival: step.kind === 'inspect' ? step.arrival : null };
}

function stepLabel(step: DialogStep) {
  switch (step.kind) {
    case 'inspect': return `驗收第 ${step.arrival.sequence} 車`;
    case 'put-away': return `上架（剩 ${remainingToPutAway(step.arrival)} 件）`;
    case 'arrive-and-inspect': return '到倉並驗收';
  }
}

function useInboundOrders(filter: InboundOrderFilter, externalOrderNo: string, version: number) {
  const [state, setState] = useState<{ orders: InboundOrderView[]; error: string | null; loading: boolean }>(
    { orders: [], error: null, loading: true });
  useEffect(() => {
    const controller = new AbortController();
    setState(previous => ({ ...previous, error: null, loading: true }));
    // 打字時等停下來再查。
    const timer = setTimeout(() => {
      listInboundOrders({ filter, externalOrderNo }, controller.signal)
        .then(orders => setState({ orders, error: null, loading: false }))
        .catch((cause: unknown) => {
          if (!controller.signal.aborted) setState({ orders: [], error: cause instanceof Error ? cause.message : String(cause), loading: false });
        });
    }, externalOrderNo ? 300 : 0);
    return () => { clearTimeout(timer); controller.abort(); };
  }, [filter, externalOrderNo, version]);
  return state;
}
