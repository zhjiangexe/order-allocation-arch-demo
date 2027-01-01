import { temporalWorkflowUrl } from '../fulfillment/temporalWorkflowUrl';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { useEffect, useId, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router';
import { usePermissions } from '../auth/AuthGate';
import type { Catalog } from '../api/catalog';
import type { OrderFulfillmentView } from '../api/types';
import { detailUrl, parseDetail } from '../fulfillment/navigation';
import { NewOrderLink } from '../inbound/NewOrderLink';
import { CancelOrderDialog } from './CancelOrderDialog';
import { OrderRecords } from './OrderRecords';
import { useUserNames } from '../hooks/useUserNames';
import { useFulfillmentTracking } from '../hooks/useFulfillmentTracking';
import {
  cartonStatusLabel,
  operationStateLabel,
  operationUnitLabel,
  shipmentStatusLabel,
  sourceTypeLabel,
  weightLabel,
  workflowAllocationLabel,
  workflowOutcomeLabel,
  workflowPhaseLabel,
  workflowQueryStatusLabel,
  workflowShipmentTerminalLabel, remainingDaysLabel } from '../i18n/labels';
import styles from './FulfillmentDrawer.module.css';

const orderStatuses = [
  { value: 'PENDING', label: '待分配', description: '已收單，尚未完成庫存分配' },
  { value: 'ALLOCATED', label: '已分配', description: '貨已保留，等待倉內作業與出貨完成' },
  { value: 'FULFILLED', label: '履約完成', description: '已交接承運商、完成出庫並記錄履約完成' },
  { value: 'CANCELLED', label: '已取消', description: '訂單已取消，非正常履約完成' },
];

const time = (value: string | number | null) => value === null ? '—' : new Date(value).toLocaleString('zh-TW');

/** 可放在 orders 或 allocations 的路由內；一次只掛一個詳情追蹤。 */
export function FulfillmentDrawerRoute({ catalog }: { catalog: Catalog }) {
  const location = useLocation();
  const navigate = useNavigate();
  const detail = parseDetail(location.pathname, location.search);
  const close = () => void navigate(detailUrl(detail.list.page, location.search, null), { replace: true });
  if (detail.invalidOrderId) return <p role="alert">訂單 ID 格式無效。<button onClick={close}>關閉詳情</button></p>;
  return detail.orderId ? <FulfillmentDrawer key={detail.orderId} orderId={detail.orderId} catalog={catalog} onClose={close} /> : null;
}

export function FulfillmentDrawer({ orderId, catalog, onClose }: {
  orderId: string; catalog: Catalog; onClose: () => void;
}) {
  const tracking = useFulfillmentTracking(orderId);
  const workflowUrl = tracking.data?.orchestrationMode === 'temporal'
    && tracking.data.workflowQueryStatus === 'AVAILABLE'
    && tracking.data.temporalWorkflow?.orderId === orderId ? temporalWorkflowUrl(orderId) : null;
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const [copyMessage, setCopyMessage] = useState('');
  const { cancelOrder } = usePermissions();
  const [cancelling, setCancelling] = useState(false);
  const [cancelRequested, setCancelRequested] = useState(false);
  const cancellable = cancelOrder && !cancelRequested && tracking.data !== null && canRequestCancellation(tracking.data);
  useEffect(() => {
    const previous = document.activeElement;
    const element = dialog.current!;
    element.showModal();
    const overflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => {
      element.close();
      document.body.style.overflow = overflow;
      if (previous instanceof HTMLElement && previous !== document.body && previous.isConnected
        && !previous.matches(':disabled')) previous.focus();
      else document.querySelector<HTMLElement>('[data-fulfillment-list-heading]')?.focus();
    };
  }, []);
  async function copyIds() {
    const data = tracking.data;
    try {
      await navigator.clipboard.writeText([
        `orderId: ${orderId}`,
        ...(data?.stockOperation ? [`stockOperationId: ${data.stockOperation.operation.stockOperationId}`] : []),
        ...(data?.shipments.map(s => `shipmentId: ${s.shipmentId}`) ?? []),
      ].join('\n'));
      setCopyMessage('已複製 IDs');
    } catch { setCopyMessage('無法複製，請從下方技術資訊手動選取'); }
  }
  return <><dialog ref={dialog} className={styles.drawer} aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); onClose(); }}
    onClick={event => {
      if (event.target !== event.currentTarget) return;
      const bounds = event.currentTarget.getBoundingClientRect();
      if (event.clientX < bounds.left || event.clientX > bounds.right
        || event.clientY < bounds.top || event.clientY > bounds.bottom) onClose();
    }}>
    <header className={styles.header}>
      <h2 id={titleId}>訂單履約</h2>
      <button type="button" onClick={onClose}>關閉詳情</button>
    </header>
    <div className={styles.content}>
      <div className={styles.actions}>
        <button disabled={tracking.loading} onClick={tracking.refresh}>重新查詢履約</button>
        <button disabled={tracking.loading && tracking.paused}
          onClick={tracking.paused ? tracking.resume : tracking.pause}>
          {tracking.paused ? '恢復自動追蹤' : '暫停自動追蹤'}
        </button>
        {workflowUrl ? <button type="button" title="在 Temporal UI 查看工作流程（新分頁）"
          onClick={() => window.open(workflowUrl, '_blank', 'noopener,noreferrer')}>Temporal</button> : null}
        <button onClick={() => void copyIds()}>複製 IDs</button>
        {cancellable ? <button type="button" onClick={() => setCancelling(true)}>取消訂單</button> : null}
      </div>
      <p aria-live="polite">{tracking.loading ? '查詢中…' : tracking.paused ? '自動追蹤已停止' : '自動追蹤中（每次查詢完成後間隔 2 秒）'}</p>
      <p>快照取得時間：{time(tracking.fetchedAt)}</p>
      {tracking.error ? <p role="alert" className={styles.error}>{tracking.error}。資料可能過時，請重新查詢。</p> : null}
      {copyMessage ? <p role="status">{copyMessage}</p> : null}
      {cancelRequested && tracking.data?.order.status !== 'CANCELLED'
        ? <p role="status">已送出取消申請，結果會出現在下方的操作紀錄。</p> : null}
      {tracking.data ? <div className={styles.progress}>
        <ul className={styles.orderStatuses} aria-label="所有訂單狀態">
          {orderStatuses.map(status => <li key={status.value}>
            <span tabIndex={0} aria-describedby={`${titleId}-${status.value}-help`}
              aria-label={`${status.value}，${status.description}${status.value === tracking.data?.order.status ? '，目前狀態' : ''}`}
              className={status.value === tracking.data?.order.status ? styles.currentStatus : undefined}
              aria-current={status.value === tracking.data?.order.status ? 'step' : undefined}>
              <span>{status.label}</span>
              <small>{status.value}</small>
            </span>
            <span role="tooltip" id={`${titleId}-${status.value}-help`} className={styles.statusTooltip}>
              <strong>{status.value} · {status.label}</strong><br />{status.description}
            </span>
          </li>)}
        </ul>
        {tracking.progress && tracking.progress.state !== 'completed'
          ? <p role="status" className={styles.progressNote}>{tracking.progress.message}</p> : null}
      </div> : null}
      {tracking.data ? <>
        <FulfillmentDetails data={tracking.data} catalog={catalog} />
        <section><h3>操作紀錄</h3>
          <OrderRecords orderId={orderId} revision={tracking.fetchedAt} locationName={locationId =>
            catalog.locationsOf(tracking.data!.order.facilityId).find(l => l.locationId === locationId)?.name ?? locationId} />
        </section>
      </>
        : <p>{tracking.loading ? '正在讀取訂單與履約資料…' : '尚無可顯示的履約資料。'}</p>}
      <details><summary>技術資訊</summary><p>orderId：{orderId}</p>
        <p>stockOperationId：{tracking.data?.stockOperation?.operation.stockOperationId ?? '—'}</p>
        {tracking.data?.shipments.map(s => <p key={s.shipmentId}>shipmentId：{s.shipmentId}</p>)}
      </details>
    </div>
  </dialog>
  {cancelling && tracking.data ? <CancelOrderDialog order={tracking.data.order} onClose={() => setCancelling(false)}
    onRequested={() => {
      setCancelling(false);
      setCancelRequested(true);
      tracking.resume();
    }} /> : null}
  </>;
}

