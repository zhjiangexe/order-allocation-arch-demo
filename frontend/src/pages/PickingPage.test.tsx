import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as outbound from '../api/outbound';
import type { PickTask, PickingWork } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { PickingPage } from './PickingPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };
const FACILITY = { facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' };

function task(overrides: Partial<PickTask> = {}): PickTask {
  return { pickTaskId: 'task-1', skuCode: 'TEA-01', sourceLocationId: 'location-a', requestedQuantity: 5, expiryDate: null, mixedExpiry: false,
    pickedQuantity: 0, status: 'PENDING', confirmedAt: null, pickedBy: null, unscannableReason: null,
    shortageReason: null, shortageStatus: null, ...overrides };
}

function work(overrides: Partial<PickingWork> = {}): PickingWork {
  return { pickingWorkId: 'work-1', shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: OWNER.ownerId,
    facilityId: FACILITY.facilityId, dispatchBy: '2099-01-02T08:00:00Z', status: 'IN_PROGRESS', pickerId: 'user',
    startedAt: '2026-12-31T03:00:00Z', holdingPlace: null, stoppedByCancellation: false,
    // 刻意不照儲位順序給：畫面要自己排。
    pickTasks: [task({ pickTaskId: 'task-2', skuCode: 'CUP-01', sourceLocationId: 'location-b', requestedQuantity: 2 }), task()], ...overrides };
}

const picked = (pickTask: PickTask): PickTask =>
  ({ ...pickTask, status: 'PICKED', pickedQuantity: pickTask.requestedQuantity, confirmedAt: '2026-12-31T03:05:00Z', pickedBy: 'user' });

beforeEach(() => {
  vi.restoreAllMocks();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([FACILITY]);
  vi.spyOn(client, 'listFacilities').mockResolvedValue([FACILITY]);
  vi.spyOn(client, 'listStockLocations').mockResolvedValue([
    { locationId: 'location-b', facilityId: FACILITY.facilityId, code: 'B-01', name: 'B 區 1' },
    { locationId: 'location-a', facilityId: FACILITY.facilityId, code: 'A-01', name: 'A 區 1' },
  ]);
  vi.spyOn(client, 'listProducts').mockResolvedValue([
    { productId: 'product-1', ownerId: OWNER.ownerId, productCode: 'TEA', name: '烏龍茶', temperatureZone: 'AMBIENT', hasExpiryDate: true, recountDifferenceLimit: null, minRemainingDays: 0 }]);
  vi.spyOn(client, 'listSkus').mockResolvedValue([
    { skuId: 'sku-1', ownerId: OWNER.ownerId, skuCode: 'TEA-01', productCode: 'TEA', specName: '罐裝', weightGram: 300, barcode: '4710000000017' },
    { skuId: 'sku-2', ownerId: OWNER.ownerId, skuCode: 'CUP-01', productCode: 'TEA', specName: '茶杯', weightGram: 200, barcode: null },
  ]);
  vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
  vi.spyOn(outbound, 'getCurrentPickingWork').mockResolvedValue(null);
});

function open() {
  render(<MemoryRouter><AsWarehouseStaff><OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
    <PickingPage /></OwnerSessionContext.Provider></AsWarehouseStaff></MemoryRouter>);
}

const nextTask = () => screen.findByRole('group', { name: '下一筆' });

describe('PickingPage', () => {
  it('手上沒有單時按開始揀貨領一張；沒有可以揀的單會說明', async () => {
    const user = userEvent.setup();
    const start = vi.spyOn(outbound, 'startPicking').mockResolvedValueOnce(null).mockResolvedValueOnce(work());
    open();
    await user.click(await screen.findByRole('button', { name: '開始揀貨' }));
    expect(await screen.findByText('現在沒有可以揀的出貨單。主管放行以後再按一次。')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '開始揀貨' }));
    expect(await screen.findByRole('heading', { name: 'SO-1' })).toBeInTheDocument();
    expect(start).toHaveBeenCalledWith('facility-1');
    expect(screen.getByText('已揀 0／2 筆')).toBeInTheDocument();
    expect(screen.getByText('甲貨主')).toBeInTheDocument();
  });

  it('重新整理後找回手上的那一張，並照儲位順序帶著走', async () => {
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(work());
    open();
    await waitFor(async () => expect(await nextTask()).toHaveTextContent('到儲位 A-01，拿 烏龍茶 罐裝（TEA-01） 5 件'));
    const rows = within(screen.getByRole('table', { name: '這張單要揀的貨' })).getAllByRole('row').slice(1);
    expect(rows.map(row => within(row).getAllByRole('cell')[0]!.textContent)).toEqual(['A-01', 'B-01']);
    expect(outbound.getCurrentPickingWork).toHaveBeenCalledWith('facility-1', expect.any(AbortSignal));
  });

  it('掃儲位代碼與商品條碼後確認；掃錯時顯示原因並留在同一筆', async () => {
    const user = userEvent.setup();
    const first = work();
    const afterFirst = work({ pickTasks: [first.pickTasks[0]!, picked(first.pickTasks[1]!)] });
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(first);
    const confirm = vi.spyOn(outbound, 'confirmPick')
      .mockRejectedValueOnce(new ApiError(422, JSON.stringify({ code: 'OUTBOUND_PICKING_WRONG_SKU' })))
      .mockResolvedValueOnce(afterFirst);
    open();
    const form = await nextTask();
    // 掃碼槍掃完會送出 Enter：掃完儲位跳到商品，不會只掃一個就送出。
    await user.type(within(form).getByLabelText('掃儲位'), 'a-01{Enter}');
    expect(within(form).getByLabelText(/^掃商品/)).toHaveFocus();
    expect(confirm).not.toHaveBeenCalled();
    await user.keyboard('CUP-01{Enter}');
    expect(await within(form).findByRole('alert')).toHaveTextContent('掃到的不是這一筆要拿的商品');
    expect(confirm).toHaveBeenLastCalledWith('task-1', { quantity: 5, scannedLocationId: 'location-a', scannedSkuCode: 'CUP-01' });

    await user.clear(within(form).getByLabelText(/^掃商品/));
    await user.type(within(form).getByLabelText(/^掃商品/), '4710000000017{Enter}');
    await waitFor(async () => expect(await nextTask()).toHaveTextContent('到儲位 B-01，拿 烏龍茶 茶杯（CUP-01） 2 件'));
    expect(confirm).toHaveBeenLastCalledWith('task-1', { quantity: 5, scannedLocationId: 'location-a', scannedSkuCode: 'TEA-01' });
    expect(screen.getByText('已揀 1／2 筆')).toBeInTheDocument();
    await waitFor(() => expect(screen.getByRole('table', { name: '這張單要揀的貨' })).toHaveTextContent('倉庫人員'));
  });

  it('掃到這座倉庫沒有的儲位時不送出', async () => {
    const user = userEvent.setup();
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(work());
    const confirm = vi.spyOn(outbound, 'confirmPick');
    open();
    const form = await nextTask();
    await user.type(within(form).getByLabelText('掃儲位'), 'Z-99');
    await user.type(within(form).getByLabelText(/^掃商品/), 'TEA-01');
    await user.click(within(form).getByRole('button', { name: '確認揀貨' }));
    expect(await within(form).findByRole('alert')).toHaveTextContent('這座倉庫沒有儲位「Z-99」');
    expect(confirm).not.toHaveBeenCalled();
  });

  it('同儲位有不同效期時要確認效期；無法掃描時寫原因就能確認；最後一筆揀完可以領下一張', async () => {
    const user = userEvent.setup();
    const only = task({ expiryDate: '2027-06-30', mixedExpiry: true });
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(work({ pickTasks: [only] }));
    const confirm = vi.spyOn(outbound, 'confirmPick').mockResolvedValue(work({
      status: 'COMPLETED', pickTasks: [{ ...picked(only), unscannableReason: '標籤破損' }] }));
    const start = vi.spyOn(outbound, 'startPicking').mockResolvedValue(null);
    open();
    const form = await nextTask();
    expect(form).toHaveTextContent('這個儲位同一個商品有不同效期');
    await user.click(within(form).getByRole('checkbox', { name: /我確認拿的是效期 2027-06-30 的貨/ }));
    await user.click(within(form).getByRole('checkbox', { name: /無法掃描/ }));
    await user.type(within(form).getByLabelText('無法掃描的原因'), '標籤破損');
    await user.click(within(form).getByRole('button', { name: '確認揀貨' }));

    expect(await screen.findByText('SO-1 揀完了。')).toBeInTheDocument();
    expect(confirm).toHaveBeenCalledWith('task-1', {
      quantity: 5, expiryConfirmed: true, confirmedExpiryDate: '2027-06-30', unscannableReason: '標籤破損' });
    expect(screen.queryByRole('group', { name: '下一筆' })).not.toBeInTheDocument();
    expect(screen.getByRole('table', { name: '這張單要揀的貨' })).toHaveTextContent('已揀（沒有掃描）');
    await user.click(screen.getByRole('button', { name: '領下一張' }));
    await waitFor(() => expect(start).toHaveBeenCalled());
    expect(await screen.findByRole('heading', { name: '手上沒有揀貨工作' })).toBeInTheDocument();
  });

  it('儲位是空的：填 0 並選找不到，不用掃商品；等系統找到別格就接著揀', async () => {
    const user = userEvent.setup();
    const only = task({ mixedExpiry: true, expiryDate: '2027-06-30' });
    const short = { ...only, status: 'SHORT_PICKED' as const, confirmedAt: '2026-12-31T03:05:00Z', pickedBy: 'user', shortageReason: 'NOT_FOUND' as const };
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValueOnce(work({ pickTasks: [only] }))
      .mockResolvedValue(work({ pickTasks: [{ ...short, shortageStatus: 'REASSIGNED' }, task({ pickTaskId: 'task-9', sourceLocationId: 'location-b' })] }));
    const confirm = vi.spyOn(outbound, 'confirmPick').mockResolvedValue(work({ pickTasks: [{ ...short, shortageStatus: 'FINDING' }] }));
    open();
    const form = await nextTask();
    await user.type(within(form).getByLabelText('掃儲位'), 'A-01');
    await user.clear(within(form).getByLabelText('實際拿到的數量'));
    await user.type(within(form).getByLabelText('實際拿到的數量'), '0');
    await user.click(within(form).getByRole('radio', { name: '儲位上找不到' }));
    await user.click(within(form).getByRole('button', { name: '確認揀貨' }));

    expect(confirm).toHaveBeenCalledWith('task-1', { quantity: 0, scannedLocationId: 'location-a', shortageReason: 'NOT_FOUND' });
    expect(await screen.findByText('正在找別的儲位有沒有貨，請稍等…')).toBeInTheDocument();
    await waitFor(async () => expect(await nextTask()).toHaveTextContent('到儲位 B-01'), { timeout: 4000 });
    expect(screen.getByRole('table', { name: '這張單要揀的貨' })).toHaveTextContent('拿到 0 件，找不到 5 件，改從別格拿');
  });

  it('別格也沒有貨：填已揀的貨放在哪裡後停下，可以領下一張', async () => {
    const user = userEvent.setup();
    const short = { ...picked(task()), status: 'SHORT_PICKED' as const, pickedQuantity: 3, shortageReason: 'DAMAGED' as const, shortageStatus: 'WAITING_FOR_STOCK' as const };
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(work({ pickTasks: [short] }));
    const pause = vi.spyOn(outbound, 'pausePicking').mockResolvedValue({ pickingWorkId: 'work-1', changed: true });
    open();
    const form = await screen.findByRole('group', { name: '別的儲位也沒有貨' });
    await waitFor(() => expect(form).toHaveTextContent('還缺 烏龍茶 罐裝（TEA-01） 2 件'));
    await user.type(within(form).getByLabelText('已揀的貨放在哪裡'), ' 暫放架 3 ');
    await user.click(within(form).getByRole('button', { name: '放好了，先停下' }));

    expect(await screen.findByText(/SO-1 已停下來等補貨/)).toBeInTheDocument();
    expect(pause).toHaveBeenCalledWith('work-1', '暫放架 3');
    expect(screen.getByRole('button', { name: '開始揀貨' })).toBeEnabled();
  });

  it('補到貨後接著揀：指出先前的貨放在哪裡，揀完提醒一起拿走', async () => {
    const user = userEvent.setup();
    const resumed = work({ holdingPlace: '暫放架 3', pickTasks: [task()] });
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(resumed);
    vi.spyOn(outbound, 'confirmPick').mockResolvedValue(work({ status: 'COMPLETED', pickTasks: [picked(task())] }));
    open();
    expect(await screen.findByText(/先前揀好的貨放在「暫放架 3」/)).toBeInTheDocument();
    const form = await nextTask();
    await user.type(within(form).getByLabelText('掃儲位'), 'A-01');
    await user.type(within(form).getByLabelText(/^掃商品/), 'TEA-01{Enter}');
    expect(await screen.findByText(/別忘了先前揀好的貨放在「暫放架 3」/)).toBeInTheDocument();
  });

  it('訂單取消後要求停止揀貨，不再顯示確認欄位', async () => {
    vi.mocked(outbound.getCurrentPickingWork).mockResolvedValue(work({ stoppedByCancellation: true }));
    open();
    expect(await screen.findByText(/這張訂單已經取消，請停止揀貨/)).toBeInTheDocument();
    expect(screen.getByRole('link', { name: '「放回」' })).toHaveAttribute('href', '/putback');
    expect(screen.getByRole('button', { name: '領下一張' })).toBeEnabled();
    expect(screen.queryByRole('group', { name: '下一筆' })).not.toBeInTheDocument();
  });
});
