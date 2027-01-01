import { authorizedFetch } from '../auth/session';
import type {
  CreateProductRequest,
  NewSkuRequest,
  ProductDetails,
  ProductRecordView,
  SkuDetails,
  FacilityView,
  OrderFulfillmentView,
  OrderRecordView,
  StockOperationView,
  OrderView,
  OwnerView,
  PlaceOrderCommand,
  ProductView,
  SkuView,
  StockLocationView,
} from './types';

/**
 * 一律使用相對路徑，由 dev server 代理到後端（見 vite.config.ts）。後端 origin 不出現
 * 在原始碼裡，換位址不需要改任何元件。
 */
const BASE_PATH = '/api';

/** 後端回傳的錯誤 body 是純文字訊息；沒有 body 時退回狀態碼，不讓失敗變成無聲。 */
export class ApiError extends Error {
  readonly status: number;

  constructor(status: number, message: string) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
  }
}

export async function request<T>(path: string, init?: RequestInit): Promise<T> {
  const response = await authorizedFetch(`${BASE_PATH}${path}`, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init?.headers },
  });
  if (!response.ok) {
    const body = (await response.text()).trim();
    throw new ApiError(response.status, body === '' ? `HTTP ${response.status}` : body);
  }
  const body = await response.text();
  return (body === '' ? undefined : JSON.parse(body)) as T;
}

export function placeOrder(command: PlaceOrderCommand): Promise<OrderView> {
  return request<OrderView>('/orders', { method: 'POST', body: JSON.stringify(command) });
}

export function listRecentOrders(limit: number, signal?: AbortSignal, ownerId?: string): Promise<OrderView[]> {
  return request<OrderView[]>(`/orders?limit=${limit}${ownerId ? `&ownerId=${encodeURIComponent(ownerId)}` : ''}`, signal ? { signal } : {});
}

/**
 * 主檔查詢，逐層往下：貨主 → 款 → 規格。
 *
 * 款與規格的路徑巢狀在貨主之下，是因為在 3PL 裡編碼由貨主自訂、跨貨主撞號——貨主不是可省
 * 略的篩選條件，而是這些資源存在的前提。
 */
export function listOwners(signal?: AbortSignal): Promise<OwnerView[]> {
  return request<OwnerView[]>('/owners', signal ? { signal } : {});
}

export function listProducts(ownerId: string, signal?: AbortSignal): Promise<ProductView[]> {
  return request<ProductView[]>(`/owners/${encodeURIComponent(ownerId)}/products`, signal ? { signal } : {});
}

export function listFacilities(ownerId: string, signal?: AbortSignal): Promise<FacilityView[]> {
  return request<FacilityView[]>(`/owners/${encodeURIComponent(ownerId)}/facilities`, signal ? { signal } : {});
}

export function listStockLocations(facilityId: string, signal?: AbortSignal): Promise<StockLocationView[]> {
  return request<StockLocationView[]>(
    `/facilities/${encodeURIComponent(facilityId)}/locations`,
    signal ? { signal } : {},
  );
}

export function listSkus(ownerId: string, productCode: string, signal?: AbortSignal): Promise<SkuView[]> {
  return request<SkuView[]>(
    `/owners/${encodeURIComponent(ownerId)}/products/${encodeURIComponent(productCode)}/skus`,
    signal ? { signal } : {},
  );
}

function productPath(ownerId: string, productCode: string) {
  return `/owners/${encodeURIComponent(ownerId)}/products/${encodeURIComponent(productCode)}`;
}

export function createProduct(ownerId: string, product: CreateProductRequest): Promise<ProductView> {
  return request<ProductView>(`/owners/${encodeURIComponent(ownerId)}/products`, {
    method: 'POST',
    body: JSON.stringify(product),
  });
}

export function updateProduct(
  ownerId: string, productCode: string, product: ProductDetails & { reason: string },
): Promise<ProductView> {
  return request<ProductView>(productPath(ownerId, productCode), { method: 'PUT', body: JSON.stringify(product) });
}

export function addSku(ownerId: string, productCode: string, sku: NewSkuRequest): Promise<SkuView> {
  return request<SkuView>(`${productPath(ownerId, productCode)}/skus`, { method: 'POST', body: JSON.stringify(sku) });
}

export function updateSku(
  ownerId: string, productCode: string, skuCode: string, sku: SkuDetails & { reason: string },
): Promise<SkuView> {
  return request<SkuView>(`${productPath(ownerId, productCode)}/skus/${encodeURIComponent(skuCode)}`, {
    method: 'PUT',
    body: JSON.stringify(sku),
  });
}

/** 由新到舊。 */
export function listProductRecords(
  ownerId: string, productCode: string, signal?: AbortSignal,
): Promise<ProductRecordView[]> {
  return request<ProductRecordView[]>(`${productPath(ownerId, productCode)}/records`, signal ? { signal } : {});
}

export function listOrderRecords(orderId: string, signal?: AbortSignal): Promise<OrderRecordView[]> {
  return request<OrderRecordView[]>(`/orders/${encodeURIComponent(orderId)}/records`, signal ? { signal } : {});
}

/** 同一次申請重送時三個欄位都要相同，後端才會當成同一筆。 */
export interface OrderCancellation {
  requestId: string;
  requestedAt: string;
  reason: string;
}

/**
 * 申請取消訂單。成功代表已受理：已經揀的貨處理完，訂單才會變成已取消。
 *
 * 後端用 409 加上 `status` 說明為什麼不能取消，不是一般的錯誤格式，這裡換成人看得懂的原因。
 */
export async function cancelOrder(orderId: string, cancellation: OrderCancellation): Promise<void> {
  try {
    await request(`/orders/${encodeURIComponent(orderId)}/cancellation-requests`,
      { method: 'POST', body: JSON.stringify(cancellation) });
  } catch (error) {
    if (error instanceof ApiError && error.status === 409) {
      if (error.message.includes('"REJECTED"')) throw new ApiError(409, '貨已經交給物流商，不能取消。');
      if (error.message.includes('"CONFLICT"')) throw new ApiError(409, '這張訂單已經有另一筆取消申請，請關閉視窗後查看最新狀態。');
    }
    throw error;
  }
}

/** 僅查詢目前打開的詳情；AbortSignal 不用於建單命令。 */
export async function getOrderFulfillment(orderId: string, signal?: AbortSignal): Promise<OrderFulfillmentView> {
  const view = await request<Omit<OrderFulfillmentView, 'orchestrationMode'> & { orchestrationMode?: string }>(
    `/demo/orders/${encodeURIComponent(orderId)}/fulfillment`, signal ? { signal } : {},
  );
  const orchestrationMode = view.orchestrationMode
    ?? (view.workflowQueryStatus === 'NOT_APPLICABLE' ? 'events'
      : ['AVAILABLE', 'NOT_FOUND', 'UNAVAILABLE'].includes(view.workflowQueryStatus) ? 'temporal' : 'unknown');
  return { ...view, orchestrationMode };
}

/** 後端目前僅提供 CONFIRMED 佇列，非全量作業搜尋。 */
export function listConfirmedStockOperations(limit = 100, signal?: AbortSignal, ownerId?: string): Promise<StockOperationView[]> {
  return request(`/stock-operations?state=CONFIRMED&limit=${limit}${ownerId ? `&ownerId=${encodeURIComponent(ownerId)}` : ''}`, signal ? { signal } : {});
}
