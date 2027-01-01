import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as outbound from '../api/outbound';
import type { Carton, Packing } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { CartonLabelsPage } from './CartonLabelsPage';
import { PackingWorkPage } from './PackingWorkPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };

function carton(overrides: Partial<Carton> = {}): Carton {
  return { cartonId: 'carton-1', cartonNo: 'CTN0000000001', status: 'PACKED', sequenceNo: 1, cartonCount: 1, trackingNo: null,
    weightGrams: null, packedAt: '2026-12-31T03:00:00Z', packedBy: 'user', lines: [{ skuCode: 'TEA-01', quantity: 12 }], ...overrides };
}

function packing(overrides: Partial<Packing> = {}): Packing {
  return { shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: OWNER.ownerId, facilityId: 'facility-1',
    dispatchBy: '2099-01-02T08:00:00Z', deliveryMethod: 'CARRIER', carrierId: 'carrier-1', shipToZone: '100', shipToAddress: '台北市測試路 1 號',
    shipmentStatus: 'PACKING', stoppedByCancellation: false, status: 'IN_PROGRESS', startedAt: '2026-12-31T02:00:00Z', startedBy: 'user',
    completedAt: null, completedBy: null, weightRequired: true, sharedTrackingNoAllowed: false,
    lines: [{ skuCode: 'TEA-01', pickedQuantity: 960, packedQuantity: 0 }], cartons: [],
    problems: [{ type: 'QUANTITY_MISMATCH', skuCode: 'TEA-01', pickedQuantity: 960, packedQuantity: 0, cartonNo: null, trackingNo: null }],
    ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(client, 'listFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'product-1', ownerId: OWNER.ownerId, productCode: 'TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: false, recountDifferenceLimit: null, minRemainingDays: 0 }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 'sku-1', ownerId: OWNER.ownerId, skuCode: 'TEA-01', productCode: 'TEA', specName: '罐裝', weightGram: 300, barcode: null }]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
  vi.spyOn(warehouseSetup, 'listCarriers').mockResolvedValue([
    { carrierId: 'carrier-1', code: 'SWIFT', name: '迅捷貨運', weightRequired: true, sharedTrackingNoAllowed: false, disabled: false }]);
});

function open(path = '/packing/shipment-1') {
  render(<AsWarehouseStaff><MemoryRouter initialEntries={[path]}>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <Routes>
        <Route path="/packing/:shipmentId" element={<PackingWorkPage />} />
        <Route path="/packing/:shipmentId/labels" element={<CartonLabelsPage />} />
      </Routes>
    </OwnerSessionContext.Provider></MemoryRouter></AsWarehouseStaff>);
}

const cartonRow = (cartonNo: string) => within(screen.getByRole('table', { name: '這張出貨單的箱子' })).getByText(cartonNo).closest('tr')!;

