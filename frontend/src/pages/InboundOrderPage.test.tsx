import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import type { InboundOrderRecordView, InboundOrderView } from '../api/types';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { arrival, inboundOrder, putaway } from '../test/inbound';
import { InboundOrderPage } from './InboundOrderPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(client, 'listFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([
    { locationId: 'location-1', facilityId: 'facility-1', code: 'A-01', name: '一號儲位' },
    { locationId: 'location-2', facilityId: 'facility-1', code: 'A-02', name: '二號儲位' },
  ]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'p1', ownerId: OWNER.ownerId, productCode: 'P-TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 0 },
    { productId: 'p2', ownerId: OWNER.ownerId, productCode: 'P-CUP', name: '馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: false, recountDifferenceLimit: null, minRemainingDays: 0 },
  ]);
  vi.spyOn(client, 'listSkus').mockImplementation(async (ownerId, productCode) => [productCode === 'P-TEA'
    ? { skuId: 's1', ownerId, productCode, skuCode: 'TEA-500', specName: '六入', weightGram: 3120, barcode: null }
    : { skuId: 's2', ownerId, productCode, skuCode: 'CUP-1', specName: '白色', weightGram: 300, barcode: null }]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '王小明' }]);
  vi.spyOn(inbound, 'getInboundOrderCounts').mockResolvedValue({
    unfinished: 3, due: 1, awaitingInspection: 1, awaitingPutaway: 0, needsAttention: 0, finished: 8,
  });
});

const line = (skuCode: string, acceptedQuantity: number, putawayQuantity = 0) => ({ skuCode, acceptedQuantity, damagedQuantity: 0, putawayQuantity });

function open(order: InboundOrderView, records: InboundOrderRecordView[] = []) {
  const get = vi.spyOn(inbound, 'getInboundOrder').mockResolvedValue(order);
  vi.spyOn(inbound, 'listInboundOrderRecords').mockResolvedValue(records);
  render(<AsWarehouseStaff><MemoryRouter initialEntries={['/inbound/order-1']}>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <Routes><Route path="/inbound/:inboundOrderId" element={<InboundOrderPage />} /></Routes>
    </OwnerSessionContext.Provider>
  </MemoryRouter></AsWarehouseStaff>);
  return get;
}

describe('驗收', () => {
  it('沒到齊要選會不會再送，不能只填數量就送出', async () => {
    open(inboundOrder({ status: 'RECEIVING', arrivals: [arrival()] }));
    const inspect = vi.spyOn(inbound, 'completeInspection').mockResolvedValue(inboundOrder());
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: '驗收第 1 車' }));
    await user.type(await screen.findByLabelText('烏龍茶・六入 良品'), '8');
    await user.click(screen.getByRole('button', { name: '完成驗收' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('請選擇會不會再送');
    expect(inspect).not.toHaveBeenCalled();
    expect(screen.getByText(/還差：/)).toHaveTextContent('烏龍茶・六入 2 件、馬克杯・白色 5 件');

    await user.click(screen.getByRole('radio', { name: /還會再送/ }));
    await user.click(screen.getByRole('button', { name: '完成驗收' }));
    await waitFor(() => expect(inspect).toHaveBeenCalledWith('order-1', 'arrival-1',
      { lines: [{ skuCode: 'TEA-500', acceptedQuantity: 8, damagedQuantity: 0 }], moreExpected: true }));
  });

  it('比預告多時要再確認一次；改了數量就重新確認', async () => {
    open(inboundOrder({ status: 'RECEIVING', arrivals: [arrival()] }));
    const inspect = vi.spyOn(inbound, 'completeInspection').mockResolvedValue(inboundOrder());
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: '驗收第 1 車' }));
    await user.type(await screen.findByLabelText('烏龍茶・六入 良品'), '12');
    await user.type(screen.getByLabelText('馬克杯・白色 良品'), '5');
    await user.click(screen.getByRole('button', { name: '完成驗收' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('「烏龍茶・六入」比預告多 2 件');
    expect(inspect).not.toHaveBeenCalled();

    await user.type(screen.getByLabelText('馬克杯・白色 良品'), '0');
    expect(screen.queryByRole('button', { name: '數量沒錯，確認送出' })).not.toBeInTheDocument();
  });
});

