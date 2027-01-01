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
  status: 'CREATED' | 'WAITING_FOR_STOCK' | 'RELEASED' | 'PICKING' | 'PICKED' | 'PACKING' | 'PACKED' | 'STAGED';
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
  /** 揀貨時缺、還沒有著落的件數；沒有缺貨是 0。 */
  shortUnitCount: number;
  /** 缺貨停下來了，不在任何人手上。 */
  waitingForStock: boolean;
  /** 缺貨停下來時，已揀的貨放在哪裡；沒有是 null。 */
  holdingPlace: string | null;
  /** 已經建好、還在的箱子數量。 */
  cartonCount: number;
  /** 排在哪班車；還沒排是 null。 */
  loadId: string | null;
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

/** 貨已經揀好、但現在出貨不夠新鮮的出貨單；`requiredExpiryDate` 是今天出貨的話效期至少要到哪一天。 */
export interface ShortDatedShipment {
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  facilityId: string;
  status: string;
  dispatchBy: string;
  goods: ShortDatedGoods[];
}

export interface ShortDatedGoods {
  skuCode: string;
  quantity: number;
  expiryDate: string;
  requiredExpiryDate: string;
}

/** 在等這個貨主決定要不要照出的出貨單，出貨期限早的排前面。 */
export function listShortDatedShipments(ownerId: string, signal?: AbortSignal): Promise<ShortDatedShipment[]> {
  return request(`/short-dated-shipments?${new URLSearchParams({ ownerId }).toString()}`, signal ? { signal } : {});
}

/** 只同意畫面上列出的那幾批；`changed` 為 false 表示已經沒有要決定的。 */
export function acceptShortDatedGoods(shipment: ShortDatedShipment, reason: string): Promise<ShipmentActionResult> {
  const batches = shipment.goods.map(({ skuCode, expiryDate }) => ({ skuCode, expiryDate }));
  return request(`/shipments/${encodeURIComponent(shipment.shipmentId)}/short-dated-acceptances`,
    { method: 'POST', body: JSON.stringify({ batches, reason }) });
}

/** 一座倉庫從待放行到包裝中，以及包好還沒排進班車的出貨單，依處理順序排列。 */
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
  /** 拿到的比要拿的少時，是找不到還是壞了；沒有缺是 null。 */
  shortageReason: PickShortageReason | null;
  /** 缺的數量：FINDING 正在找別格的貨；REASSIGNED 已改從別格拿；WAITING_FOR_STOCK 等補貨。 */
  shortageStatus: 'FINDING' | 'REASSIGNED' | 'WAITING_FOR_STOCK' | null;
}

export type PickShortageReason = 'NOT_FOUND' | 'DAMAGED';

