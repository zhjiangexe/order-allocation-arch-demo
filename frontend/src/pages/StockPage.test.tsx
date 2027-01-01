import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as stock from '../api/stock';
import type { StockBatchView } from '../api/types';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { StockPage } from './StockPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };

function batch(overrides: Partial<StockBatchView> = {}): StockBatchView {
  return { stockQuantId: 'quant-1', locationId: 'location-1', inDate: '2026-12-01', expiryDate: '2027-06-30',
    onHandQuantity: 10, reservedQuantity: 3, availableToPromise: 7, expired: false, awaitingRecount: false, ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(client, 'listFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([
    { locationId: 'location-1', facilityId: 'facility-1', code: 'A-01', name: '一號儲位' },
    { locationId: 'location-2', facilityId: 'facility-1', code: 'A-02', name: '二號儲位' },
  ]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'p1', ownerId: OWNER.ownerId, productCode: 'P-TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: true }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 's1', ownerId: OWNER.ownerId, productCode: 'P-TEA', skuCode: 'TEA-500', specName: '六入', weightGram: 3120, barcode: null },
    { skuId: 's2', ownerId: OWNER.ownerId, productCode: 'P-TEA', skuCode: 'TEA-900', specName: '十二入', weightGram: 6240, barcode: null }]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '王小明' }]);
  vi.spyOn(stock, 'listStockRecords').mockResolvedValue([]);
  vi.spyOn(stock, 'listCommittableStock').mockResolvedValue([{ sku: 'TEA-500', reservedWithoutLocation: 2, committableQuantity: 5 }]);
  vi.spyOn(stock, 'getStockInFacility').mockResolvedValue({ skus: [{ sku: 'TEA-500', batches: [batch(),
    batch({ stockQuantId: 'quant-2', locationId: 'location-2', expiryDate: '2026-01-31', onHandQuantity: 4, reservedQuantity: 0, availableToPromise: 4, expired: true })] }] });
});

function open(staff = true) {
  const page = <MemoryRouter><OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
    <StockPage /></OwnerSessionContext.Provider></MemoryRouter>;
  render(staff ? <AsWarehouseStaff>{page}</AsWarehouseStaff> : page);
}

async function openCorrection(user: ReturnType<typeof userEvent.setup>) {
  await user.click(await screen.findByRole('button', { name: /TEA-500/ }));
  await user.click(screen.getAllByRole('button', { name: '更正' })[0]!);
  return screen.getByRole('dialog');
}

