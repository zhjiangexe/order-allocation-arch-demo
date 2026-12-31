import { request } from './client';

export interface ReleaseQueueEntry {
  shipmentId: string;
  orderId: string;
  /** 貨主給這張訂單的單號。 */
  externalOrderNo: string;
  ownerId: string;
  /** `CARRIER`、`OWN_FLEET` 或 `OWNER_PICKUP`。 */
  deliveryMethod: string;
  /** 交給物流商時是哪一家；其他方式是 null。 */
  carrierId: string | null;
  status: 'CREATED' | 'WAITING_FOR_STOCK' | 'RELEASED' | 'PICKING';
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
  /** 儲位還沒決定時是 null。 */
  pickingWorkId: string | null;
  /** 現在由誰揀；還沒有人開始、由系統模擬或沒有登入功能的部署是 null。 */
  pickerId: string | null;
  pickingStartedAt: string | null;
  pickTaskCount: number;
  confirmedPickTaskCount: number;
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

/** 一座倉庫待放行、已放行與揀貨中的出貨單，依處理順序排列。 */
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

export interface PickTask {
  pickTaskId: string;
  skuCode: string;
  sourceLocationId: string;
  requestedQuantity: number;
  /** 要拿的效期；沒有效期的商品是 null。 */
  expiryDate: string | null;
  /** 這個儲位同一個商品還有別的效期，拿的時候要確認效期。 */
  mixedExpiry: boolean;
  pickedQuantity: number;
  status: 'PENDING' | 'PICKED' | 'SHORT_PICKED' | 'CANCELLED';
  confirmedAt: string | null;
  pickedBy: string | null;
  /** 掃不了改用手動確認的原因；有掃描時是 null。 */
  unscannableReason: string | null;
}

/** 一張出貨單的揀貨工作：一個人從頭揀到完。 */
export interface PickingWork {
  pickingWorkId: string;
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  ownerId: string;
  facilityId: string;
  dispatchBy: string;
  status: 'OPEN' | 'IN_PROGRESS' | 'EXCEPTION' | 'COMPLETED' | 'CANCELLED';
  pickerId: string | null;
  startedAt: string | null;
  /** 訂單已申請取消或已取消，不能再揀。 */
  stoppedByCancellation: boolean;
  pickTasks: PickTask[];
}

export interface PickConfirmation {
  scannedLocationId?: string;
  scannedSkuCode?: string;
  quantity: number;
  expiryConfirmed?: boolean;
  confirmedExpiryDate?: string;
  unscannableReason?: string;
}

export interface PickingWorkActionResult {
  pickingWorkId: string;
  changed: boolean;
}

/** 手上還沒揀完的那一張；沒有時是 null。 */
export async function getCurrentPickingWork(facilityId: string, signal?: AbortSignal): Promise<PickingWork | null> {
  const current = await request<{ work: PickingWork | null }>(
    `/picking-works/current?${new URLSearchParams({ facilityId }).toString()}`, signal ? { signal } : {});
  return current.work;
}

/** 手上有還沒揀完的就回那一張，否則領排最前面的一張；沒有可以揀的單時是 null。 */
export async function startPicking(facilityId: string): Promise<PickingWork | null> {
  const started = await request<{ work: PickingWork | null }>(
    '/picking-works/start', { method: 'POST', body: JSON.stringify({ facilityId }) });
  return started.work;
}

/** 同一筆重送不會再確認一次。 */
export function confirmPick(pickTaskId: string, confirmation: PickConfirmation): Promise<PickingWork> {
  return request(`/pick-tasks/${encodeURIComponent(pickTaskId)}/confirm`, { method: 'POST', body: JSON.stringify(confirmation) });
}

export function takeOverPickingWork(pickingWorkId: string, reason: string): Promise<PickingWorkActionResult> {
  return request(`/picking-works/${encodeURIComponent(pickingWorkId)}/takeover`, { method: 'POST', body: JSON.stringify({ reason }) });
}
