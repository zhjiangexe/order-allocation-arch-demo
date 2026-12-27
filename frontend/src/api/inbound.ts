import { request } from './client';
import type {
  ConfirmPutawayRequest,
  CreateInboundOrderRequest,
  InboundOrderCounts,
  InboundOrderFilter,
  InboundOrderRecordView,
  InboundOrderView,
  InspectionLine,
  UserNameView,
} from './types';

/** 後端一次最多回傳的張數。 */
export const INBOUND_ORDER_LIMIT = 100;

/** 有填貨主單號時不看篩選，已結束的入庫單也找得到。 */
export function listInboundOrders(
  query: { filter: InboundOrderFilter; externalOrderNo: string; ownerId?: string }, signal?: AbortSignal,
): Promise<InboundOrderView[]> {
  const parameters = new URLSearchParams({ limit: String(INBOUND_ORDER_LIMIT) });
  if (query.externalOrderNo) parameters.set('externalOrderNo', query.externalOrderNo);
  else parameters.set('filter', query.filter);
  if (query.ownerId) parameters.set('ownerId', query.ownerId);
  return request(`/inbound-orders?${parameters.toString()}`, signal ? { signal } : {});
}

export function getInboundOrderCounts(): Promise<InboundOrderCounts> {
  return request('/inbound-orders/counts');
}

export function getInboundOrder(inboundOrderId: string, signal?: AbortSignal): Promise<InboundOrderView> {
  return request(orderPath(inboundOrderId), signal ? { signal } : {});
}

/** 由舊到新。 */
export function listInboundOrderRecords(inboundOrderId: string, signal?: AbortSignal): Promise<InboundOrderRecordView[]> {
  return request(`${orderPath(inboundOrderId)}/records`, signal ? { signal } : {});
}

export function createInboundOrder(order: CreateInboundOrderRequest): Promise<InboundOrderView> {
  return post('/inbound-orders', order);
}

export function updateInboundOrderNote(inboundOrderId: string, note: string | null): Promise<InboundOrderView> {
  return request(`${orderPath(inboundOrderId)}/note`, { method: 'PUT', body: JSON.stringify({ note }) });
}

export function cancelInboundOrder(inboundOrderId: string, reason: string): Promise<InboundOrderView> {
  return post(`${orderPath(inboundOrderId)}/cancellation`, { reason });
}

export function closeReceiving(inboundOrderId: string, reason: string): Promise<InboundOrderView> {
  return post(`${orderPath(inboundOrderId)}/receiving-closure`, { reason });
}

/** 相同 `arrivalId` 重送只會記錄一車。 */
export function confirmArrival(inboundOrderId: string, arrivalId: string): Promise<InboundOrderView> {
  return post(`${orderPath(inboundOrderId)}/arrivals`, { arrivalId });
}

export function withdrawArrival(inboundOrderId: string, arrivalId: string): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/withdrawal`);
}

export function completeInspection(
  inboundOrderId: string, arrivalId: string, inspection: { lines: InspectionLine[]; moreExpected: boolean | null },
): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/inspection`, inspection);
}

export function reinspectArrival(
  inboundOrderId: string, arrivalId: string,
  inspection: { lines: InspectionLine[]; moreExpected: boolean | null; reason: string },
): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/reinspection`, inspection);
}

export function adjustAcceptedQuantity(
  inboundOrderId: string, arrivalId: string,
  adjustment: { skuCode: string; acceptedQuantity: number; moreExpected: boolean | null; reason: string },
): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/quantity-adjustments`, adjustment);
}

/** 相同 `putawayId` 重送只會增加一次庫存。 */
export function confirmPutaway(
  inboundOrderId: string, arrivalId: string, putaway: ConfirmPutawayRequest,
): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/putaways`, putaway);
}

export function closePutaway(inboundOrderId: string, arrivalId: string, reason: string): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/putaway-closure`, { reason });
}

export function retryStockUpdate(inboundOrderId: string, arrivalId: string, putawayId: string): Promise<InboundOrderView> {
  return post(`${arrivalPath(inboundOrderId, arrivalId)}/putaways/${encodeURIComponent(putawayId)}/stock-update-retry`);
}

/** 查不到的編號不會出現在結果裡。 */
export function listUserNames(userIds: readonly string[]): Promise<UserNameView[]> {
  return request(`/user-names?${new URLSearchParams(userIds.map(userId => ['userId', userId])).toString()}`);
}

function orderPath(inboundOrderId: string) {
  return `/inbound-orders/${encodeURIComponent(inboundOrderId)}`;
}

function arrivalPath(inboundOrderId: string, arrivalId: string) {
  return `${orderPath(inboundOrderId)}/arrivals/${encodeURIComponent(arrivalId)}`;
}

function post<T>(path: string, body?: unknown): Promise<T> {
  return request(path, { method: 'POST', ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
}