describe('StockPage', () => {
  it('只有一個倉庫時直接列出全部儲位；過期的算在手、不算可承諾，沒有庫存的商品也列出', async () => {
    open();
    const summary = (await screen.findByRole('button', { name: /TEA-500/ })).closest('tr')!;
    expect(within(summary).getAllByRole('cell').slice(1, 6).map(cell => cell.textContent)).toEqual(['14', '2', '3', '5', '4']);
    expect(screen.getByRole('button', { name: /TEA-900/ })).toBeInTheDocument();
    expect(stock.getStockInFacility).toHaveBeenCalledWith('owner-1', 'facility-1', expect.anything());

    await userEvent.click(screen.getByRole('button', { name: /TEA-500/ }));
    expect(screen.getByRole('cell', { name: '一號儲位' })).toBeInTheDocument();
    expect(screen.getByRole('cell', { name: '二號儲位' }).closest('tr')).toHaveTextContent('已過期');
  });

  it('保留的貨過期而不夠時，可承諾顯示缺多少', async () => {
    vi.spyOn(stock, 'listCommittableStock').mockResolvedValue([{ sku: 'TEA-500', reservedWithoutLocation: 10, committableQuantity: -3 }]);
    open();
    const summary = (await screen.findByRole('button', { name: /TEA-500/ })).closest('tr')!;
    expect(within(summary).getByRole('cell', { name: '缺 3' })).toBeInTheDocument();
  });

  it('更正數量：不能少於已保留的；失敗後重送用同一個編號', async () => {
    const correct = vi.spyOn(stock, 'correctStock').mockRejectedValueOnce(new Error('連線中斷')).mockResolvedValue({} as never);
    open();
    const user = userEvent.setup();
    const dialog = await openCorrection(user);
    await user.type(within(dialog).getByLabelText('原因'), '盤點');
    await user.type(within(dialog).getByLabelText('實際總共幾件'), '2');
    await user.click(within(dialog).getByRole('button', { name: '更正' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('有 3 件已保留給訂單');
    expect(correct).not.toHaveBeenCalled();

    await user.clear(within(dialog).getByLabelText('實際總共幾件'));
    await user.type(within(dialog).getByLabelText('實際總共幾件'), '8');
    await user.click(within(dialog).getByRole('button', { name: '更正' }));
    await waitFor(() => expect(within(dialog).getByRole('alert')).toHaveTextContent('連線中斷'));
    await user.click(within(dialog).getByRole('button', { name: '更正' }));

    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(correct.mock.calls[0]).toEqual(['quant-1', { type: 'quantity', correctionId: expect.any(String), reason: '盤點', expectedOnHandQuantity: 10, actualOnHandQuantity: 8 }]);
    expect(correct.mock.calls[1]).toEqual(correct.mock.calls[0]);
    await waitFor(() => expect(stock.getStockInFacility).toHaveBeenCalledTimes(2));
  });

  it('更正儲位：預填沒有保留的數量，只能選同倉庫的其他儲位', async () => {
    const correct = vi.spyOn(stock, 'correctStock').mockRejectedValue(new ApiError(409, JSON.stringify({ code: 'INVENTORY_STOCK_CHANGED' })));
    open();
    const user = userEvent.setup();
    const dialog = await openCorrection(user);
    await user.click(within(dialog).getByRole('radio', { name: '放在別的儲位' }));
    expect(within(dialog).getByLabelText('幾件要更正')).toHaveValue('7');
    await user.click(within(dialog).getByRole('combobox', { name: '實際的儲位' }));
    expect(screen.queryByRole('option', { name: /一號儲位/ })).not.toBeInTheDocument();
    await user.click(await screen.findByRole('option', { name: /二號儲位/ }));
    await user.type(within(dialog).getByLabelText('原因'), '放錯');
    await user.click(within(dialog).getByRole('button', { name: '更正' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('庫存數量剛改變');
    expect(correct.mock.calls[0]![1]).toMatchObject({ type: 'location', quantity: 7, actualLocationId: 'location-2' });
  });

  it('異動紀錄列出誰、改前改後與原因；入庫的可以連回入庫單', async () => {
    const change = { stockQuantId: 'quant-1', locationId: 'location-1', sku: 'TEA-500', inDate: '2026-12-01', expiryDate: '2027-06-30' };
    vi.mocked(stock.listStockRecords).mockResolvedValue([
      { type: 'QUANTITY_CORRECTED', referenceId: 'r2', at: '2026-12-27T03:00:00Z', userId: 'user', ownerId: 'owner-1', inboundOrderId: null,
        changes: [{ ...change, onHandBefore: 10, onHandAfter: 8 }], reason: '盤點' },
      { type: 'RECEIVED', referenceId: 'r1', at: '2026-12-27T02:00:00Z', userId: 'user', ownerId: 'owner-1', inboundOrderId: 'order-1',
        changes: [{ ...change, onHandBefore: 0, onHandAfter: 10 }], reason: null },
    ]);
    open();
    const history = await screen.findByRole('table', { name: '庫存異動紀錄' });
    await waitFor(() => expect(history).toHaveTextContent('王小明'));
    const rows = within(history).getAllByRole('row');
    expect(rows[1]).toHaveTextContent('更正數量');
    expect(rows[1]).toHaveTextContent('10 → 8 件');
    expect(rows[1]).toHaveTextContent('盤點');
    expect(within(rows[2]!).getByRole('link', { name: '查看入庫單' })).toHaveAttribute('href', '/inbound/order-1');
  });

  it('沒有登入倉庫人員時看得到庫存，不能更正也不能補貨', async () => {
    open(false);
    await userEvent.click(await screen.findByRole('button', { name: /TEA-500/ }));
    expect(screen.queryByRole('button', { name: '更正' })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '建立入庫單補貨' })).not.toBeInTheDocument();
  });
});
