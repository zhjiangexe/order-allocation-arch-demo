import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter, useLocation, Route, Routes } from 'react-router';
import { beforeEach, afterEach, expect, it, vi } from 'vitest';
import { Catalog } from '../api/catalog';
import * as client from '../api/client';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import samples from '../test/fixtures/fulfillment.json';
import { FulfillmentDetails, FulfillmentDrawerRoute } from './FulfillmentDrawer';

const catalog = new Catalog([]);
beforeEach(() => {
  Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value: function (this: HTMLDialogElement) {
    this.setAttribute('open', '');
    this.querySelector<HTMLButtonElement>('button')?.focus();
  } });
  Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value: function (this: HTMLDialogElement) { this.removeAttribute('open'); } });
  vi.spyOn(client, 'listOrderRecords').mockResolvedValue([]);
});
afterEach(() => vi.restoreAllMocks());

it.each(['events', 'temporal'] as const)('renders %s evidence without polling', mode => {
  render(<MemoryRouter><FulfillmentDetails data={samples[mode]} catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(screen.getByText(mode === 'events' ? '事件驅動' : 'Temporal')).toBeVisible();
  expect(screen.getByText('庫存作業與分配批次')).toBeVisible();
  expect(screen.getByText(samples[mode].stockOperation.moves[0]!.batches[0]!.stockQuantId)).toBeVisible();
  expect(screen.getByText('訂單履約所屬出貨作業')).toBeVisible();
  if (mode === 'temporal') {
    expect(screen.getByText('履約完成')).not.toBeVisible();
    fireEvent.click(screen.getByText('流程協調技術資訊'));
    expect(screen.getByText('履約完成')).toBeVisible();
  }
  else expect(screen.queryByText('Temporal 工作流程')).not.toBeInTheDocument();
});
it('lists the cartons of a packed shipment', () => {
  render(<MemoryRouter><FulfillmentDetails data={samples.events} catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(screen.getByText(/^班車：/)).toHaveTextContent(/離開，門口 DOOR-1，.* 已交接給 王司機/);
  const cartons = screen.getByRole('table', { name: '這張出貨單的箱子' });
  expect(within(cartons).getByText('CTN0000000001').closest('tr')).toHaveTextContent('E2E-EVT-HAPPY 3 件未填1 公斤已裝箱');
});
it('shows who picked each line once it is confirmed', () => {
  const shipment = samples.events.shipments[0]!;
  const task = shipment.pickTasks[0]!;
  const pending = { ...task, pickTaskId: 'pending', status: 'PENDING', confirmedAt: null, pickedQuantity: 0 };
  render(<MemoryRouter><FulfillmentDetails catalog={catalog}
    data={{ ...samples.events, shipments: [{ ...shipment, pickTasks: [task, pending] }] }} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  const rows = within(screen.getByRole('table', { name: '這張出貨單的揀貨' })).getAllByRole('row');
  expect(rows).toHaveLength(2);
  expect(rows[1]).toHaveTextContent(`${task.skuCode}${task.pickedQuantity} 件系統`);
});
it('renders empty allocation and NOT_FOUND without calling it Events', () => {
  render(<MemoryRouter><FulfillmentDetails data={{ ...samples.temporal, stockOperation: null,
    shipments: [], temporalWorkflow: null, workflowQueryStatus: 'NOT_FOUND' }} catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(screen.getByText('尚無庫存作業或分配資料。')).toBeVisible();
  expect(screen.getByText('尚未建立出貨作業。')).toBeVisible();
  fireEvent.click(screen.getByText('流程協調技術資訊'));
  expect(screen.getByText(/查無工作流程，可能尚未建立/)).toBeVisible();
  expect(screen.queryByRole('link', { name: '建立入庫單補貨' })).not.toBeInTheDocument();
});
it('lists the order records under the details and reads them again on refresh', async () => {
  vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(samples.events);
  const records = vi.spyOn(client, 'listOrderRecords').mockResolvedValue([
    { source: 'ORDER', type: 'PLACED', at: '2026-09-20T10:00:00Z', userId: null, reason: null, lines: [] },
  ]);
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.events.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(await screen.findByRole('heading', { name: '操作紀錄' })).toBeVisible();
  expect(await screen.findByText('建立訂單')).toBeVisible();
  expect(records).toHaveBeenCalledWith(samples.events.order.orderId, expect.any(AbortSignal));
  const calls = records.mock.calls.length;
  fireEvent.click(screen.getByRole('button', { name: '重新查詢履約' }));
  await waitFor(() => expect(records.mock.calls.length).toBeGreaterThan(calls));
  expect(screen.getByText('建立訂單')).toBeVisible();
});
function openOrder(view: typeof samples.events) {
  const get = vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(view);
  render(<MemoryRouter initialEntries={[`/orders?orderId=${view.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  return get;
}
const packed = () => ({ ...samples.events, order: { ...samples.events.order, status: 'ALLOCATED' },
  shipments: samples.events.shipments.map(shipment => ({ ...shipment, status: 'PACKED' })) });
it('requests the cancellation with a reason and resends the same request after a failure', async () => {
  const cancel = vi.spyOn(client, 'cancelOrder').mockRejectedValueOnce(new Error('HTTP 503')).mockResolvedValue(undefined);
  const get = openOrder(packed());
  fireEvent.click(await screen.findByRole('button', { name: '取消訂單' }));
  const dialog = screen.getByRole('dialog', { name: /^取消訂單 / });
  fireEvent.change(within(dialog).getByRole('textbox'), { target: { value: ' 客戶不要了 ' } });
  fireEvent.click(within(dialog).getByRole('button', { name: '確認取消訂單' }));
  expect(await within(dialog).findByRole('alert')).toHaveTextContent('HTTP 503');
  const queries = get.mock.calls.length;
  fireEvent.click(within(dialog).getByRole('button', { name: '確認取消訂單' }));
  expect(await screen.findByText(/已送出取消申請/)).toBeVisible();
  expect(screen.queryByRole('button', { name: '取消訂單' })).not.toBeInTheDocument();
  expect(cancel.mock.calls[0]).toEqual([samples.events.order.orderId, expect.objectContaining({ reason: '客戶不要了' })]);
  expect(cancel.mock.calls[1]).toEqual(cancel.mock.calls[0]);
  await waitFor(() => expect(get.mock.calls.length).toBeGreaterThan(queries));
});
it.each(['HANDED_OVER_TO_CARRIER', 'CANCELLING'])('offers no cancellation once the shipment is %s', async status => {
  const view = packed();
  openOrder({ ...view, shipments: view.shipments.map(shipment => ({ ...shipment, status })) });
  await screen.findByText(view.order.externalOrderNo);
  expect(screen.queryByRole('button', { name: '取消訂單' })).not.toBeInTheDocument();
});
function LocationProbe() { const location = useLocation(); return <output data-testid="url">{location.pathname}{location.search}</output>; }
it.each(['/orders', '/allocations'])('deep link on %s closes with filters and restores focus', async page => {
  vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(samples.events);
  const trigger = document.createElement('button');
  document.body.append(trigger); trigger.focus();
  render(<MemoryRouter initialEntries={[`${page}?sku=TEA&orderId=${samples.events.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} /><LocationProbe />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  await screen.findByText('履約完成');
  expect(screen.getByRole('button', { name: '關閉詳情' })).toHaveFocus();
  fireEvent(screen.getByRole('dialog'), new Event('cancel', { bubbles: true, cancelable: true }));
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(screen.getByTestId('url')).toHaveTextContent(`${page}?sku=TEA`);
  expect(trigger).toHaveFocus(); trigger.remove();
});
it('close aborts an in-flight query; 404 is visible and retryable', async () => {
  const get = vi.spyOn(client, 'getOrderFulfillment').mockRejectedValue(new client.ApiError(404, 'Order not found'));
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.events.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(await screen.findByRole('alert')).toHaveTextContent('找不到此訂單');
  get.mockImplementation(() => new Promise(() => {}));
  fireEvent.click(screen.getByRole('button', { name: '重新查詢履約' }));
  await waitFor(() => expect(get).toHaveBeenCalledTimes(2));
  const signal = get.mock.calls[1]![1]!;
  fireEvent.click(screen.getByRole('button', { name: '關閉詳情' }));
  expect(signal.aborted).toBe(true);
});
it('invalid deep link does not request the backend', () => {
  const get = vi.spyOn(client, 'getOrderFulfillment');
  render(<MemoryRouter initialEntries={['/orders?orderId=invalid']}><FulfillmentDrawerRoute catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  expect(screen.getByRole('alert')).toHaveTextContent('訂單 ID 格式無效');
  expect(get).not.toHaveBeenCalled();
});
it('refresh failure retains prior detail and exposes stale error', async () => {
  const get = vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(samples.events);
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.events.order.orderId}`]}><FulfillmentDrawerRoute catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  await screen.findByText('履約完成');
  get.mockRejectedValue(new Error('HTTP 503'));
  await act(async () => fireEvent.click(screen.getByRole('button', { name: '重新查詢履約' })));
  expect(screen.getByRole('alert')).toHaveTextContent('資料可能過時');
  expect(screen.getByText(samples.events.order.externalOrderNo)).toBeVisible();
});

it('copies correlation IDs and reports clipboard failure', async () => {
  const copy = vi.fn().mockResolvedValue(undefined);
  Object.defineProperty(navigator, 'clipboard', { configurable: true, value: { writeText: copy } });
  vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(samples.events);
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.events.order.orderId}`]}><FulfillmentDrawerRoute catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  await screen.findByText('履約完成');
  await act(async () => fireEvent.click(screen.getByRole('button', { name: '複製 IDs' })));
  expect(copy).toHaveBeenCalledWith(expect.stringContaining(samples.events.shipments[0]!.shipmentId));
  expect(screen.getByText('已複製 IDs')).toBeVisible();
  copy.mockRejectedValue(new Error('denied'));
  await act(async () => fireEvent.click(screen.getByRole('button', { name: '複製 IDs' })));
  expect(screen.getByText('無法複製，請從下方技術資訊手動選取')).toBeVisible();
});
it('only a pending order offers an inbound order prefilled with each line', async () => {
  const order = samples.events.order;
  const stockCatalog = new Catalog([{ owner: { ownerId: order.ownerId, code: 'O', name: 'Owner' },
    facilities: [{ facilityId: order.facilityId, code: 'F', name: 'Facility' }], products: [], locations: [],
    skus: [{ skuId: 'sku', ownerId: order.ownerId, skuCode: order.lines[0]!.skuCode, productCode: 'P', productName: 'Product', hasExpiryDate: true, specName: 'Spec', weightGram: 1, barcode: null }],
  }]);
  const details = (status: string) => <MemoryRouter><FulfillmentDetails data={{ ...samples.events, order: { ...order, status } }} catalog={stockCatalog} />
    <Routes><Route path="/inbound" element={<StateProbe />} /><Route path="*" element={null} /></Routes></MemoryRouter>;
  const { unmount } = render(details('ALLOCATED'), { wrapper: AsWarehouseStaff });
  expect(screen.queryByRole('link', { name: '建立入庫單補貨' })).not.toBeInTheDocument();
  unmount();
  render(details('PENDING'), { wrapper: AsWarehouseStaff });
  fireEvent.click(screen.getByRole('link', { name: '建立入庫單補貨' }));
  expect(JSON.parse(screen.getByTestId('state').textContent!)).toEqual({ newOrder: {
    ownerId: order.ownerId, facilityId: order.facilityId, quantities: { [order.lines[0]!.skuCode]: String(order.lines[0]!.quantity) } } });
});
function StateProbe() { return <output data-testid="state">{JSON.stringify(useLocation().state)}</output>; }

it('links Temporal workflows using configured UI and namespace even when query is unavailable', () => {
  vi.stubEnv('VITE_TEMPORAL_UI_URL', 'https://temporal.example.test/ui/');
  vi.stubEnv('VITE_TEMPORAL_NAMESPACE', 'allocation-dev');
  try {
    const { rerender } = render(<MemoryRouter><FulfillmentDetails data={{ ...samples.temporal,
      temporalWorkflow: null, workflowQueryStatus: 'UNAVAILABLE' }} catalog={catalog} /></MemoryRouter>, { wrapper: AsWarehouseStaff });
  const link = screen.getByRole('link', { name: '在 Temporal UI 查看工作流程（新分頁）' });
    expect(link).toHaveAttribute('href', `https://temporal.example.test/ui/namespaces/allocation-dev/workflows/${encodeURIComponent(`order-fulfillment/${samples.temporal.order.orderId}`)}`);
    expect(link).toHaveAttribute('target', '_blank');
    expect(link).toHaveAttribute('rel', 'noopener noreferrer');
    rerender(<MemoryRouter><FulfillmentDetails data={samples.events} catalog={catalog} /></MemoryRouter>);
    expect(screen.queryByRole('link', { name: /在 Temporal UI/ })).not.toBeInTheDocument();
  } finally {
    vi.unstubAllEnvs();
  }
});

it('outside click closes the drawer and aborts tracking; inside whitespace stays open', () => {
  const get = vi.spyOn(client, 'getOrderFulfillment').mockImplementation(() => new Promise(() => {}));
  render(<MemoryRouter initialEntries={[`/orders?sku=TEA&orderId=${samples.events.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} /><LocationProbe />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  const drawer = screen.getByRole('dialog');
  vi.spyOn(drawer, 'getBoundingClientRect').mockReturnValue({ left: 400, right: 1000, top: 0, bottom: 800 } as DOMRect);
  fireEvent.click(drawer, { clientX: 500, clientY: 200 });
  expect(drawer).toBeInTheDocument();
  fireEvent.click(screen.getByText('訂單履約'));
  expect(drawer).toBeInTheDocument();
  fireEvent.click(drawer, { clientX: 100, clientY: 200 });
  expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  expect(screen.getByTestId('url')).toHaveTextContent('/orders?sku=TEA');
  expect(get.mock.calls[0]![1]!.aborted).toBe(true);
});

it('keeps the same business status when Temporal query is unavailable, with diagnostics collapsed', async () => {
  vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue({ ...samples.events,
    orchestrationMode: 'temporal', workflowQueryStatus: 'UNAVAILABLE', temporalWorkflow: null });
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.events.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  await screen.findByText(samples.events.order.externalOrderNo);
  expect(screen.getByLabelText(/FULFILLED，.*目前狀態/)).toHaveAttribute('aria-current', 'step');
  expect(screen.getByText('自動追蹤已停止')).toBeVisible();
  expect(screen.queryByRole('alert')).not.toBeInTheDocument();
  const diagnostic = screen.getByText(/工作流程查詢暫時不可用；/);
  expect(diagnostic).not.toBeVisible();
  fireEvent.click(screen.getByText('流程協調技術資訊'));
  expect(diagnostic).toBeVisible();
});

it('shows the Temporal shortcut next to tracking only for a confirmed Workflow', async () => {
  const get = vi.spyOn(client, 'getOrderFulfillment').mockResolvedValue(samples.temporal);
  const open = vi.spyOn(window, 'open').mockReturnValue(null);
  render(<MemoryRouter initialEntries={[`/orders?orderId=${samples.temporal.order.orderId}`]}>
    <FulfillmentDrawerRoute catalog={catalog} />
  </MemoryRouter>, { wrapper: AsWarehouseStaff });
  const button = await screen.findByRole('button', { name: 'Temporal' });
  expect(button.previousElementSibling).toHaveTextContent('自動追蹤');
  fireEvent.click(button);
  expect(open).toHaveBeenCalledWith(screen.getByRole('link', { name: /在 Temporal UI 查看工作流程/ }).getAttribute('href'),
    '_blank', 'noopener,noreferrer');
  get.mockResolvedValue({ ...samples.temporal, temporalWorkflow: null, workflowQueryStatus: 'NOT_FOUND' });
  await act(async () => fireEvent.click(screen.getByRole('button', { name: '重新查詢履約' })));
  expect(screen.queryByRole('button', { name: 'Temporal' })).not.toBeInTheDocument();
  get.mockResolvedValue({ ...samples.temporal, orchestrationMode: 'events', temporalWorkflow: null, workflowQueryStatus: 'NOT_APPLICABLE' });
  await act(async () => fireEvent.click(screen.getByRole('button', { name: '重新查詢履約' })));
  expect(screen.queryByRole('button', { name: 'Temporal' })).not.toBeInTheDocument();
});