describe('PackingWorkPage', () => {
  it('還沒開始時看得到要裝的貨與收件資料，按開始包裝才能建箱', async () => {
    const user = userEvent.setup();
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(packing({ status: 'NOT_STARTED', shipmentStatus: 'PICKED', startedAt: null, startedBy: null, problems: [] }));
    const start = vi.spyOn(outbound, 'startPacking')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_PACKING_NOT_AWAITING_PACKING' })))
      .mockResolvedValueOnce(packing());
    open();
    expect(await screen.findByRole('heading', { name: 'SO-1' })).toBeInTheDocument();
    expect(screen.getByText('送到：100 台北市測試路 1 號')).toBeInTheDocument();
    expect(await screen.findByText('迅捷貨運（SWIFT）')).toBeInTheDocument();
    const lines = screen.getByRole('table', { name: '要裝的貨' });
    await waitFor(() => expect(lines).toHaveTextContent('烏龍茶 罐裝（TEA-01）960 件0 件960 件'));
    expect(screen.queryByRole('group', { name: '建箱' })).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '完成包裝' })).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '開始包裝' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('這張出貨單還沒揀完，或已經包裝完成');
    await user.click(screen.getByRole('button', { name: '開始包裝' }));
    expect(await screen.findByRole('group', { name: '建箱' })).toBeInTheDocument();
    expect(start).toHaveBeenCalledWith('shipment-1');
  });

  it('每箱 12 件一次建 80 箱；送出失敗後重送是同一次建箱，成功後表單換新', async () => {
    const user = userEvent.setup();
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(packing());
    const eighty = Array.from({ length: 80 }, (_, index) => carton({
      cartonId: `carton-${index + 1}`, cartonNo: `CTN${String(index + 1).padStart(10, '0')}`, sequenceNo: index + 1, cartonCount: 80 }));
    const pack = vi.spyOn(outbound, 'packCartons')
      .mockRejectedValueOnce(new ApiError(422, JSON.stringify({ code: 'OUTBOUND_PACKING_QUANTITY_EXCEEDS_PICKED' })))
      .mockResolvedValueOnce(packing({ lines: [{ skuCode: 'TEA-01', pickedQuantity: 960, packedQuantity: 960 }], cartons: eighty,
        problems: eighty.map(each => (
          { type: 'WEIGHT_MISSING' as const, skuCode: null, pickedQuantity: null, packedQuantity: null, cartonNo: each.cartonNo, trackingNo: null })) }));
    open();
    const form = await screen.findByRole('group', { name: '建箱' });
    const perCarton = await within(form).findByLabelText(/烏龍茶 罐裝（TEA-01） 每箱幾件/);
    expect(perCarton).toHaveValue(960);
    expect(within(form).getByText('這家物流商每箱要不同的單號；一次建好幾箱時請之後逐箱填')).toBeInTheDocument();
    await user.clear(perCarton);
    await user.type(perCarton, '12');
    await user.clear(within(form).getByLabelText('箱數'));
    await user.type(within(form).getByLabelText('箱數'), '80');
    await user.click(within(form).getByRole('button', { name: '建箱' }));
    expect(await within(form).findByRole('alert')).toHaveTextContent('裝箱的數量超過揀到的數量');
    await user.click(within(form).getByRole('button', { name: '建箱' }));

    expect(await screen.findByRole('heading', { name: '箱子 80 箱' })).toBeInTheDocument();
    expect(pack).toHaveBeenCalledTimes(2);
    expect(pack.mock.calls[1]![1]).toEqual({ requestId: pack.mock.calls[0]![1].requestId, cartonCount: 80, lines: [{ skuCode: 'TEA-01', quantity: 12 }] });
    expect(cartonRow('CTN0000000080')).toHaveTextContent('80／80');
    // 都裝完了就不再出現建箱表單；重量還沒填所以不能完成。
    expect(screen.queryByRole('group', { name: '建箱' })).not.toBeInTheDocument();
    expect(within(screen.getByRole('list', { name: '還不能完成的原因' })).getAllByRole('listitem').map(item => item.textContent)).toEqual([
      '還沒填重量，這家物流商要求每箱都填。80 箱：CTN0000000001、CTN0000000002、CTN0000000003、CTN0000000004、CTN0000000005 等']);
    expect(screen.getByRole('button', { name: '完成包裝' })).toBeDisabled();
    expect(screen.getByRole('link', { name: '列印箱號標籤' })).toHaveAttribute('href', '/packing/shipment-1/labels');
  });

  it('修改箱子的物流單號與重量（公斤換成公克送出），物流單號被別張單用掉時說明原因', async () => {
    const user = userEvent.setup();
    const before = packing({ lines: [{ skuCode: 'TEA-01', pickedQuantity: 12, packedQuantity: 12 }], cartons: [carton()],
      problems: [{ type: 'WEIGHT_MISSING', skuCode: null, pickedQuantity: null, packedQuantity: null, cartonNo: 'CTN0000000001', trackingNo: null }] });
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(before);
    const change = vi.spyOn(outbound, 'changeCartonShippingDetails')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_PACKING_TRACKING_NO_USED_BY_ANOTHER_SHIPMENT' })))
      .mockResolvedValueOnce({ ...before, cartons: [carton({ trackingNo: 'TRACK-2', weightGrams: 1250 })], problems: [] });
    const complete = vi.spyOn(outbound, 'completePacking').mockResolvedValue(
      { ...before, status: 'COMPLETED', shipmentStatus: 'PACKED', cartons: [carton({ trackingNo: 'TRACK-2', weightGrams: 1250 })], problems: [] });
    open();
    await screen.findByRole('heading', { name: '箱子 1 箱' });
    expect(cartonRow('CTN0000000001')).toHaveTextContent('1／1');
    await user.click(within(cartonRow('CTN0000000001')).getByRole('button', { name: '修改單號與重量' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('物流單號'), 'TRACK-1');
    await user.type(within(dialog).getByLabelText(/重量（公斤）/), '1.25');
    await user.click(within(dialog).getByRole('button', { name: '儲存' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('這個物流單號已經用在另一張出貨單');
    await user.clear(within(dialog).getByLabelText('物流單號'));
    await user.type(within(dialog).getByLabelText('物流單號'), 'TRACK-2');
    await user.click(within(dialog).getByRole('button', { name: '儲存' }));

    await waitFor(() => expect(cartonRow('CTN0000000001')).toHaveTextContent('TRACK-21.25 公斤'));
    expect(change).toHaveBeenLastCalledWith('shipment-1', 'carton-1', { trackingNo: 'TRACK-2', weightGrams: 1250 });
    expect(screen.getByText('數量都對了，可以完成。完成後不能再改箱子。')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '完成包裝' }));
    expect(await screen.findByText('SO-1 包裝完成，共 1 箱。')).toBeInTheDocument();
    expect(complete).toHaveBeenCalledWith('shipment-1');
    expect(screen.queryByRole('button', { name: /修改|移除|建箱/ })).not.toBeInTheDocument();
  });

  it('移除勾選的箱子要填原因；移除的箱子留在清單上，紀錄看得到誰移除、為什麼', async () => {
    const user = userEvent.setup();
    const second = carton({ cartonId: 'carton-2', cartonNo: 'CTN0000000002', sequenceNo: 2, cartonCount: 2 });
    const before = packing({ lines: [{ skuCode: 'TEA-01', pickedQuantity: 24, packedQuantity: 24 }],
      cartons: [carton({ cartonCount: 2 }), second], problems: [] });
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(before);
    const remove = vi.spyOn(outbound, 'removeCartons').mockResolvedValue({ ...before,
      lines: [{ skuCode: 'TEA-01', pickedQuantity: 24, packedQuantity: 12 }],
      cartons: [carton({ status: 'REMOVED', sequenceNo: null, cartonCount: 1 }), { ...second, sequenceNo: 1, cartonCount: 1 }] });
    vi.spyOn(outbound, 'listCartonRecords').mockResolvedValue([
      { type: 'PACKED', at: '2026-12-31T03:00:00Z', trackingNoBefore: null, weightGramsBefore: null, trackingNo: null, weightGrams: null, dockDoorCodeBefore: null, dockDoorCode: null, userId: 'user', reason: null },
      { type: 'SHIPPING_DETAILS_CHANGED', at: '2026-12-31T03:05:00Z', trackingNoBefore: null, weightGramsBefore: 1000, trackingNo: 'TRACK-1', weightGrams: 1250, dockDoorCodeBefore: null, dockDoorCode: null, userId: 'user', reason: null },
      { type: 'REMOVED', at: '2026-12-31T03:10:00Z', trackingNoBefore: null, weightGramsBefore: null, trackingNo: 'TRACK-1', weightGrams: 1250, dockDoorCodeBefore: null, dockDoorCode: null, userId: 'user', reason: '箱子破了' },
    ]);
    open();
    await screen.findByRole('heading', { name: '箱子 2 箱' });
    expect(screen.getByRole('button', { name: '移除勾選的 0 箱' })).toBeDisabled();
    await user.click(screen.getByRole('checkbox', { name: '勾選 CTN0000000001' }));
    await user.click(screen.getByRole('button', { name: '移除勾選的 1 箱' }));
    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveTextContent('1 箱：CTN0000000001');
    await user.type(within(dialog).getByLabelText('原因'), '箱子破了');
    await user.click(within(dialog).getByRole('button', { name: '移除' }));

    expect(await screen.findByRole('heading', { name: '箱子 1 箱' })).toBeInTheDocument();
    expect(remove).toHaveBeenCalledWith('shipment-1', ['carton-1'], '箱子破了');
    // 移除的箱子另外收著，展開才看得到。
    await user.click(screen.getByText('不再使用的箱子 1 箱'));
    const removedRow = within(screen.getByRole('table', { name: '不再使用的箱子' })).getByText('CTN0000000001').closest('tr')!;
    expect(removedRow).toHaveTextContent('已移除');
    expect(within(removedRow).queryByRole('checkbox')).not.toBeInTheDocument();
    expect(within(removedRow).queryByRole('button', { name: /修改/ })).not.toBeInTheDocument();
    expect(cartonRow('CTN0000000002')).toHaveTextContent('1／1');
    expect(await screen.findByRole('group', { name: '建箱' })).toBeInTheDocument();

    await user.click(within(removedRow).getByRole('button', { name: '紀錄' }));
    const records = await screen.findByRole('list', { name: '箱子紀錄' });
    expect(records).toHaveTextContent('建箱');
    expect(records).toHaveTextContent('物流單號：未填 → TRACK-1');
    expect(records).toHaveTextContent('重量：1 公斤 → 1.25 公斤');
    expect(records).toHaveTextContent('移除箱子');
    expect(records).toHaveTextContent('原因：箱子破了');
    expect(outbound.listCartonRecords).toHaveBeenCalledWith('carton-1', expect.any(AbortSignal));
  });

  it('訂單取消後不能再包，自己的車不顯示物流單號', async () => {
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(packing({ stoppedByCancellation: true, deliveryMethod: 'OWN_FLEET', carrierId: null,
      weightRequired: false, sharedTrackingNoAllowed: true, cartons: [carton()] }));
    open();
    expect(await screen.findByText(/這張訂單已經取消，請停止包裝/)).toBeInTheDocument();
    expect(screen.getByText('訂單已取消')).toBeInTheDocument();
    expect(screen.queryByRole('group', { name: '建箱' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '完成包裝' })).toBeDisabled();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
    expect(within(screen.getByRole('table', { name: '這張出貨單的箱子' })).queryByText('物流單號')).not.toBeInTheDocument();
  });

  it('載入失敗時可以重試', async () => {
    const user = userEvent.setup();
    const get = vi.spyOn(outbound, 'getPacking')
      .mockRejectedValueOnce(new ApiError(404, JSON.stringify({ code: 'SHIPMENT_NOT_FOUND' })))
      .mockResolvedValueOnce(packing());
    open();
    await user.click(await screen.findByRole('button', { name: '重試' }));
    expect(await screen.findByRole('heading', { name: 'SO-1' })).toBeInTheDocument();
    expect(get).toHaveBeenCalledTimes(2);
  });
});

describe('CartonLabelsPage', () => {
  it('一箱一張標籤：箱號、第幾箱／共幾箱、訂單與收件資料；移除的箱子不印', async () => {
    const user = userEvent.setup();
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined);
    vi.spyOn(outbound, 'getPacking').mockResolvedValue(packing({ cartons: [
      carton({ cartonCount: 2, trackingNo: 'TRACK-1' }),
      carton({ cartonId: 'carton-2', cartonNo: 'CTN0000000002', status: 'REMOVED', sequenceNo: null, cartonCount: 2 }),
      carton({ cartonId: 'carton-3', cartonNo: 'CTN0000000003', sequenceNo: 2, cartonCount: 2 }),
    ] }));
    open('/packing/shipment-1/labels');
    const first = await screen.findByRole('article', { name: '箱號標籤 CTN0000000001' });
    expect(first).toHaveTextContent('第 1 箱／共 2 箱');
    expect(first).toHaveTextContent('訂單：SO-1');
    expect(first).toHaveTextContent('貨主：甲貨主');
    expect(first).toHaveTextContent('物流單號：TRACK-1');
    expect(first).toHaveTextContent('送到：100 台北市測試路 1 號');
    await waitFor(() => expect(first).toHaveTextContent('怎麼送：迅捷貨運（SWIFT）'));
    expect(screen.getByRole('article', { name: '箱號標籤 CTN0000000003' })).toHaveTextContent('第 2 箱／共 2 箱');
    expect(screen.queryByRole('article', { name: '箱號標籤 CTN0000000002' })).not.toBeInTheDocument();
    expect(screen.getByText(/還沒完成包裝/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '回到包裝' })).toHaveAttribute('href', '/packing/shipment-1');
    await user.click(screen.getByRole('button', { name: '列印' }));
    expect(print).toHaveBeenCalledOnce();
  });
});
