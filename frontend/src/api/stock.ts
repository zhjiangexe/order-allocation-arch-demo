import { request } from './client';
import type { CommittableStockView, StockCount, StockQuantView, StockRecordView, StockRecount } from './types';

/** 某貨主在一個倉庫所有儲位的批，依 SKU 分組。什麼都沒放時是空清單。 */
export function getStockInFacility(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<StockQuantView> {
  return request(`/stock-quants?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 只列出有庫存或有訂單保留的商品。 */
export function listCommittableStock(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<CommittableStockView[]> {
  return request(`/committable-stock?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 已經低於、或 7 天內會低於商品設定的一批貨；`remainingDays` 是負數就是已經過期。 */
export interface ShortDatedStock {
  stockQuantId: string;
  facilityId: string;
  locationId: string;
  sku: string;
  expiryDate: string;
  remainingDays: number;
  minRemainingDays: number;
  onHandQuantity: number;
  reservedQuantity: number;
}

/** 一個貨主在全部倉庫裡快到期的貨，先到期的排前面。 */
export function listShortDatedStock(ownerId: string, signal?: AbortSignal): Promise<ShortDatedStock[]> {
  return request(`/short-dated-stock?${new URLSearchParams({ ownerId }).toString()}`, signal ? { signal } : {});
}

/** 由新到舊。 */
export function listStockRecords(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<StockRecordView[]> {
  return request(`/stock-records?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 相同 `correctionId` 重送只會更正一次。 */
export type StockCorrection = { correctionId: string; reason: string } & (
  | { type: 'location'; quantity: number; actualLocationId: string }
  | { type: 'expiry'; quantity: number; actualExpiryDate: string }
);

export function correctStock(stockQuantId: string, { type, ...body }: StockCorrection): Promise<StockRecordView> {
  return request(`/stock-quants/${encodeURIComponent(stockQuantId)}/${type}-correction`, { method: 'POST', body: JSON.stringify(body) });
}

/** 數量不對時不直接改：那一格先停用，等人重新數過。相同 `requestId` 重送只記一次。 */
export function requestRecount(stockQuantId: string, requested: { requestId: string; reason: string }): Promise<void> {
  return request(`/stock-quants/${encodeURIComponent(stockQuantId)}/recount-requests`, { method: 'POST', body: JSON.stringify(requested) });
}

/** 還沒複查完的全部，接著是最近完成的。 */
export function listRecounts(facilityId: string, signal?: AbortSignal): Promise<StockRecount[]> {
  return request(`/recounts?${new URLSearchParams({ facilityId }).toString()}`, signal ? { signal } : {});
}

/** `shelfVersion` 是開始數之前拿到的；期間有人動過這一格就要重數。相同 `countId` 重送只更正一次。 */
export interface CountedStock {
  countId: string;
  shelfVersion: string;
  lines: Array<{ expiryDate: string | null; goodQuantity: number; damagedQuantity: number }>;
  note: string | null;
}

export function countStock(recountId: string, counted: CountedStock): Promise<StockCount> {
  return request(`/recounts/${encodeURIComponent(recountId)}/counts`, { method: 'POST', body: JSON.stringify(counted) });
}

export function confirmCount({ recountId, countId }: StockCount): Promise<StockCount> {
  return request(`/recounts/${encodeURIComponent(recountId)}/counts/${encodeURIComponent(countId)}/confirmation`, { method: 'POST' });
}

export function rejectCount({ recountId, countId }: StockCount, reason: string): Promise<StockCount> {
  return request(`/recounts/${encodeURIComponent(recountId)}/counts/${encodeURIComponent(countId)}/rejection`,
    { method: 'POST', body: JSON.stringify({ reason }) });
}