describe('上架', () => {
  const inspected = arrival({ status: 'AWAITING_PUTAWAY', inspected: { at: '', userId: 'user', reason: null }, lines: [line('TEA-500', 10), line('CUP-1', 5)] });

  async function fill(user: ReturnType<typeof userEvent.setup>) {
    await user.click(await screen.findByRole('button', { name: '上架（剩 15 件）' }));
    for (const name of ['烏龍茶・六入', '馬克杯・白色']) {
      await user.click(screen.getByRole('combobox', { name: `${name} 儲位` }));
      await user.click(await screen.findByRole('option', { name: '一號儲位（A-01）' }));
    }
    await user.type(screen.getByLabelText('烏龍茶・六入 效期'), '2027-06-30');
  }

  it('核對後才送出；中途失敗時再按一次只送剩下的，沒有效期的商品不送效期', async () => {
    open(inboundOrder({ status: 'RECEIVING', arrivals: [inspected] }));
    const confirm = vi.spyOn(inbound, 'confirmPutaway').mockResolvedValueOnce(inboundOrder())
      .mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValue(inboundOrder());
    const user = userEvent.setup();
    await fill(user);

    expect(screen.queryByLabelText('馬克杯・白色 效期')).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '下一步：核對' }));
    expect(await screen.findByText(/烏龍茶・六入\s10 件 → 一號儲位/)).toBeInTheDocument();
    expect(confirm).not.toHaveBeenCalled();

    await user.click(screen.getByRole('button', { name: '確認上架' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('已上架 1 筆，還有 1 筆沒有送出');
    await user.click(screen.getByRole('button', { name: '確認上架' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    const sent = confirm.mock.calls.map(([, , request]) => request);
    expect(sent.map(request => request.skuCode)).toEqual(['TEA-500', 'CUP-1', 'CUP-1']);
    expect(sent[2]).toEqual(sent[1]);
    expect(sent[0]).toMatchObject({ quantity: 10, locationId: 'location-1', expiryDate: '2027-06-30', overageReason: null });
    expect(sent[1]).toMatchObject({ quantity: 5, expiryDate: null });
  });

  it('超過剩餘良品時清掉數量要求重新點數，並說明原因', async () => {
    open(inboundOrder({ status: 'RECEIVING', arrivals: [inspected] }));
    const confirm = vi.spyOn(inbound, 'confirmPutaway').mockResolvedValue(inboundOrder());
    const user = userEvent.setup();
    await fill(user);

    const quantity = screen.getByLabelText('馬克杯・白色 本次上架');
    await user.clear(quantity);
    await user.type(quantity, '7');
    await user.click(screen.getByRole('button', { name: '下一步：核對' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('最多還能上架 5 件，剛才填了 7 件');
    expect(quantity).toHaveValue('');

    await user.type(quantity, '7');
    await user.type(screen.getByLabelText('為什麼比良品多？'), '驗收時少點');
    await user.click(screen.getByRole('button', { name: '下一步：核對' }));
    expect(await screen.findByText(/良品會從 5 改成 7/)).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '確認上架' }));
    await waitFor(() => expect(confirm).toHaveBeenCalledTimes(2));
    expect(confirm.mock.calls.map(([, , request]) => request.overageReason)).toEqual([null, '驗收時少點']);
  });
});

describe('詳情', () => {
  it('庫存更新中會自動再查，完成後停止', async () => {
    const at = (status: 'STOCK_UPDATING' | 'STOCKED') => inboundOrder({ status: 'RECEIVING', arrivals: [
      arrival({ status, inspected: { at: '', userId: 'user', reason: null }, lines: [line('TEA-500', 4, 4)], putaways: [putaway({ status })] })] });
    const get = open(at('STOCK_UPDATING'));
    expect(await screen.findByText('庫存更新中…')).toBeInTheDocument();
    get.mockResolvedValue(at('STOCKED'));
    expect(await screen.findByText('已入庫存', undefined, { timeout: 4000 })).toBeInTheDocument();
    const calls = get.mock.calls.length;
    await new Promise(resolve => setTimeout(resolve, 2300));
    expect(get).toHaveBeenCalledTimes(calls);
    expect(screen.getByRole('link', { name: '上架記錯了？到庫存更正' })).toHaveAttribute('href', '/stock');
  }, 10_000);

  it('需要處理的上架可以再試一次', async () => {
    open(inboundOrder({ status: 'RECEIVING', arrivals: [arrival({ status: 'STOCK_UPDATING', inspected: { at: '', userId: 'user', reason: null },
      lines: [line('TEA-500', 4, 4)], putaways: [putaway({ status: 'NEEDS_ATTENTION' })] })] }));
    const retry = vi.spyOn(inbound, 'retryStockUpdate').mockResolvedValue(inboundOrder());
    await userEvent.click(await screen.findByRole('button', { name: '再試一次' }));
    expect(retry).toHaveBeenCalledWith('order-1', 'arrival-1', 'putaway-1');
  });

  it('操作紀錄由新到舊，列出姓名、改前改後與原因', async () => {
    open(inboundOrder({ arrivals: [arrival({ status: 'AWAITING_PUTAWAY', lines: [line('TEA-500', 9)] })] }), [
      { type: 'ORDER_CREATED', at: '2026-12-27T01:00:00Z', userId: 'user', arrivalId: null, putawayId: null, changes: [], reason: null },
      { type: 'REINSPECTED', at: '2026-12-27T02:00:00Z', userId: 'user', arrivalId: 'arrival-1', putawayId: null, reason: '少點一箱',
        changes: [{ field: 'ACCEPTED_QUANTITY', skuCode: 'TEA-500', before: '8', after: '9' }] },
      { type: 'STOCK_UPDATED', at: '2026-12-27T03:00:00Z', userId: null, arrivalId: 'arrival-1', putawayId: null, changes: [], reason: null },
    ]);
    const history = await screen.findByRole('table', { name: '操作紀錄' });
    await waitFor(() => expect(within(history).getAllByRole('row')[2]).toHaveTextContent('王小明'));
    const rows = within(history).getAllByRole('row').slice(1);
    expect(rows[0]).toHaveTextContent('系統庫存已增加');
    await waitFor(() => expect(rows[1]).toHaveTextContent('烏龍茶・六入 良品 8 → 9'));
    expect(rows[1]).toHaveTextContent('少點一箱');
    expect(rows[2]).toHaveTextContent('建立入庫單');
  });

  it('填到一半按取消會先提醒', async () => {
    open(inboundOrder());
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: '取消入庫單' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('原因'), '貨主改期');
    await user.click(within(dialog).getByRole('button', { name: '取消' }));
    expect(within(dialog).getByRole('alert')).toHaveTextContent('還沒送出');
    await user.click(within(dialog).getByRole('button', { name: '取消' }));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });
});
