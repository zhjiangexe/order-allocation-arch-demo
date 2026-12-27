import type { ArrivalView, InboundOrderFilter, InboundOrderView, InspectionLine } from '../api/types';

export const INBOUND_FILTERS: ReadonlyArray<{ filter: InboundOrderFilter; label: string; count: keyof import('../api/types').InboundOrderCounts }> = [
  { filter: 'UNFINISHED', label: '未完成', count: 'unfinished' },
  { filter: 'DUE', label: '今天要到', count: 'due' },
  { filter: 'AWAITING_INSPECTION', label: '待驗收', count: 'awaitingInspection' },
  { filter: 'AWAITING_PUTAWAY', label: '待上架', count: 'awaitingPutaway' },
  { filter: 'NEEDS_ATTENTION', label: '需要處理', count: 'needsAttention' },
  { filter: 'FINISHED', label: '已結束', count: 'finished' },
];

/** 按錯單而撤回的車不列入任何計算。 */
export function activeArrivals(order: InboundOrderView): ArrivalView[] {
  return order.arrivals.filter(arrival => arrival.status !== 'WITHDRAWN');
}

/** 已不再收貨或已取消的單子不能再記錄到倉。 */
export function acceptsArrival(order: InboundOrderView): boolean {
  return order.receivingClosed === null && order.cancelled === null;
}

/** 某車某商品還沒上架的良品；提前結束的車不再上架。 */
export function remainingToPutAway(arrival: ArrivalView, skuCode?: string): number {
  if (arrival.status !== 'AWAITING_PUTAWAY' && arrival.status !== 'PUTTING_AWAY') return 0;
  return arrival.lines
    .filter(line => skuCode === undefined || line.skuCode === skuCode)
    .reduce((total, line) => total + line.acceptedQuantity - line.putawayQuantity, 0);
}

export function needsAttentionCount(order: InboundOrderView): number {
  return activeArrivals(order).flatMap(arrival => arrival.putaways)
    .filter(putaway => putaway.status === 'NEEDS_ATTENTION').length;
}

export function isStockUpdating(order: InboundOrderView): boolean {
  return order.arrivals.some(arrival => arrival.putaways.some(putaway => putaway.status === 'STOCK_UPDATING'));
}

export type NextStep =
  | { kind: 'check-problem' }
  | { kind: 'inspect'; arrival: ArrivalView }
  | { kind: 'put-away'; arrival: ArrivalView }
  | { kind: 'arrive-and-inspect' };

/** 清單每一列只給一個最該先做的動作：先排除問題，再處理已經在倉庫的貨，最後才是等車。 */
export function nextStep(order: InboundOrderView): NextStep | null {
  if (needsAttentionCount(order) > 0) return { kind: 'check-problem' };
  const arrivals = activeArrivals(order);
  const toInspect = arrivals.find(arrival => arrival.status === 'AWAITING_INSPECTION');
  if (toInspect) return { kind: 'inspect', arrival: toInspect };
  const toPutAway = arrivals.find(arrival => remainingToPutAway(arrival) > 0);
  if (toPutAway) return { kind: 'put-away', arrival: toPutAway };
  return acceptsArrival(order) ? { kind: 'arrive-and-inspect' } : null;
}

export interface Shortage { skuCode: string; quantity: number }

/**
 * 以這次填的良品數量取代某一車原本的數量後，每個商品還差多少；超出的不抵銷其他商品。
 *
 * @param arrivalId 還沒記錄到倉的新車傳 `null`
 */
export function shortagesAfter(
  order: InboundOrderView, arrivalId: string | null, lines: ReadonlyArray<Pick<InspectionLine, 'skuCode' | 'acceptedQuantity'>>,
): Shortage[] {
  return order.lines
    .map(line => ({ skuCode: line.skuCode, quantity: line.expectedQuantity - acceptedAfter(order, arrivalId, lines, line.skuCode) }))
    .filter(shortage => shortage.quantity > 0);
}

export function excessesAfter(
  order: InboundOrderView, arrivalId: string | null, lines: ReadonlyArray<Pick<InspectionLine, 'skuCode' | 'acceptedQuantity'>>,
): Shortage[] {
  return order.lines
    .filter(line => lines.some(entered => entered.skuCode === line.skuCode))
    .map(line => ({ skuCode: line.skuCode, quantity: acceptedAfter(order, arrivalId, lines, line.skuCode) - line.expectedQuantity }))
    .filter(excess => excess.quantity > 0);
}

export function acceptedInOtherArrivals(order: InboundOrderView, arrivalId: string | null, skuCode: string): number {
  return activeArrivals(order)
    .filter(arrival => arrival.arrivalId !== arrivalId)
    .flatMap(arrival => arrival.lines)
    .filter(line => line.skuCode === skuCode)
    .reduce((total, line) => total + line.acceptedQuantity, 0);
}

function acceptedAfter(
  order: InboundOrderView, arrivalId: string | null, lines: ReadonlyArray<Pick<InspectionLine, 'skuCode' | 'acceptedQuantity'>>, skuCode: string,
): number {
  return acceptedInOtherArrivals(order, arrivalId, skuCode)
    + (lines.find(line => line.skuCode === skuCode)?.acceptedQuantity ?? 0);
}

/** 人員已決定不再收貨時維持原決定；因到齊而自動結束的，數量改變後要重新決定。 */
export function decidedByStaff(order: InboundOrderView): boolean {
  return order.receivingClosed !== null && order.receivingClosed.type !== 'ALL_RECEIVED';
}

/** 使用者所在地的日期（`2026-01-05`），用來預填今天。 */
export function today(): string {
  const now = new Date();
  return [now.getFullYear(), now.getMonth() + 1, now.getDate()].map(part => String(part).padStart(2, '0')).join('-');
}
