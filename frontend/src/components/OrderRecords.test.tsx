import { render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import type { OrderRecordView } from '../api/types';
import { OrderRecords } from './OrderRecords';

const ORDER_ID = '00000000-0000-7000-8000-000000000001';
const USER_ID = '00000000-0000-7000-8000-0000000000aa';
const LOCATION_ID = '00000000-0000-7000-8000-0000000000b1';
const locationName = (locationId: string) => (locationId === LOCATION_ID ? 'A-01-01' : locationId);

const record = (source: OrderRecordView['source'], type: string, minute: number, extra: Partial<OrderRecordView> = {}): OrderRecordView =>
  ({ source, type, at: `2026-09-20T10:${String(minute).padStart(2, '0')}:00Z`, userId: null, reason: null, lines: [], ...extra });

beforeEach(() => {
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: USER_ID, displayName: '王小明' }]);
});
afterEach(() => vi.restoreAllMocks());

it('lists every step newest first with who did it, the reason and the assigned locations', async () => {
  vi.spyOn(client, 'listOrderRecords').mockResolvedValue([
    record('ORDER', 'CANCELLATION_REJECTED', 6),
    record('CANCELLATION', 'REQUESTED', 5, { userId: USER_ID, reason: '客戶改變心意' }),
    record('SHIPMENT', 'HANDED_OVER', 4),
    record('STOCK', 'LOCATIONS_ASSIGNED', 3, { lines: [{ locationId: LOCATION_ID, skuCode: 'TEA-250', quantity: 6 }] }),
    record('STOCK', 'RESERVED', 2),
    record('ORDER', 'PLACED', 1, { userId: USER_ID }),
  ]);
  render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);

  const steps = within(await screen.findByRole('list', { name: '操作紀錄' })).getAllByRole('listitem')
    .filter(item => item.parentElement?.getAttribute('aria-label') === '操作紀錄');
  expect(steps.map(step => step.querySelector('strong')?.textContent))
    .toEqual(['訂單無法取消', '申請取消', '交給物流商', '指定儲位', '保留庫存', '建立訂單']);
  await waitFor(() => expect(steps[1]).toHaveTextContent('王小明'));
  expect(steps[1]).toHaveTextContent('原因：客戶改變心意');
  expect(steps[2]).toHaveTextContent('系統');
  expect(steps[3]).toHaveTextContent('A-01-01 · TEA-250 × 6');
  expect(steps[5]).toHaveTextContent('王小明');
  expect(screen.queryByText(/開始記錄前建立/)).not.toBeInTheDocument();
});

it('says where the picked goods were put when picking paused, instead of calling it a reason', async () => {
  vi.spyOn(client, 'listOrderRecords').mockResolvedValue([
    record('SHIPMENT', 'PICKING_PAUSED', 2, { userId: USER_ID, reason: '暫放架 3' }),
    record('ORDER', 'PLACED', 1, { userId: USER_ID }),
  ]);
  render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);

  expect(await screen.findByText('已揀的貨放在：暫放架 3')).toBeInTheDocument();
  expect(screen.queryByText(/^原因/)).not.toBeInTheDocument();
});

it('explains that an order created before recording started has no records, without making any up', async () => {
  vi.spyOn(client, 'listOrderRecords').mockResolvedValue([]);
  render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);

  expect(await screen.findByText('這張單在開始記錄前建立，沒有操作紀錄。')).toBeVisible();
});

it('says the earlier steps are missing when the records do not start with the order being placed', async () => {
  vi.spyOn(client, 'listOrderRecords').mockResolvedValue([record('SHIPMENT', 'PICKED', 3)]);
  render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);

  expect(await screen.findByText('揀貨完成')).toBeVisible();
  expect(screen.getByText('這張單在開始記錄前建立，較早的步驟沒有紀錄。')).toBeVisible();
});

it('reads again when the revision changes and keeps the list on screen meanwhile', async () => {
  const load = vi.spyOn(client, 'listOrderRecords').mockResolvedValue([record('ORDER', 'PLACED', 1)]);
  const { rerender } = render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);
  await screen.findByText('建立訂單');

  load.mockResolvedValue([record('STOCK', 'RESERVED', 2), record('ORDER', 'PLACED', 1)]);
  rerender(<OrderRecords orderId={ORDER_ID} revision={2} locationName={locationName} />);

  expect(screen.getByText('建立訂單')).toBeVisible();
  expect(screen.queryByText('載入操作紀錄中…')).not.toBeInTheDocument();
  expect(await screen.findByText('保留庫存')).toBeVisible();
});

it('shows a failure to load without hiding the rest of the page', async () => {
  vi.spyOn(client, 'listOrderRecords').mockRejectedValue(new Error('連線中斷'));
  render(<OrderRecords orderId={ORDER_ID} revision={1} locationName={locationName} />);

  expect(await screen.findByRole('alert')).toHaveTextContent('操作紀錄載入失敗：連線中斷');
});
