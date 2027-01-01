import { OwnerSessionContext } from '../owner/OwnerSession';
import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { ProductsPage } from './ProductsPage';

const OWNER_A = {
  ownerId: '00000000-0000-0000-0000-000000000001',
  code: 'OWNER-A',
  name: '甲貨主',
};
const OWNER_B = {
  ownerId: '00000000-0000-0000-0000-000000000002',
  code: 'OWNER-B',
  name: '乙貨主',
};
const FACILITY_ID = '00000000-0000-0000-0000-000000000011';

describe('ProductsPage', () => {
  beforeEach(() => {
    Object.defineProperty(HTMLDialogElement.prototype, 'showModal', { configurable: true, value: function (this: HTMLDialogElement) { this.setAttribute('open', ''); } });
    Object.defineProperty(HTMLDialogElement.prototype, 'close', { configurable: true, value: function (this: HTMLDialogElement) { this.removeAttribute('open'); } });
    vi.spyOn(client, 'listOwners').mockResolvedValue([OWNER_A, OWNER_B]);
    vi.spyOn(client, 'listFacilities').mockImplementation(async (ownerId) =>
      ownerId === OWNER_A.ownerId
        ? [{ facilityId: FACILITY_ID, code: 'WH-NORTH', name: '北部倉' }]
        : [],
    );
    vi.spyOn(client, 'listStockLocations').mockResolvedValue([
      {
        locationId: '00000000-0000-0000-0000-000000000021',
        facilityId: FACILITY_ID,
        code: 'WH-NORTH/STOCK',
        name: '北部倉庫存區',
      },
    ]);
    vi.spyOn(client, 'listProducts').mockImplementation(async (ownerId) => [
      {
        productId: `product-${ownerId}`,
        ownerId,
        productCode: 'P-TEA',
        name: ownerId === OWNER_A.ownerId ? '烏龍茶' : '麥茶',
        temperatureZone: 'AMBIENT', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 0,
      },
    ]);
    vi.spyOn(client, 'listSkus').mockImplementation(async (ownerId) => [
      {
        skuId: `sku-${ownerId}`,
        ownerId,
        productCode: 'P-TEA',
        skuCode: ownerId === OWNER_A.ownerId ? 'TEA-500' : 'BARLEY-600',
        specName: ownerId === OWNER_A.ownerId ? '500ml 六入' : '600ml',
        weightGram: ownerId === OWNER_A.ownerId ? 3120 : 620,
        barcode: ownerId === OWNER_A.ownerId ? '4710001000017' : null,
      },
    ]);
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('顯示目前貨主的商品與 SKU；沒有維護權限時不顯示新增與修改', async () => {
    render(<ProductsPage />);

    expect(await screen.findByRole('heading', { name: '甲貨主的商品' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '新增商品' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /修改/ })).not.toBeInTheDocument();
    expect(screen.getByText('要填效期')).toBeInTheDocument();
    expect(screen.getByText('烏龍茶')).toBeInTheDocument();
    expect(screen.getByText('TEA-500')).toBeInTheDocument();
  });

  it('切換貨主後不混入另一貨主的同層主檔', async () => {
    const view = (owner: typeof OWNER_A) => <OwnerSessionContext.Provider value={{ owners: [OWNER_A, OWNER_B], owner, loading: false, error: null, retry: () => {} }}><ProductsPage /></OwnerSessionContext.Provider>;
    const { rerender } = render(view(OWNER_A));
    await screen.findByRole('heading', { name: '甲貨主的商品' });
    rerender(view(OWNER_B));
    await screen.findByRole('heading', { name: '乙貨主的商品' });
    expect(screen.queryByRole('combobox')).not.toBeInTheDocument();

    expect(screen.getByRole('heading', { name: '乙貨主的商品' })).toBeInTheDocument();
    expect(screen.getByText('麥茶')).toBeInTheDocument();
    expect(screen.getByText('BARLEY-600')).toBeInTheDocument();
    expect(screen.queryByText('烏龍茶')).not.toBeInTheDocument();
    expect(screen.queryByText('TEA-500')).not.toBeInTheDocument();
  });

  it('可以用 SKU 規格篩選，並只留下命中的 SKU', async () => {
    render(<ProductsPage />);
    const user = userEvent.setup();
    await screen.findByText('TEA-500');

    await user.type(screen.getByLabelText('篩選商品 / SKU'), '六入');

    const table = screen.getByRole('table');
    await waitFor(() => expect(within(table).getByText('TEA-500')).toBeInTheDocument());
    expect(screen.getByText('500ml 六入')).toBeInTheDocument();
  });

  it('新增沒有效期的商品：溫層與是否有效期必須自己選，送出後重新載入', async () => {
    const create = vi.spyOn(client, 'createProduct').mockResolvedValue({
      productId: 'p', ownerId: OWNER_A.ownerId, productCode: 'P-CUP', name: '馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: false, recountDifferenceLimit: null, minRemainingDays: 0,
    });
    render(<ProductsPage />, { wrapper: AsWarehouseStaff });
    const user = userEvent.setup();
    await screen.findByText('TEA-500');
    const loads = vi.mocked(client.listProducts).mock.calls.length;

    await user.click(screen.getByRole('button', { name: '新增商品' }));
    const dialog = screen.getByRole('dialog', { name: '新增商品' });
    await user.type(within(dialog).getByLabelText(/商品編碼/), 'P-CUP');
    await user.type(within(dialog).getByLabelText('品名'), '馬克杯');
    await user.type(within(dialog).getByLabelText(/^規格編碼/), 'CUP-RED');
    await user.type(within(dialog).getByLabelText('規格名稱'), '紅色');
    await user.type(within(dialog).getByLabelText('重量（公克）'), '350');
    expect(within(dialog).getByRole('button', { name: '送出' })).toBeDisabled();
    await user.click(within(dialog).getByRole('combobox', { name: '溫層' }));
    await user.click(within(dialog).getByRole('option', { name: '常溫' }));
    await user.click(within(dialog).getByRole('combobox', { name: '是否有效期' }));
    await user.click(within(dialog).getByRole('option', { name: /沒有/ }));
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenCalledWith(OWNER_A.ownerId, {
      productCode: 'P-CUP', name: '馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: false, recountDifferenceLimit: null, minRemainingDays: 0,
      skus: [{ skuCode: 'CUP-RED', specName: '紅色', weightGram: 350, barcode: null }],
    });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    await waitFor(() => expect(vi.mocked(client.listProducts).mock.calls.length).toBeGreaterThan(loads));
  });

  it('有效期的商品可以改出貨時至少剩幾天', async () => {
    const update = vi.spyOn(client, 'updateProduct').mockResolvedValue({
      productId: 'p', ownerId: OWNER_A.ownerId, productCode: 'P-TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 30,
    });
    render(<ProductsPage />, { wrapper: AsWarehouseStaff });
    const user = userEvent.setup();
    await screen.findByText('TEA-500');

    await user.click(screen.getAllByRole('button', { name: '修改商品 P-TEA' })[0]!);
    const dialog = screen.getByRole('dialog');
    const days = within(dialog).getByLabelText(/^出貨時至少剩幾天/);
    await user.clear(days);
    await user.type(days, '30');
    await user.type(within(dialog).getByLabelText('修改原因'), '通路要求');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(update).toHaveBeenCalledWith(OWNER_A.ownerId, 'P-TEA',
      expect.objectContaining({ hasExpiryDate: true, minRemainingDays: 30, reason: '通路要求' }));
  });

  it('修改必須填原因；被擋下時以中文說明並保留輸入', async () => {
    const update = vi.spyOn(client, 'updateProduct')
      .mockRejectedValue(new client.ApiError(422, '{"code":"CATALOG_EXPIRY_SETTING_IN_USE"}'));
    render(<ProductsPage />, { wrapper: AsWarehouseStaff });
    const user = userEvent.setup();
    await screen.findByText('TEA-500');

    await user.click(screen.getAllByRole('button', { name: '修改商品 P-TEA' })[0]!);
    const dialog = screen.getByRole('dialog');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).not.toHaveBeenCalled();
    await user.type(within(dialog).getByLabelText('修改原因'), '選錯');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(await within(dialog).findByRole('alert')).toHaveTextContent('已經上架過，不能再改是否有效期');
    expect(within(dialog).getByLabelText('修改原因')).toHaveValue('選錯');
  });

  it('條碼可不填；修改規格時可以補上或清除，沒有條碼的規格顯示為空', async () => {
    const update = vi.spyOn(client, 'updateSku').mockResolvedValue({
      skuId: 'sku', ownerId: OWNER_A.ownerId, productCode: 'P-TEA', skuCode: 'TEA-500', specName: '500ml 六入', weightGram: 3120, barcode: null,
    });
    render(<ProductsPage />, { wrapper: AsWarehouseStaff });
    const user = userEvent.setup();
    expect(await screen.findByText('4710001000017')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '修改規格 TEA-500' }));
    const dialog = screen.getByRole('dialog');
    expect(within(dialog).getByLabelText(/條碼/)).toHaveValue('4710001000017');
    await user.clear(within(dialog).getByLabelText(/條碼/));
    await user.type(within(dialog).getByLabelText('修改原因'), '標籤撕掉了');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(update).toHaveBeenCalledWith(OWNER_A.ownerId, 'P-TEA', 'TEA-500', {
      specName: '500ml 六入', weightGram: 3120, barcode: null, reason: '標籤撕掉了',
    });
  });

  it('異動紀錄列出誰、改前、改後與原因', async () => {
    vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
    vi.spyOn(client, 'listProductRecords').mockResolvedValue([{
      type: 'SKU_UPDATED', at: '2026-12-27T02:00:00Z', userId: 'user', skuCode: 'TEA-500', reason: '重新秤重',
      changes: [{ field: 'WEIGHT_GRAM', before: '3120', after: '3150' }, { field: 'BARCODE', before: '4710001000017', after: null }],
    }, {
      type: 'SKU_ADDED', at: '2026-12-26T02:00:00Z', userId: 'user', skuCode: 'TEA-500', reason: null,
      changes: [{ field: 'SPEC_NAME', before: null, after: '500ml 六入' }],
    }]);
    render(<ProductsPage />, { wrapper: AsWarehouseStaff });
    const user = userEvent.setup();
    await screen.findByText('TEA-500');

    await user.click(screen.getAllByRole('button', { name: 'P-TEA 的異動紀錄' })[0]!);

    const records = await screen.findByRole('list', { name: '異動紀錄' });
    expect(records).toHaveTextContent('修改規格 TEA-500');
    await waitFor(() => expect(records).toHaveTextContent('倉庫人員'));
    expect(records).toHaveTextContent('重量：3,120 g → 3,150 g');
    expect(records).toHaveTextContent('條碼：4710001000017 → 無');
    expect(records).toHaveTextContent('規格名稱：500ml 六入');
    expect(records).not.toHaveTextContent('無 → 500ml 六入');
    expect(records).toHaveTextContent('原因：重新秤重');
  });
});
