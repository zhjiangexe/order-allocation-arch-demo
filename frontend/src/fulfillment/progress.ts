import type { OrderFulfillmentView } from '../api/types';

export interface FulfillmentProgress {
  state: 'waiting' | 'unconfirmed' | 'completed' | 'cancelling' | 'cancelled' | 'unknown';
  stopTracking: boolean;
  message: string;
  businessComplete: boolean;
}

const orderStates = ['PENDING', 'ALLOCATED', 'FULFILLED', 'CANCELLED'];
const operationStates = ['CONFIRMED', 'RESERVED', 'ASSIGNED', 'DONE', 'CANCELLED'];
const shipmentStates = ['CREATED', 'WAITING_FOR_STOCK', 'RELEASED', 'PICKING', 'PICKED', 'PACKING', 'PACKED',
  'STAGED', 'HANDED_OVER_TO_CARRIER', 'CANCELLING', 'CANCELLED'];

export function fulfillmentProgress(view: OrderFulfillmentView): FulfillmentProgress {
  const { order, stockOperation: stock } = view;
  const operation = stock?.operation;
  const matching = view.shipments.filter(s => s.shipmentId === order.fulfilledByShipmentId);
  const shipment = matching.length === 1 ? matching[0] : undefined;
  const related = view.shipments.filter(s => s.orderId === order.orderId
    && s.stockOperationId === operation?.stockOperationId);
  const sourceMatches = stock?.source.type === 'ORDER' && stock.source.operationUnitKey === 'PRIMARY'
    && stock.source.sourceId === order.orderId && operation?.ownerId === order.ownerId
    && operation.direction === 'OUTBOUND';
  const businessComplete = Boolean(order.orderId && operation?.stockOperationId && shipment?.shipmentId
    && order.status === 'FULFILLED' && operation?.state === 'DONE'
    && sourceMatches && shipment?.orderId === order.orderId
    && shipment.stockOperationId === operation.stockOperationId
    && shipment.ownerId === order.ownerId && shipment.facilityId === order.facilityId
    && shipment.status === 'HANDED_OVER_TO_CARRIER');
  const result = (state: FulfillmentProgress['state'], stopTracking: boolean, message: string) =>
    ({ state, stopTracking, message, businessComplete });

  if (!['events', 'temporal'].includes(view.orchestrationMode)) {
    return result('unknown', true, '未知履約模式，請手動重新查詢');
  }
  if (order.status === 'CANCELLED') {
    const holdsStock = ['CONFIRMED', 'RESERVED', 'ASSIGNED'].includes(operation?.state ?? '');
    return result('cancelled', !holdsStock, holdsStock ? '訂單已取消，保留的貨還沒釋放' : '訂單已取消');
  }
  if (operation?.state === 'CANCELLED' || related.some(s => s.status === 'CANCELLED' || s.status === 'CANCELLING')) {
    return result('cancelling', false, related.some(s => s.status === 'CANCELLING')
      ? '取消處理中，等倉庫找到已經拿走的貨' : '取消處理中，現場已停止作業');
  }
  if (!orderStates.includes(order.status ?? '')
    || (operation && !operationStates.includes(operation.state ?? ''))
    || related.some(s => !shipmentStates.includes(s.status ?? ''))) {
    return result('unknown', true, '未知業務狀態，尚無法確認完成');
  }
  // 兩種 driver 共用業務完成條件；Workflow Query 僅供技術診斷。
  if (businessComplete) return result('completed', true, '履約完成');
  if (order.status === 'FULFILLED' || operation?.state === 'DONE' || (stock && !sourceMatches)) {
    return result('unconfirmed', false, '尚無法確認完成，等待關聯資料一致');
  }
  if (operation?.state === 'CONFIRMED') {
    return result('waiting', false, related.some(s => s.status === 'WAITING_FOR_STOCK')
      ? '保留的貨已不夠，等待補貨後重新保留' : '等待分配；請核對庫存與批次狀態');
  }
  return result('waiting', false, operation?.state === 'RESERVED'
    ? '已保留數量，等倉庫人員放行；放行後才決定從哪個儲位拿' : '履約進行中');
}
