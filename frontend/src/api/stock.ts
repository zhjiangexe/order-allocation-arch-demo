import { request } from './client';
import type { CommittableStockView, StockQuantView, StockRecordView } from './types';

/** 某貨主在一個倉庫所有儲位的批，依 SKU 分組。什麼都沒放時是空清單。 */
export function getStockInFacility(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<StockQuantView> {
  return request(`/stock-quants?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 只列出有庫存或有訂單保留的商品。 */
export function listCommittableStock(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<CommittableStockView[]> {
  return request(`/committable-stock?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 由新到舊。 */
export function listStockRecords(ownerId: string, facilityId: string, signal?: AbortSignal): Promise<StockRecordView[]> {
  return request(`/stock-records?${new URLSearchParams({ ownerId, facilityId }).toString()}`, signal ? { signal } : {});
}

/** 相同 `correctionId` 重送只會更正一次。 */
export type StockCorrection = { correctionId: string; reason: string } & (
  /** `expectedOnHandQuantity` 是點數時畫面上的數量；期間變動過就不更正。 */
  | { type: 'quantity'; expectedOnHandQuantity: number; actualOnHandQuantity: number }
  | { type: 'location'; quantity: number; actualLocationId: string }
  | { type: 'expiry'; quantity: number; actualExpiryDate: string }
);

export function correctStock(stockQuantId: string, { type, ...body }: StockCorrection): Promise<StockRecordView> {
  return request(`/stock-quants/${encodeURIComponent(stockQuantId)}/${type}-correction`, { method: 'POST', body: JSON.stringify(body) });
}
