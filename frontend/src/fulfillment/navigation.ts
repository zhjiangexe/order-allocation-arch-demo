export type FulfillmentList = '/orders' | '/allocations';
export interface ListContext {
  page: FulfillmentList;
  filters: { ownerId?: string; facilityId?: string; sku?: string; source?: string; limit?: string };
}
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const isUuid = (value: string | null): value is string => value !== null && uuid.test(value);

export function parseDetail(pathname: string, search: string) {
  const params = new URLSearchParams(search);
  const raw = params.get('orderId');
  const page: FulfillmentList = pathname === '/allocations' ? '/allocations' : '/orders';
  const filters: ListContext['filters'] = {};
  for (const key of ['ownerId', 'facilityId'] as const) {
    const value = params.get(key);
    if (isUuid(value)) filters[key] = value;
  }
  const sku = params.get('sku');
  if (sku?.trim()) filters.sku = sku;
  const source = params.get('source');
  if (source?.trim()) filters.source = source;
  const limit = params.get('limit');
  if (limit && /^\d+$/.test(limit) && Number(limit) >= 1 && Number(limit) <= 200) filters.limit = limit;
  return { orderId: isUuid(raw) ? raw : null, invalidOrderId: raw !== null && !isUuid(raw),
    list: { page, filters } satisfies ListContext };
}

/** 開關抽屜只變更 orderId，保留原列表的全部 query params。 */
export function detailUrl(page: FulfillmentList, search: string, orderId: string | null): string {
  const params = new URLSearchParams(search);
  if (orderId !== null && !isUuid(orderId)) throw new Error('Invalid orderId');
  if (orderId) params.set('orderId', orderId);
  else params.delete('orderId');
  return `${page}${params.size ? `?${params}` : ''}`;
}
