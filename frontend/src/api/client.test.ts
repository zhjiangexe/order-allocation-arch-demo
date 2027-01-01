import { afterEach, expect, it, vi } from 'vitest';
import { ApiError, getOrderFulfillment, listRecentOrders, listConfirmedStockOperations } from './client';
import { requestRecount } from './stock';
import samples from '../test/fixtures/fulfillment.json';

afterEach(() => vi.unstubAllGlobals());
it('reads the additive fulfillment contract and passes AbortSignal', async () => {
  const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify(samples.temporal)));
  vi.stubGlobal('fetch', fetch);
  const controller = new AbortController();
  const result = await getOrderFulfillment('id/a', controller.signal);
  expect(fetch).toHaveBeenCalledWith('/api/demo/orders/id%2Fa/fulfillment',
    expect.objectContaining({ signal: controller.signal }));
  expect(result.temporalWorkflow?.updatedAt).toBe(samples.temporal.temporalWorkflow.updatedAt);
  expect(result.workflowQueryStatus).toBe('AVAILABLE');
});
it('derives the events mode from the current backend fulfillment response', async () => {
  const { orchestrationMode: _omitted, ...backendResponse } = samples.events;
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify(backendResponse))));
  const result = await getOrderFulfillment(backendResponse.order.orderId);
  expect(result.orchestrationMode).toBe('events');
});
it('reads only the supported CONFIRMED queue', async () => {
  const fetch = vi.fn().mockResolvedValue(new Response(JSON.stringify([samples.events.stockOperation])));
  vi.stubGlobal('fetch', fetch);
  const controller = new AbortController();
  expect(await listConfirmedStockOperations(200, controller.signal)).toHaveLength(1);
  expect(fetch).toHaveBeenCalledWith('/api/stock-operations?state=CONFIRMED&limit=200',
    expect.objectContaining({ signal: controller.signal }));
});
it('preserves HTTP errors', async () => {
  vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('Order not found', { status: 404 })));
  await expect(getOrderFulfillment('missing')).rejects.toEqual(new ApiError(404, 'Order not found'));
});

it('passes owner filters to both bounded list APIs', async () => {
  const fetch = vi.fn().mockImplementation(async () => new Response('[]'));
  vi.stubGlobal('fetch', fetch);
  const ownerId = samples.events.order.ownerId;
  await listRecentOrders(20, undefined, ownerId);
  await listConfirmedStockOperations(200, undefined, ownerId);
  expect(fetch).toHaveBeenCalledWith(`/api/orders?limit=20&ownerId=${ownerId}`, expect.any(Object));
  expect(fetch).toHaveBeenCalledWith(`/api/stock-operations?state=CONFIRMED&limit=200&ownerId=${ownerId}`, expect.any(Object));
});

it('treats a success without a body as done', async () => {
  vi.stubGlobal('fetch', vi.fn().mockImplementation(async () => new Response(null, { status: 200 })));
  await expect(requestRecount('quant-1', { requestId: 'request-1', reason: '少了 1 件' })).resolves.toBeUndefined();
});
