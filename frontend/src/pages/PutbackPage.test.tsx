import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as outbound from '../api/outbound';
import type { PutbackLine, PutbackWork } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { PutbackPage } from './PutbackPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };
const FACILITY = { facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' };

function line(overrides: Partial<PutbackLine> = {}): PutbackLine {
  return { pickTaskId: 'task-1', skuCode: 'TEA-01', sourceLocationId: 'location-a', expiryDate: null, pickedQuantity: 5,
    foundQuantity: null, putBackQuantity: 0, unreturnedQuantity: 0, pickedBy: 'user', pickedAt: '2026-12-31T03:00:00Z', ...overrides };
}

function work(overrides: Partial<PutbackWork> = {}): PutbackWork {
  return { putbackWorkId: 'putback-1', shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: OWNER.ownerId,
    facilityId: FACILITY.facilityId, status: 'FINDING', cancellationRequestedAt: '2026-12-31T04:00:00Z', cancellationReason: '客戶取消', holdingPlace: null,
    lines: [line()], cartons: [], ...overrides };
}

const found = (overrides: Partial<PutbackLine> = {}) => work({ status: 'PUTTING_BACK', lines: [line({ foundQuantity: 5, ...overrides })] });

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([FACILITY]);
  vi.spyOn(client, 'listFacilities').mockResolvedValue([FACILITY]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([
    { locationId: 'location-a', facilityId: FACILITY.facilityId, code: 'A-01', name: 'A 區 1' },
    { locationId: 'location-b', facilityId: FACILITY.facilityId, code: 'B-01', name: 'B 區 1' },
  ]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'product-1', ownerId: OWNER.ownerId, productCode: 'TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: false, recountDifferenceLimit: null, minRemainingDays: 0 }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 'sku-1', ownerId: OWNER.ownerId, skuCode: 'TEA-01', productCode: 'TEA', specName: '罐裝', weightGram: 300, barcode: '4710000000017' }]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
});

async function open(works: PutbackWork[]) {
  vi.spyOn(outbound, 'listPutbackWorks').mockResolvedValue(works);
  render(<AsWarehouseStaff><OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
    <PutbackPage /></OwnerSessionContext.Provider></AsWarehouseStaff>);
  if (works.length > 0) await userEvent.click(await screen.findByRole('button', { name: `處理 ${works[0]!.externalOrderNo}` }));
}

describe('PutbackPage', () => {
  it('沒有要放回的貨時直接說明', async () => {
    await open([]);
    expect(await screen.findByText('沒有要放回的貨。')).toBeInTheDocument();
  });

  it('先告訴人貨在哪些箱子，找到後數量一樣就直接送出', async () => {
    const confirm = vi.spyOn(outbound, 'confirmGoodsFound').mockResolvedValue(found());
    await open([work({ cartons: [
      { cartonNo: 'CTN1', dockDoorCode: null, loaded: false }, { cartonNo: 'CTN2', dockDoorCode: 'D1', loaded: false },
      { cartonNo: 'CTN3', dockDoorCode: 'D1', loaded: true }] })]);

    expect(await screen.findByText(/CTN1（在包裝區）、CTN2（在門口 D1）、CTN3（已經搬上車）/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: '確認找到貨' }));

    expect(confirm).toHaveBeenCalledWith('putback-1', [{ pickTaskId: 'task-1', quantity: 5 }]);
    expect(await screen.findByText('把 烏龍茶 罐裝（TEA-01） 5 件放回 A-01')).toBeInTheDocument();
  });

  it('缺貨停下來過的單，指出已揀的貨放在哪裡', async () => {
    await open([work({ holdingPlace: '暫放架 3' })]);
    expect(await screen.findByText(/缺貨時先放在這裡/)).toHaveTextContent('暫放架 3');
  });

  it('找到的比揀走的少要寫原因', async () => {
    const confirm = vi.spyOn(outbound, 'confirmGoodsFound').mockResolvedValue(found({ foundQuantity: 4 }));
    await open([work()]);

    const quantity = await screen.findByRole('spinbutton', { name: '烏龍茶 罐裝（TEA-01） 找到的數量' });
    await userEvent.clear(quantity);
    await userEvent.type(quantity, '4');
    await userEvent.click(screen.getByRole('button', { name: '確認找到貨' }));
    expect(confirm).not.toHaveBeenCalled();
    await userEvent.type(screen.getByLabelText('烏龍茶 罐裝（TEA-01） 比揀走的少，原因'), '少一罐');
    await userEvent.click(screen.getByRole('button', { name: '確認找到貨' }));

    expect(confirm).toHaveBeenCalledWith('putback-1', [{ pickTaskId: 'task-1', quantity: 4, reason: '少一罐' }]);
  });

  it('掃條碼和儲位放回；放到別的儲位會提醒，失敗重送用同一個編號', async () => {
    const putBack = vi.spyOn(outbound, 'putBackGoods')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'DATA_CONFLICT' })))
      .mockResolvedValueOnce(work({ status: 'COMPLETED', lines: [line({ foundQuantity: 5, putBackQuantity: 5 })] }));
    await open([found()]);

    await userEvent.type(await screen.findByLabelText('掃商品'), '4710000000017{Enter}');
    expect(screen.getByLabelText('掃儲位')).toHaveFocus();
    await userEvent.type(screen.getByLabelText('掃儲位'), 'b-01');
    expect(screen.getByText(/這不是原來的儲位 A-01/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: '確認放回' }));
    expect(await screen.findByText(/資料剛被別人改過/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: '確認放回' }));

    expect(await screen.findByText(/SO-1 的貨都處理好了/)).toBeInTheDocument();
    expect(putBack.mock.calls[0]![1]).toMatchObject({ pickTaskId: 'task-1', locationId: 'location-b', scannedSkuCode: 'TEA-01', quantity: 5 });
    expect(putBack.mock.calls[1]).toEqual(putBack.mock.calls[0]);
  });

  it('這座倉庫沒有的儲位不送出；商品掃不了要寫原因', async () => {
    const putBack = vi.spyOn(outbound, 'putBackGoods').mockResolvedValue(found({ putBackQuantity: 2 }));
    await open([found()]);

    await userEvent.click(await screen.findByLabelText(/商品無法掃描/));
    await userEvent.type(screen.getByLabelText('無法掃描的原因'), '條碼破損');
    await userEvent.type(screen.getByLabelText('掃儲位'), 'Z-99');
    await userEvent.click(screen.getByRole('button', { name: '確認放回' }));
    expect(screen.getByText('這座倉庫沒有儲位「Z-99」，請再掃一次。')).toBeInTheDocument();
    expect(putBack).not.toHaveBeenCalled();

    await userEvent.clear(screen.getByLabelText('掃儲位'));
    await userEvent.type(screen.getByLabelText('掃儲位'), 'A-01');
    await userEvent.clear(screen.getByLabelText('數量'));
    await userEvent.type(screen.getByLabelText('數量'), '2');
    await userEvent.click(screen.getByRole('button', { name: '確認放回' }));

    await waitFor(() => expect(putBack).toHaveBeenCalledWith('putback-1',
      expect.objectContaining({ locationId: 'location-a', quantity: 2, unscannableReason: '條碼破損' })));
    expect(putBack.mock.calls[0]![1]).not.toHaveProperty('scannedSkuCode');
    expect(await screen.findByText('把 烏龍茶 罐裝（TEA-01） 3 件放回 A-01')).toBeInTheDocument();
  });

  it('放不回去的填數量和原因，處理完說明已列入複查', async () => {
    const report = vi.spyOn(outbound, 'reportUnreturnedGoods')
      .mockResolvedValue(work({ status: 'COMPLETED', lines: [line({ foundQuantity: 5, putBackQuantity: 4, unreturnedQuantity: 1 })] }));
    await open([found({ putBackQuantity: 4 })]);

    await userEvent.click(await screen.findByRole('button', { name: '放不回去' }));
    const dialog = screen.getByRole('dialog', { name: '放不回去' });
    await userEvent.type(within(dialog).getByLabelText('數量'), '1');
    await userEvent.type(within(dialog).getByLabelText('原因'), '罐子凹了');
    await userEvent.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(report).toHaveBeenCalledWith('putback-1', expect.objectContaining({ pickTaskId: 'task-1', quantity: 1, reason: '罐子凹了' }));
    expect(await screen.findByText(/已經列入「複查」/)).toBeInTheDocument();
  });
});
