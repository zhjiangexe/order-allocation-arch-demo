import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as outbound from '../api/outbound';
import * as stock from '../api/stock';
import { CurrentUserContext } from '../auth/AuthGate';
import { loadingProblemMessage } from '../i18n/loadingProblems';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { supportDialogs } from '../test/dialogs';
import { ShortDatedPage } from './ShortDatedPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };
const SHIPMENT: outbound.ShortDatedShipment = {
  shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', facilityId: 'facility-1', status: 'STAGED',
  dispatchBy: '2026-12-30T08:00:00Z', goods: [{ skuCode: 'MILK-1L', quantity: 4, expiryDate: '2027-01-20', requiredExpiryDate: '2027-01-31' }],
};

function batch(overrides: Partial<stock.ShortDatedStock>): stock.ShortDatedStock {
  return { stockQuantId: 'quant-1', facilityId: 'facility-1', locationId: 'location-1', sku: 'MILK-1L', expiryDate: '2027-01-20',
    remainingDays: 19, minRemainingDays: 30, onHandQuantity: 10, reservedQuantity: 4, ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(client, 'listFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([{ locationId: 'location-1', facilityId: 'facility-1', code: 'A-01', name: '一號儲位' }]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'p1', ownerId: OWNER.ownerId, productCode: 'P-MILK', name: '鮮奶', temperatureZone: 'CHILLED', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 30 }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 's1', ownerId: OWNER.ownerId, productCode: 'P-MILK', skuCode: 'MILK-1L', specName: '一公升', weightGram: 1030, barcode: null }]);
  vi.spyOn(outbound, 'listShortDatedShipments').mockResolvedValue([SHIPMENT]);
  vi.spyOn(stock, 'listShortDatedStock').mockResolvedValue([
    batch({ stockQuantId: 'expired', expiryDate: '2026-12-31', remainingDays: -1 }), batch({}),
    batch({ stockQuantId: 'soon', expiryDate: '2027-02-03', remainingDays: 33 }),
    batch({ stockQuantId: 'plain', remainingDays: 0, minRemainingDays: 0 })]);
});

function open(role: 'OWNER_STAFF' | 'WAREHOUSE_STAFF') {
  render(<CurrentUserContext.Provider value={{ userId: 'user', displayName: '人員', role }}>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <ShortDatedPage /></OwnerSessionContext.Provider></CurrentUserContext.Provider>);
}

describe('ShortDatedPage', () => {
  it('列出過期、已低於設定，以及幾天後會低於的庫存', async () => {
    open('OWNER_STAFF');
    const table = await screen.findByRole('table', { name: '快低於天數的庫存' });
    expect(within(table).getAllByRole('row').slice(1).map(row => within(row).getAllByRole('cell')[6]!.textContent))
      .toEqual(['已過期', '已低於設定', '4 天後低於設定', '1 天後過期']);
    expect(within(table).getAllByRole('row')[2]).toHaveTextContent('鮮奶・一公升北部倉一號儲位2027-01-2019 天至少剩 30 天');
  });

  it('貨主同意照出：要寫原因，只送出畫面上的那幾批，之後重新讀取', async () => {
    const accept = vi.spyOn(outbound, 'acceptShortDatedGoods').mockResolvedValue({ shipmentId: 'shipment-1', changed: true });
    open('OWNER_STAFF');
    const user = userEvent.setup();
    await user.click(await screen.findByRole('button', { name: '照出 SO-1' }));
    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveTextContent('效期 2027-01-20，今天出貨至少要到 2027-01-31');
    await user.click(within(dialog).getByRole('button', { name: '同意照出' }));
    expect(accept).not.toHaveBeenCalled();

    vi.mocked(outbound.listShortDatedShipments).mockResolvedValue([]);
    await user.type(within(dialog).getByLabelText('原因'), '客戶說可以');
    await user.click(within(dialog).getByRole('button', { name: '同意照出' }));
    expect(accept).toHaveBeenCalledWith(SHIPMENT, '客戶說可以');
    expect(await screen.findByText('SO-1 已同意照出，倉庫可以上車了。')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByText('沒有要決定的出貨單。')).toBeInTheDocument());
  });

  it('倉庫人員看得到，但不能替貨主同意', async () => {
    open('WAREHOUSE_STAFF');
    expect(await screen.findByText(/只有貨主人員能決定/)).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '照出 SO-1' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '取消訂單 SO-1' })).toBeInTheDocument();
  });

  it('上車被擋下時說明要誰決定', () => {
    expect(loadingProblemMessage({ type: 'SHORT_DATED', skuCode: 'MILK-1L', expected: null, actual: null, trackingNo: null,
      expiryDate: '2027-01-20', requiredExpiryDate: '2027-01-31' })).toContain('今天出貨至少要到 2027-01-31。等貨主');
  });
});
