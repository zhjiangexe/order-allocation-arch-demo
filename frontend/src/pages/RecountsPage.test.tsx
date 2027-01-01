import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as stock from '../api/stock';
import type { StockCount, StockRecount } from '../api/types';
import { CurrentUserContext } from '../auth/AuthGate';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { supportDialogs } from '../test/dialogs';
import { RecountsPage } from './RecountsPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };
const FACILITY = { facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' };

function count(overrides: Partial<StockCount> = {}): StockCount {
  return { countId: 'count-1', recountId: 'recount-1', status: 'AWAITING_CONFIRMATION', confirmationRequired: true,
    lines: [{ expiryDate: '2027-06-30', shelfQuantity: 10, goodQuantity: 3, damagedQuantity: 1, difference: -7 }], note: '外箱破了',
    countedAt: '2026-12-31T04:00:00Z', countedBy: 'user', decidedAt: null, decidedBy: null, rejectionReason: null, ...overrides };
}

function recount(overrides: Partial<StockRecount> = {}): StockRecount {
  return { recountId: 'recount-1', ownerId: OWNER.ownerId, locationId: 'location-a', sku: 'TEA-01', openedAt: '2026-12-31T03:00:00Z', closedAt: null,
    expiryDates: ['2027-06-30'], shelfVersion: 'shelf-1', counts: [],
    reports: [{ cause: 'NOT_FOUND', quantity: 2, reason: null, reportedAt: '2026-12-31T03:00:00Z', reportedBy: 'user' }], ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(client, 'listFacilities').mockResolvedValue([FACILITY]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([{ locationId: 'location-a', facilityId: FACILITY.facilityId, code: 'A-01', name: 'A 區 1' }]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'product-1', ownerId: OWNER.ownerId, productCode: 'TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 0 }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 'sku-1', ownerId: OWNER.ownerId, skuCode: 'TEA-01', productCode: 'TEA', specName: '罐裝', weightGram: 300, barcode: null }]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '王小明' }, { userId: 'boss', displayName: '陳主任' }]);
});

function open(recounts: StockRecount[], userId = 'user', role: 'WAREHOUSE_STAFF' | 'OWNER_STAFF' = 'WAREHOUSE_STAFF') {
  vi.spyOn(stock, 'listRecounts').mockResolvedValue(recounts);
  render(<CurrentUserContext.Provider value={{ userId, displayName: userId, role }}>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <RecountsPage /></OwnerSessionContext.Provider></CurrentUserContext.Provider>);
}

const handle = async () => userEvent.click(await screen.findByRole('button', { name: '處理 A-01 TEA-01' }));

describe('RecountsPage', () => {
  it('列出為什麼要複查；數的時候說要數哪些效期，可以加上架上多出來的效期', async () => {
    const send = vi.spyOn(stock, 'countStock').mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'INVENTORY_STOCK_CHANGED' })))
      .mockResolvedValue(count({ status: 'APPLIED', confirmationRequired: false,
        lines: [{ expiryDate: '2027-06-30', shelfQuantity: 10, goodQuantity: 9, damagedQuantity: 1, difference: -1 }] }));
    open([recount()]);
    const list = await screen.findByRole('table', { name: '等複查的儲位' });
    await waitFor(() => expect(list).toHaveTextContent(/揀貨時找不到 2 件\s王小明/));
    await handle();

    await userEvent.type(await screen.findByLabelText('效期 2027-06-30 好的幾件'), '9');
    await userEvent.clear(screen.getByLabelText('效期 2027-06-30 壞的幾件'));
    await userEvent.type(screen.getByLabelText('效期 2027-06-30 壞的幾件'), '1');
    await userEvent.click(screen.getByRole('button', { name: '架上還有別的效期' }));
    await userEvent.type(screen.getByLabelText('第 2 種的效期'), '2027-06-30');
    await userEvent.type(screen.getByLabelText('第 2 種 好的幾件'), '2');
    expect(screen.getByRole('alert')).toHaveTextContent('效期一樣');
    await userEvent.clear(screen.getByLabelText('第 2 種的效期'));
    await userEvent.type(screen.getByLabelText('第 2 種的效期'), '2027-07-31');
    await userEvent.click(screen.getByRole('button', { name: '送出' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('庫存數量剛改變');
    await userEvent.click(screen.getByRole('button', { name: '送出' }));

    expect(await screen.findByText('庫存已經更正：少 1 件。這一格已經可以賣了。')).toBeInTheDocument();
    expect(send.mock.calls[0]).toEqual(['recount-1', { countId: expect.any(String), shelfVersion: 'shelf-1', note: null, lines: [
      { expiryDate: '2027-06-30', goodQuantity: 9, damagedQuantity: 1 }, { expiryDate: '2027-07-31', goodQuantity: 2, damagedQuantity: 0 }] }]);
    expect(send.mock.calls[1]).toEqual(send.mock.calls[0]);
    expect(stock.listRecounts).toHaveBeenCalledTimes(2);
  });

  it('取消後沒放回的寫明原因；系統退回的那一次也看得到為什麼', async () => {
    open([recount({
      reports: [{ cause: 'UNRETURNED', quantity: 1, reason: '罐子凹了', reportedAt: '2026-12-31T03:00:00Z', reportedBy: 'user' }],
      counts: [count({ status: 'REJECTED', decidedAt: '2026-12-31T05:00:00Z', decidedBy: null, rejectionReason: '要重新數' })],
    })]);
    await handle();
    expect(screen.getByRole('table', { name: '等複查的儲位' })).toHaveTextContent('取消的訂單沒放回 1 件：罐子凹了');
    expect(screen.getByText(/系統 退回：要重新數/)).toBeInTheDocument();
  });

  it('自己數的不能自己確認，只能退回重數', async () => {
    open([recount({ counts: [count()] })]);
    await handle();
    expect(await screen.findByText(/要由別的倉庫人員或貨主確認/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '確認，更正庫存' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '退回重數' })).toBeInTheDocument();
  });

  it('貨主人員看得到差幾件，可以確認或寫原因退回；不能去數', async () => {
    const confirm = vi.spyOn(stock, 'confirmCount').mockRejectedValue(new ApiError(409, JSON.stringify({ code: 'INVENTORY_STOCK_COUNT_NOT_AWAITING' })));
    const reject = vi.spyOn(stock, 'rejectCount').mockResolvedValue(count({ status: 'REJECTED' }));
    open([recount({ counts: [count()] }), recount({ recountId: 'recount-2', sku: 'TEA-02' })], 'boss', 'OWNER_STAFF');
    expect(await screen.findByText('數完了，少 7 件，等別人確認')).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '處理 A-01 TEA-02' })).not.toBeInTheDocument();
    await handle();
    const row = within(await screen.findByRole('table', { name: '數到的結果' })).getAllByRole('row')[1]!;
    expect(within(row).getAllByRole('cell').map(cell => cell.textContent)).toEqual(['2027-06-30', '10 件', '3 件', '1 件', '減 7 件']);
    await userEvent.click(screen.getByRole('button', { name: '確認，更正庫存' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('已經有人確認或退回');
    expect(confirm).toHaveBeenCalledOnce();

    await userEvent.click(screen.getByRole('button', { name: '退回重數' }));
    const dialog = screen.getByRole('dialog');
    await userEvent.type(within(dialog).getByLabelText('原因'), '差太多');
    await userEvent.click(within(dialog).getByRole('button', { name: '退回' }));
    expect(await screen.findByText(/已經退回，請重新數一次/)).toBeInTheDocument();
    expect(reject).toHaveBeenCalledWith(expect.objectContaining({ countId: 'count-1' }), '差太多');
  });

  it('完成的複查留下每一次數到的結果、誰確認、誰退回', async () => {
    open([recount({ closedAt: '2026-12-31T06:00:00Z', counts: [
      count({ countId: 'count-2', status: 'APPLIED', decidedAt: '2026-12-31T06:00:00Z', decidedBy: 'boss', note: null }),
      count({ status: 'REJECTED', decidedAt: '2026-12-31T05:00:00Z', decidedBy: 'boss', rejectionReason: '再數一次' })] })]);
    const done = await screen.findByRole('table', { name: '最近複查完的' });
    await waitFor(() => expect(done).toHaveTextContent('陳主任 確認'));
    expect(done).toHaveTextContent('陳主任 退回：再數一次');
    expect(screen.getByText('沒有要複查的儲位。')).toBeInTheDocument();
  });
});