/** 一張出貨單的揀貨工作：一個人從頭揀到完。 */
export interface PickingWork {
  pickingWorkId: string;
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  ownerId: string;
  facilityId: string;
  dispatchBy: string;
  status: 'OPEN' | 'IN_PROGRESS' | 'PAUSED' | 'COMPLETED' | 'CANCELLED';
  pickerId: string | null;
  startedAt: string | null;
  /** 缺貨停下來過的單，先前已揀的貨放在哪裡；其他是 null。 */
  holdingPlace: string | null;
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
  /** 拿到的比要拿的少時才填。 */
  shortageReason?: PickShortageReason;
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

/** 只剩缺的貨時停下來等補貨；已揀的貨要說放在哪裡。 */
export function pausePicking(pickingWorkId: string, holdingPlace: string): Promise<PickingWorkActionResult> {
  return request(`/picking-works/${encodeURIComponent(pickingWorkId)}/pause`, {
    method: 'POST', body: JSON.stringify(holdingPlace === '' ? {} : { holdingPlace }) });
}

export function takeOverPickingWork(pickingWorkId: string, reason: string): Promise<PickingWorkActionResult> {
  return request(`/picking-works/${encodeURIComponent(pickingWorkId)}/takeover`, { method: 'POST', body: JSON.stringify({ reason }) });
}

export interface Carton {
  cartonId: string;
  cartonNo: string;
  status: 'PACKED' | 'REMOVED' | 'CANCELLED';
  /** 第幾箱，只算還在的箱子；已移除或已取消的是 null。 */
  sequenceNo: number | null;
  /** 這張出貨單還在的箱子共幾箱。 */
  cartonCount: number;
  trackingNo: string | null;
  weightGrams: number | null;
  packedAt: string;
  /** 由系統模擬時是 null。 */
  packedBy: string | null;
  lines: Array<{ skuCode: string; quantity: number }>;
}

/** 還不能完成包裝的原因；用到哪些欄位看 `type`。 */
export interface PackingProblem {
  type: 'QUANTITY_MISMATCH' | 'WEIGHT_MISSING' | 'TRACKING_NO_SHARED';
  skuCode: string | null;
  pickedQuantity: number | null;
  packedQuantity: number | null;
  cartonNo: string | null;
  trackingNo: string | null;
}

/** 一張出貨單的包裝：要裝的貨、已經建好的箱子，以及還不能完成的原因。 */
export interface Packing {
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  ownerId: string;
  facilityId: string;
  dispatchBy: string;
  deliveryMethod: string;
  carrierId: string | null;
  shipToZone: string;
  shipToAddress: string;
  shipmentStatus: string;
  /** 訂單已申請取消或已取消，不能再包。 */
  stoppedByCancellation: boolean;
  status: 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';
  startedAt: string | null;
  startedBy: string | null;
  completedAt: string | null;
  completedBy: string | null;
  /** 這家物流商要求每一箱都填重量。 */
  weightRequired: boolean;
  /** 這家物流商允許同一張出貨單的多個箱子共用一個物流單號。 */
  sharedTrackingNoAllowed: boolean;
  lines: Array<{ skuCode: string; pickedQuantity: number; packedQuantity: number }>;
  /** 含已移除與已取消的箱子，依箱號排序。 */
  cartons: Carton[];
  problems: PackingProblem[];
}

export interface PackCartonsRequest {
  /** 由畫面產生；同一個 ID 重送不會再建一次。 */
  requestId: string;
  /** 內容相同的箱子一次建幾箱。 */
  cartonCount: number;
  /** 每一箱裝的內容。 */
  lines: Array<{ skuCode: string; quantity: number }>;
  trackingNo?: string;
  weightGrams?: number;
}

export interface CartonRecord {
  type: 'PACKED' | 'SHIPPING_DETAILS_CHANGED' | 'STAGED' | 'LOADED' | 'UNLOADED' | 'REMOVED' | 'CANCELLED';
  at: string;
  trackingNoBefore: string | null;
  weightGramsBefore: number | null;
  trackingNo: string | null;
  weightGrams: number | null;
  /** 放到門口之前在哪個門口；第一次放是 null。 */
  dockDoorCodeBefore: string | null;
  /** 這件事之後在哪個門口；還沒集貨是 null。 */
  dockDoorCode: string | null;
  /** 由系統處理時是 null。 */
  userId: string | null;
  reason: string | null;
}

const packingPath = (shipmentId: string) => `/shipments/${encodeURIComponent(shipmentId)}/packing`;

export function getPacking(shipmentId: string, signal?: AbortSignal): Promise<Packing> {
  return request(packingPath(shipmentId), signal ? { signal } : {});
}

/** 已經開始的再按一次不會有變化。 */
export function startPacking(shipmentId: string): Promise<Packing> {
  return request(`${packingPath(shipmentId)}/start`, { method: 'POST' });
}

export function packCartons(shipmentId: string, cartons: PackCartonsRequest): Promise<Packing> {
  return request(`${packingPath(shipmentId)}/cartons`, { method: 'POST', body: JSON.stringify(cartons) });
}

/** 兩個欄位都要送：沒有的送 null，表示清掉。 */
export function changeCartonShippingDetails(
  shipmentId: string, cartonId: string, details: { trackingNo: string | null; weightGrams: number | null },
): Promise<Packing> {
  return request(`${packingPath(shipmentId)}/cartons/${encodeURIComponent(cartonId)}/shipping-details`,
    { method: 'PUT', body: JSON.stringify(details) });
}

export function removeCartons(shipmentId: string, cartonIds: string[], reason: string): Promise<Packing> {
  return request(`${packingPath(shipmentId)}/carton-removals`, { method: 'POST', body: JSON.stringify({ cartonIds, reason }) });
}

export function completePacking(shipmentId: string): Promise<Packing> {
  return request(`${packingPath(shipmentId)}/complete`, { method: 'POST' });
}

export function listCartonRecords(cartonId: string, signal?: AbortSignal): Promise<CartonRecord[]> {
  return request(`/cartons/${encodeURIComponent(cartonId)}/records`, signal ? { signal } : {});
}

/** 班車上的一張出貨單。 */
export interface LoadShipment {
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  ownerId: string;
  status: string;
  /** 還沒包、還沒到門口、已到門口、已上車，或已取消但是門口或車上還有箱子。 */
  progress: 'NOT_PACKED' | 'NOT_AT_DOOR' | 'AT_DOOR' | 'LOADED' | 'CANCELLED';
  dispatchBy: string;
  /** 這張單要不要集貨；放行時才決定，還沒放行是 null。 */
  stagingRequired: boolean | null;
  cartonCount: number;
  /** 幾箱在這班車現在的門口，還沒上車。 */
  cartonsAtDoor: number;
  /** 幾箱在車上；取消的單也算，因為要搬下來。 */
  cartonsLoaded: number;
  /** 還沒上車的箱子目前放在哪些門口，包含換門前的舊門口。 */
  occupiedDockDoorCodes: string[];
}

/** 一班車：由誰載、停在哪個門口、預計幾點離開，以及載走哪些出貨單。 */
export interface OutboundLoad {
  loadId: string;
  deliveryMethod: string;
  carrierId: string | null;
  dockDoorId: string;
  dockDoorCode: string;
  plannedDepartureAt: string;
  openedAt: string;
  openedBy: string | null;
  /** 停止加箱後不能再掃箱上車，可以列印交接清單。交接或取消的班車不會列出。 */
  status: 'OPEN' | 'LOADING_CLOSED';
  loadingClosedAt: string | null;
  shipments: LoadShipment[];
}

export interface OpenLoadRequest {
  /** 由畫面產生；同一個 ID 重送不會再開一班車。 */
  loadId: string;
  deliveryMethod: string;
  carrierId?: string;
  dockDoorId: string;
  plannedDepartureAt: string;
}

export interface LoadActionResult {
  loadId: string;
  changed: boolean;
}

export interface AddShipmentsResult {
  addedShipmentIds: string[];
  /** 選到但沒有加入：送出前已經排到別班車、取消或交運。 */
  skippedShipmentIds: string[];
}

export interface LoadRecord {
  type: 'OPENED' | 'CHANGED' | 'SHIPMENT_ADDED' | 'SHIPMENT_REMOVED' | 'LOADING_CLOSED' | 'HANDED_OVER' | 'CANCELLED';
  at: string;
  dockDoorCodeBefore: string | null;
  plannedDepartureAtBefore: string | null;
  dockDoorCode: string;
  plannedDepartureAt: string;
  externalOrderNo: string | null;
  /** 簽收的司機或取貨人；只有確認交接的紀錄可能有。 */
  receiverName: string | null;
  userId: string | null;
  reason: string | null;
}

/** 掃到的箱子要放到哪個門口，以及整張單到了幾箱。 */
export interface CartonStaging {
  cartonNo: string;
  sequenceNo: number;
  cartonCount: number;
  shipmentId: string;
  externalOrderNo: string;
  ownerId: string;
  loadId: string;
  deliveryMethod: string;
  carrierId: string | null;
  plannedDepartureAt: string;
  /** 這班車的門口，箱子要放到這裡。 */
  dockDoorId: string;
  /** 箱子目前在哪個門口；還沒集貨是 null。 */
  currentDockDoorId: string | null;
  cartonsAtDoor: number;
  allAtDoor: boolean;
}

const loadsPath = (facilityId: string) => `/facilities/${encodeURIComponent(facilityId)}/outbound-loads`;
const loadPath = (facilityId: string, loadId: string) => `${loadsPath(facilityId)}/${encodeURIComponent(loadId)}`;
const stagingPath = (facilityId: string, cartonNo: string) =>
  `/facilities/${encodeURIComponent(facilityId)}/cartons/${encodeURIComponent(cartonNo)}/staging`;

/** 依預計離開時間排序。 */
export function listLoads(facilityId: string, signal?: AbortSignal): Promise<OutboundLoad[]> {
  return request(loadsPath(facilityId), signal ? { signal } : {});
}

export function openLoad(facilityId: string, load: OpenLoadRequest): Promise<LoadActionResult> {
  return request(loadsPath(facilityId), { method: 'POST', body: JSON.stringify(load) });
}

export function changeLoad(
  facilityId: string, loadId: string, change: { dockDoorId: string; plannedDepartureAt: string; reason: string },
): Promise<LoadActionResult> {
  return request(loadPath(facilityId, loadId), { method: 'PUT', body: JSON.stringify(change) });
}

export function addShipmentsToLoad(facilityId: string, loadId: string, shipmentIds: string[]): Promise<AddShipmentsResult> {
  return request(`${loadPath(facilityId, loadId)}/shipments`, { method: 'POST', body: JSON.stringify({ shipmentIds }) });
}

export function removeShipmentFromLoad(facilityId: string, loadId: string, shipmentId: string, reason: string): Promise<LoadActionResult> {
  return request(`${loadPath(facilityId, loadId)}/shipment-removals`, { method: 'POST', body: JSON.stringify({ shipmentId, reason }) });
}

export function listLoadRecords(facilityId: string, loadId: string, signal?: AbortSignal): Promise<LoadRecord[]> {
  return request(`${loadPath(facilityId, loadId)}/records`, signal ? { signal } : {});
}

/** 掃到箱號時查這一箱要放到哪個門口；不能集貨的箱子會說明原因。 */
export function getCartonStaging(facilityId: string, cartonNo: string): Promise<CartonStaging> {
  return request(stagingPath(facilityId, cartonNo));
}

export function stageCarton(facilityId: string, cartonNo: string, scannedDockDoorId: string): Promise<CartonStaging> {
  return request(stagingPath(facilityId, cartonNo), { method: 'POST', body: JSON.stringify({ scannedDockDoorId }) });
}

/** 一張單不能上車或交接的原因。 */
export interface LoadingProblem {
  type: 'CANCELLED' | 'NOT_PACKED' | 'QUANTITY_MISMATCH' | 'EXPIRED' | 'SHORT_DATED' | 'TRACKING_NO_DUPLICATED' | 'CARTONS_NOT_AT_DOOR' | 'CARTONS_NOT_LOADED';
  skuCode: string | null;
  /** 應該有幾件或幾箱；只有數量與箱數的問題有值。 */
  expected: number | null;
  actual: number | null;
  expiryDate: string | null;
  /** 今天出貨的話，效期至少要到哪一天；只有不夠新鮮的問題有值。 */
  requiredExpiryDate: string | null;
  trackingNo: string | null;
}

export interface LoadedCarton {
  cartonNo: string;
  /** 這一箱在車上；false 代表這張單有問題，不能搬上車。 */
  loaded: boolean;
  shipmentId: string;
  externalOrderNo: string;
  sequenceNo: number;
  cartonCount: number;
  cartonsLoaded: number;
  problems: LoadingProblem[];
}

export interface BlockedShipment {
  shipmentId: string;
  externalOrderNo: string;
  problems: LoadingProblem[];
}

/** 停止加箱或確認交接的結果；有問題時沒有完成，列出每張有問題的單。 */
export interface LoadDepartureResult {
  completed: boolean;
  shipments: BlockedShipment[];
}

export interface HandoverManifest {
  loadId: string;
  facilityId: string;
  deliveryMethod: string;
  carrierId: string | null;
  dockDoorCode: string;
  plannedDepartureAt: string;
  loadingClosedAt: string;
  handedOverAt: string | null;
  receiverName: string | null;
  cartonCount: number;
  shipments: Array<{
    shipmentId: string;
    externalOrderNo: string;
    ownerId: string;
    shipToZone: string;
    shipToAddress: string;
    cartons: Array<{ cartonNo: string; trackingNo: string | null; weightGrams: number | null }>;
  }>;
}

export function loadCarton(facilityId: string, loadId: string, cartonNo: string): Promise<LoadedCarton> {
  return request(`${loadPath(facilityId, loadId)}/loaded-cartons`, { method: 'POST', body: JSON.stringify({ cartonNo }) });
}

export function closeLoading(facilityId: string, loadId: string): Promise<LoadDepartureResult> {
  return request(`${loadPath(facilityId, loadId)}/close`, { method: 'POST' });
}

/** 停止加箱之後才有；交接完還可以再印。 */
export function getHandoverManifest(facilityId: string, loadId: string, signal?: AbortSignal): Promise<HandoverManifest> {
  return request(`${loadPath(facilityId, loadId)}/handover-manifest`, signal ? { signal } : {});
}

export function handOverLoad(facilityId: string, loadId: string, receiverName: string | null): Promise<LoadDepartureResult> {
  return request(`${loadPath(facilityId, loadId)}/handover`, { method: 'POST', body: JSON.stringify({ receiverName }) });
}

export function cancelLoad(facilityId: string, loadId: string, reason: string): Promise<LoadActionResult> {
  return request(`${loadPath(facilityId, loadId)}/cancellation`, { method: 'POST', body: JSON.stringify({ reason }) });
}

export interface PutbackLine {
  pickTaskId: string;
  skuCode: string;
  sourceLocationId: string;
  expiryDate: string | null;
  pickedQuantity: number;
  /** 還沒回報找到貨時是 null。 */
  foundQuantity: number | null;
  putBackQuantity: number;
  /** 放不回儲位的數量，已列入複查。 */
  unreturnedQuantity: number;
  /** 系統模擬揀的是 null。 */
  pickedBy: string | null;
  pickedAt: string;
}

/** 一張取消的訂單已經被拿走的貨。 */
export interface PutbackWork {
  putbackWorkId: string;
  shipmentId: string;
  orderId: string;
  externalOrderNo: string;
  ownerId: string;
  facilityId: string;
  /** FINDING：還沒找到貨；PUTTING_BACK：等人放回儲位；COMPLETED：處理完。 */
  status: 'FINDING' | 'PUTTING_BACK' | 'COMPLETED';
  cancellationRequestedAt: string;
  cancellationReason: string;
  /** 缺貨停下來過的單，當時已揀的貨放在哪裡；其他是 null。 */
  holdingPlace: string | null;
  lines: PutbackLine[];
  /** 已經裝箱的貨在哪些箱子裡；只有還沒找到貨時才有。 */
  cartons: Array<{ cartonNo: string; dockDoorCode: string | null; loaded: boolean }>;
}

export function listPutbackWorks(facilityId: string, signal?: AbortSignal): Promise<PutbackWork[]> {
  return request(`/facilities/${encodeURIComponent(facilityId)}/putback-works`, signal ? { signal } : {});
}

/** 一次說完整張單每一筆各找到幾件；比揀走的少時要寫原因。 */
export function confirmGoodsFound(
  putbackWorkId: string, lines: Array<{ pickTaskId: string; quantity: number; reason?: string }>,
): Promise<PutbackWork> {
  return request(`/putback-works/${encodeURIComponent(putbackWorkId)}/found`, { method: 'POST', body: JSON.stringify({ lines }) });
}

/** putbackId 由畫面產生，重送時用同一個，不會重複計數。 */
export function putBackGoods(putbackWorkId: string, putback: {
  putbackId: string; pickTaskId: string; locationId: string; scannedSkuCode?: string; quantity: number; unscannableReason?: string;
}): Promise<PutbackWork> {
  return request(`/putback-works/${encodeURIComponent(putbackWorkId)}/putbacks`, { method: 'POST', body: JSON.stringify(putback) });
}

export function reportUnreturnedGoods(
  putbackWorkId: string, report: { reportId: string; pickTaskId: string; quantity: number; reason: string },
): Promise<PutbackWork> {
  return request(`/putback-works/${encodeURIComponent(putbackWorkId)}/unreturned-goods`, { method: 'POST', body: JSON.stringify(report) });
}
