import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import type { InboundOrderView } from '../api/types';
import { CurrentUserContext } from '../auth/AuthGate';
import { refreshInboundCounts } from '../inbound/counts';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { arrival, inboundOrder } from '../test/inbound';
import { InboundPage } from './InboundPage';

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

function open(orders: InboundOrderView[], path = '/inbound', staff = true) {
  const list = vi.spyOn(inbound, 'listInboundOrders').mockResolvedValue(orders);
  const page = <MemoryRouter initialEntries={[path]}>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <Routes>
        <Route path="/inbound" element={<InboundPage />} />
        <Route path="/inbound/:id" element={<p>詳情頁</p>} />
      </Routes>
    </OwnerSessionContext.Provider>
  </MemoryRouter>;
  render(staff ? <AsWarehouseStaff>{page}</AsWarehouseStaff>
    : <CurrentUserContext.Provider value={{ userId: 'owner', displayName: '貨主人員', role: 'OWNER_STAFF' }}>{page}</CurrentUserContext.Provider>);
  return list;
}

describe('InboundPage', () => {
  it('預設只看未完成，換分頁與搜尋都重新查詢', async () => {
    // 數量由頁首的選單載入。
    await refreshInboundCounts();
    const list = open([inboundOrder()]);
    await screen.findByRole('link', { name: 'PO-1' });
    expect(list).toHaveBeenLastCalledWith({ filter: 'UNFINISHED', externalOrderNo: '' }, expect.anything());

    await userEvent.click(await screen.findByRole('button', { name: '已結束 8' }));
    await waitFor(() => expect(list).toHaveBeenLastCalledWith({ filter: 'FINISHED', externalOrderNo: '' }, expect.anything()));

    await userEvent.type(screen.getByRole('searchbox', { name: '貨主單號' }), 'PO-9');
    await waitFor(() => expect(list).toHaveBeenLastCalledWith(expect.objectContaining({ externalOrderNo: 'PO-9' }), expect.anything()));
  });

  it('勾選的幾張一次記錄到倉；部分失敗時再按一次只送失敗的那張', async () => {
    open([inboundOrder(), inboundOrder({ inboundOrderId: 'order-2', externalOrderNo: 'PO-2' }),
      inboundOrder({ inboundOrderId: 'order-3', externalOrderNo: 'PO-3', status: 'RECEIVING', arrivals: [arrival()] })]);
    const confirm = vi.spyOn(inbound, 'confirmArrival').mockResolvedValueOnce(inboundOrder())
      .mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValue(inboundOrder());
    const user = userEvent.setup();

    await user.click(await screen.findByRole('checkbox', { name: '勾選 PO-1' }));
    await user.click(screen.getByRole('checkbox', { name: '勾選 PO-2' }));
    // 還有一車沒驗收，不能再勾選。
    expect(screen.queryByRole('checkbox', { name: '勾選 PO-3' })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '把勾選的 2 張記錄到倉' }));
    await user.click(screen.getByRole('button', { name: '確認 2 張到倉' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('PO-2：連線中斷');

    await user.click(screen.getByRole('button', { name: '確認 2 張到倉' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(confirm.mock.calls.map(([orderId]) => orderId)).toEqual(['order-1', 'order-2', 'order-2']);
    expect(confirm.mock.calls[2]).toEqual(confirm.mock.calls[1]);
  });

  it('到倉成功但驗收失敗時，再按一次接著同一車', async () => {
    open([inboundOrder()]);
    const confirm = vi.spyOn(inbound, 'confirmArrival').mockResolvedValue(inboundOrder());
    const inspect = vi.spyOn(inbound, 'completeInspection').mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValue(inboundOrder());
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: '到倉並驗收' }));
    await user.type(await screen.findByLabelText('烏龍茶・六入 良品'), '10');
    await user.type(screen.getByLabelText('馬克杯・白色 良品'), '5');
    await user.click(screen.getByRole('button', { name: '到倉並完成驗收' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('車已經記錄到倉');
    await user.click(screen.getByRole('button', { name: '到倉並完成驗收' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(confirm).toHaveBeenCalledTimes(1);
    expect(inspect.mock.calls[1]![1]).toBe(confirm.mock.calls[0]![1]);
    expect(inspect.mock.calls[1]![2]).toEqual({ moreExpected: null, lines: [
      { skuCode: 'TEA-500', acceptedQuantity: 10, damagedQuantity: 0 }, { skuCode: 'CUP-1', acceptedQuantity: 5, damagedQuantity: 0 }] });
  });

  it('商品與儲位載入失敗時說明原因，不開啟填不了的視窗', async () => {
    vi.mocked(client.listStockLocations).mockRejectedValue(new Error('連線中斷'));
    open([inboundOrder()]);
    await userEvent.click(await screen.findByRole('button', { name: '到倉並驗收' }));
    expect(await screen.findByText(/商品與儲位載入失敗：連線中斷/)).toBeInTheDocument();
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('重複的貨主單號要再按一次才會另外建立', async () => {
    open([]);
    const create = vi.spyOn(inbound, 'createInboundOrder')
      .mockRejectedValueOnce(new client.ApiError(409, JSON.stringify({ code: 'INBOUND_EXTERNAL_ORDER_NO_EXISTS' })))
      .mockResolvedValue(inboundOrder({ inboundOrderId: 'new' }));
    const user = userEvent.setup();

    await user.click(await screen.findByRole('button', { name: '建立入庫單' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('貨主單號'), 'PO-1');
    await user.type(await within(dialog).findByLabelText('馬克杯・白色 預告件數'), '5');
    await user.click(within(dialog).getByRole('button', { name: '建立入庫單' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('已經有單號 PO-1 的入庫單');
    await user.click(within(dialog).getByRole('button', { name: '仍要另外建立' }));

    expect(await screen.findByText('詳情頁')).toBeInTheDocument();
    expect(create.mock.calls.map(([order]) => order.duplicateOrderNoConfirmed)).toEqual([false, true]);
    expect(create.mock.calls[1]![0]).toMatchObject({ ownerId: 'owner-1', facilityId: 'facility-1', lines: [{ skuCode: 'CUP-1', expectedQuantity: 5 }] });
  });

  it('貨主人員可以建單，看不到倉庫的操作', async () => {
    open([inboundOrder()], '/inbound', false);
    await screen.findByRole('link', { name: 'PO-1' });
    expect(screen.getByRole('button', { name: '建立入庫單' })).toBeInTheDocument();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '到倉並驗收' })).not.toBeInTheDocument();
  });
});
