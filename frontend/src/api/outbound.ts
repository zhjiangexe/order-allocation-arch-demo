import { request } from './client';

export interface ReleaseQueueEntry {
  shipmentId: string;
  orderId: string;
  /** 貨主給這張訂單的單號。 */
  externalOrderNo: string;
  ownerId: string;
  status: 'CREATED' | 'WAITING_FOR_STOCK' | 'RELEASED';
  /** 目前由哪一個波次放行；還沒放行是 null。 */
  waveId: string | null;
  dispatchBy: string;
  releasePriority: number;
  /** 調到最前面的時間；沒有調過是 null。 */
  expeditedAt: string | null;
  createdAt: string;
  lineCount: number;
  unitCount: number;
  /** 儲位已經決定、可以開始揀。 */
  pickingWorkReady: boolean;
}

export interface ReleaseWaveRequest {
  /** 由畫面產生；同一個 ID 重送不會再放行一次。 */
  waveId: string;
  facilityId: string;
  ownerId?: string;
  dispatchByCutoff?: string;
  shipmentIds: string[];
}

export interface ReleaseWaveResult {
  waveId: string;
  releasedShipmentIds: string[];
  /** 選到但沒有放行：送出前已被別人放行或取消。 */
  skippedShipmentIds: string[];
}

/** `changed` 為 false 表示出貨單本來就是這個狀態，這次沒有改變。 */
export interface ShipmentActionResult {
  shipmentId: string;
  changed: boolean;
}

/** 一座倉庫待放行與已放行、還沒開始揀的出貨單，依處理順序排列。 */
export function listReleaseQueue(facilityId: string, ownerId: string, signal?: AbortSignal): Promise<ReleaseQueueEntry[]> {
  const parameters = new URLSearchParams({ facilityId });
  if (ownerId) parameters.set('ownerId', ownerId);
  return request(`/shipments?${parameters.toString()}`, signal ? { signal } : {});
}

export function releaseWave(wave: ReleaseWaveRequest): Promise<ReleaseWaveResult> {
  return request('/waves', { method: 'POST', body: JSON.stringify(wave) });
}

export function unreleaseShipment(shipmentId: string, reason: string): Promise<ShipmentActionResult> {
  return request(`/shipments/${encodeURIComponent(shipmentId)}/unrelease`, { method: 'POST', body: JSON.stringify({ reason }) });
}

export function expediteShipment(shipmentId: string, reason: string): Promise<ShipmentActionResult> {
  return request(`/shipments/${encodeURIComponent(shipmentId)}/expedite`, { method: 'POST', body: JSON.stringify({ reason }) });
}