/** 已交接、已取消或正在取消的訂單不顯示按鈕；真正能不能取消由後端決定。 */
function canRequestCancellation({ order, shipments }: OrderFulfillmentView) {
  return (order.status === 'PENDING' || order.status === 'ALLOCATED')
    && !shipments.some(shipment => ['HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED'].includes(shipment.status ?? ''));
}

/** 純內容元件，fixtures 可直接驗證，不必等待輪詢。 */
export function FulfillmentDetails({ data, catalog }: { data: OrderFulfillmentView; catalog: Catalog }) {
  const { carriers } = useCarriers();
  const { createInboundOrder } = usePermissions();
  const { order, stockOperation: stock, temporalWorkflow: workflow } = data;
  const workflowUrl = data.orchestrationMode === 'temporal' ? temporalWorkflowUrl(order.orderId) : null;
  const operation = stock?.operation;
  const userName = useUserNames(useMemo(
    () => data.shipments.flatMap(shipment => shipment.pickTasks.map(task => task.pickedBy)), [data.shipments]));
  const location = catalog.locationsOf(order.facilityId).find(l => l.locationId === operation?.fromLocationId);
  // 已配到貨或已結束的訂單不需要補貨。
  const canSupply = createInboundOrder && order.status === 'PENDING' && catalog.findFacility(order.ownerId, order.facilityId);
  return <>
    <section>
      <h3>{order.externalOrderNo}</h3>
      <dl className={styles.facts}>
        <dt>模式</dt><dd>{data.orchestrationMode === 'events' ? '事件驅動' : data.orchestrationMode === 'temporal' ? 'Temporal' : data.orchestrationMode}</dd>
        <dt>貨主</dt><dd>{catalog.owners.find(o => o.ownerId === order.ownerId)?.name ?? order.ownerId}</dd>
        <dt>設施</dt><dd>{catalog.findFacility(order.ownerId, order.facilityId)?.name ?? order.facilityId}</dd>
        <dt>怎麼送</dt><dd>{deliveryLabel(order, carriers)}</dd>
        <dt>地址／分區</dt><dd>{order.shipToAddress}／{order.shipToZone}</dd>
        <dt>承諾到貨日</dt><dd>{order.promisedDeliveryDate}</dd>
        <dt>最晚離倉時間</dt><dd>{time(order.dispatchBy)}</dd>
        <dt>放行優先級</dt><dd>{order.releasePriority}</dd>
        <dt>訂單履約時間</dt><dd>{time(order.fulfilledAt)}</dd>
      </dl>
      <ul>{order.lines.map(line => <li key={line.orderLineId}>
        第 {line.lineNo} 行 · {line.skuCode} × {line.quantity}{remainingDaysLabel(line.minRemainingDays)}{' '}
        {canSupply && catalog.findSku(order.ownerId, line.skuCode) ? <NewOrderLink draft={{
          ownerId: order.ownerId, facilityId: order.facilityId, quantities: { [line.skuCode]: String(line.quantity) },
        }} /> : null}
      </li>)}</ul>
      {canSupply ? <p>補進來的貨不保證由本訂單優先取得。</p> : null}
    </section>
    <section><h3>庫存作業與分配批次</h3>
      {!stock ? <p>尚無庫存作業或分配資料。</p> : <>
        <p>作業狀態：{operationStateLabel(operation?.state)} · 來源：{sourceTypeLabel(stock.source.type)}／{operationUnitLabel(stock.source.operationUnitKey)}</p>
        <p>入列時間：{time(operation?.enqueuedAt ?? null)} · 來源儲位：{location?.name ?? operation?.fromLocationId ?? '—'}</p>
        {stock.moves.length === 0 ? <p>尚無庫存移動明細。</p> : stock.moves.map(move => <article className={styles.card} key={move.moveId}>
          <h4>第 {move.lineSequence ?? '—'} 行 · {move.skuCode} × {move.quantity}</h4>
          <p>{operationStateLabel(move.state)} · 指定儲位時間：{time(move.assignedAt)}</p>
          {move.batches.length === 0 ? <p>尚未指定儲位。</p> : <div className={styles.scroll}><table>
            <thead><tr><th>批次識別碼</th><th>入庫日</th><th>效期</th><th>數量</th></tr></thead>
            <tbody>{move.batches.map(batch => <tr key={`${batch.stockQuantId}:${batch.locationId}`}>
              <td>{batch.stockQuantId}</td><td>{batch.inDate}</td><td>{batch.expiryDate ?? '沒有效期'}</td><td>{batch.quantity}</td>
            </tr>)}</tbody>
          </table></div>}
        </article>)}
      </>}
    </section>
    <section><h3>出貨作業</h3>
      {data.shipments.length === 0 ? <p>尚未建立出貨作業。</p> : data.shipments.map(shipment => <article className={styles.card} key={shipment.shipmentId}>
        <h4>{shipment.shipmentId === order.fulfilledByShipmentId ? '訂單履約所屬出貨作業' : '出貨作業'}</h4>
        <p>{shipmentStatusLabel(shipment.status)} · 建立時間：{time(shipment.createdAt)}</p>
        <p>出貨作業識別碼：{shipment.shipmentId}</p>
        <p>作業：{shipment.stockOperationId}</p>
        <p>品項 {shipment.lines.length} 行 · 揀貨 {shipment.pickTasks.filter(t => t.status === 'PICKED').length}／{shipment.pickTasks.length} 筆</p>
        {shipment.pickTasks.some(task => task.confirmedAt) ? <div className={styles.scroll}><table aria-label="這張出貨單的揀貨">
          <thead><tr><th>儲位</th><th>商品</th><th>數量</th><th>揀貨人</th><th>時間</th></tr></thead>
          <tbody>{shipment.pickTasks.filter(task => task.confirmedAt).map(task => <tr key={task.pickTaskId}>
            <td>{catalog.locationsOf(order.facilityId).find(l => l.locationId === task.sourceLocationId)?.name ?? task.sourceLocationId}</td>
            <td>{task.skuCode}</td><td>{task.pickedQuantity} 件</td><td>{userName(task.pickedBy)}</td><td>{time(task.confirmedAt)}</td>
          </tr>)}</tbody>
        </table></div> : null}
        {shipment.load ? <p>班車：{time(shipment.load.plannedDepartureAt)} 離開，門口 {shipment.load.dockDoorCode}
          {shipment.load.handedOverAt ? `，${time(shipment.load.handedOverAt)} 已交接` : ''}
          {shipment.load.receiverName ? `給 ${shipment.load.receiverName}` : ''}</p> : null}
        {shipment.cartons.length === 0 ? null : <>
          <p>箱子 {shipment.cartons.length} 箱</p>
          <div className={styles.scroll}><table aria-label="這張出貨單的箱子">
            <thead><tr><th>箱號</th><th>內容</th><th>物流單號</th><th>重量</th><th>狀態</th></tr></thead>
            <tbody>{shipment.cartons.map(carton => <tr key={carton.cartonNo}>
              <td>{carton.cartonNo}</td>
              <td>{carton.lines.map(line => `${line.skuCode} ${line.quantity} 件`).join('、')}</td>
              <td>{carton.trackingNo ?? '未填'}</td><td>{weightLabel(carton.weightGrams)}</td><td>{cartonStatusLabel(carton.status)}</td>
            </tr>)}</tbody>
          </table></div>
        </>}
      </article>)}
    </section>
    {data.orchestrationMode === 'temporal' ? <section><h3>Temporal 工作流程</h3>
      {workflowUrl ? <p><a href={workflowUrl} target="_blank" rel="noopener noreferrer">在 Temporal UI 查看工作流程（新分頁）</a></p>
        : <p>尚未設定有效的 Temporal UI 位址或命名空間。</p>}
      <details><summary>流程協調技術資訊</summary>
      <p>此處顯示 Temporal 協調進度；履約狀態與事件驅動流程使用相同的業務資料判斷。</p>
      <p>查詢狀態：{workflowQueryStatusLabel(data.workflowQueryStatus)}</p>
      {data.workflowQueryStatus === 'UNAVAILABLE' ? <p>工作流程查詢暫時不可用；本次取得的業務資料仍會更新。可重新查詢或前往 Temporal UI 核對。</p> : null}
      {workflow ? <dl className={styles.facts}>
        <dt>流程協調階段</dt><dd>{workflowPhaseLabel(workflow.phase)}</dd>
        <dt>執行結果</dt><dd>{workflowOutcomeLabel(workflow.outcome)}</dd>
        <dt>目前階段進入時間</dt><dd>{time(workflow.updatedAt)}</dd>
        <dt>分配</dt><dd>{workflowAllocationLabel(workflow.allocationState)}</dd>
        <dt>交接終態</dt><dd>{workflowShipmentTerminalLabel(workflow.shipmentTerminalStatus)}</dd>
      </dl> : <p>{data.workflowQueryStatus === 'NOT_FOUND' ? '查無工作流程，可能尚未建立；不保證稍後一定啟動。' : '目前無可讀的工作流程快照。'}</p>}
      </details>
    </section> : null}
  </>;
}
