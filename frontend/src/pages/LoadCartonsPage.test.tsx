import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as outbound from '../api/outbound';
import type { LoadedCarton, LoadingProblem, LoadShipment, OutboundLoad } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { selectOption } from '../test/selectOption';
import { LoadCartonsPage } from './LoadCartonsPage';

function shipment(overrides: Partial<LoadShipment> = {}): LoadShipment {
  return { shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: 'owner-1', status: 'STAGED', progress: 'AT_DOOR',
    dispatchBy: '2099-01-02T08:00:00Z', stagingRequired: true, cartonCount: 2, cartonsAtDoor: 2, cartonsLoaded: 0, occupiedDockDoorCodes: ['DOOR-1'], ...overrides };
}

function load(overrides: Partial<OutboundLoad> = {}): OutboundLoad {
  return { loadId: 'load-1', deliveryMethod: 'OWN_FLEET', carrierId: null, dockDoorId: 'door-1', dockDoorCode: 'DOOR-1',
    plannedDepartureAt: '2099-01-02T06:00:00Z', openedAt: '2026-12-31T01:00:00Z', openedBy: 'user',
    status: 'OPEN', loadingClosedAt: null, shipments: [shipment()], ...overrides };
}

function problem(overrides: Partial<LoadingProblem>): LoadingProblem {
  return { type: 'CANCELLED', skuCode: null, expected: null, actual: null, expiryDate: null, requiredExpiryDate: null, trackingNo: null, ...overrides };
}

function scanned(overrides: Partial<LoadedCarton> = {}): LoadedCarton {
  return { cartonNo: 'CTN0000000001', loaded: true, shipmentId: 'shipment-1', externalOrderNo: 'SO-1', sequenceNo: 1, cartonCount: 2, cartonsLoaded: 1, problems: [], ...overrides };
}

const loaded = shipment({ progress: 'LOADED', cartonsAtDoor: 0, cartonsLoaded: 2, occupiedDockDoorCodes: [] });

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(warehouseSetup, 'listCarriers').mockResolvedValue([]);
  vi.spyOn(warehouseSetup, 'listDockDoors').mockResolvedValue([]);
});

async function openLoad(user: ReturnType<typeof userEvent.setup>, ...loads: OutboundLoad[][]) {
  const list = vi.spyOn(outbound, 'listLoads');
  loads.slice(0, -1).forEach(each => list.mockResolvedValueOnce(each));
  list.mockResolvedValue(loads.at(-1)!);
  render(<AsWarehouseStaff><MemoryRouter><LoadCartonsPage /></MemoryRouter></AsWarehouseStaff>);
  await selectOption(user, await screen.findByRole('combobox', { name: '班車' }), 'load-1');
}

describe('LoadCartonsPage', () => {
  it('一箱一箱掃上車，清空箱號等下一箱；別班車的箱子說明原因', async () => {
    const user = userEvent.setup();
    const scan = vi.spyOn(outbound, 'loadCarton')
      .mockResolvedValueOnce(scanned())
      .mockResolvedValueOnce(scanned({ cartonNo: 'CTN0000000002', cartonsLoaded: 2 }))
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_LOADING_CARTON_NOT_ON_LOAD' })));
    await openLoad(user, [load()]);
    await user.type(screen.getByLabelText('箱號'), 'ctn0000000001{Enter}');
    expect(await screen.findByRole('status')).toHaveTextContent('SO-1 已上車 1／2 箱。');
    expect(scan).toHaveBeenCalledWith('facility-1', 'load-1', 'CTN0000000001');
    await waitFor(() => expect(screen.getByLabelText('箱號')).toHaveFocus());
    await user.keyboard('CTN0000000002{Enter}');
    expect(await screen.findByText('SO-1 的 2 箱都上車了。')).toBeInTheDocument();
    await user.keyboard('CTN0000000009{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('這一箱不是這班車的');
  });

  it('有問題的單不能上車，一次列出所有原因；整張移出要填原因', async () => {
    const user = userEvent.setup();
    vi.spyOn(outbound, 'loadCarton').mockResolvedValue(scanned({ loaded: false, cartonsLoaded: 0, problems: [
      problem({ type: 'EXPIRED', skuCode: 'MILK', expiryDate: '2026-12-01' }),
      problem({ type: 'QUANTITY_MISMATCH', skuCode: 'TEA', expected: 5, actual: 4 }),
      problem({ type: 'CARTONS_NOT_AT_DOOR', expected: 3, actual: 2 }),
    ] }));
    const remove = vi.spyOn(outbound, 'removeShipmentFromLoad').mockResolvedValue({ loadId: 'load-1', changed: true });
    await openLoad(user, [load()]);
    await user.type(screen.getByLabelText('箱號'), 'CTN0000000001{Enter}');
    const alert = await screen.findByRole('alert');
    expect(within(alert).getAllByRole('listitem').map(item => item.textContent)).toEqual([
      'MILK：效期 2026-12-01，已經過期。', 'TEA：揀到 5 件，箱子裡 4 件，數量不一樣。', '共 3 箱，只到了 2 箱。整張到齊才能上車。']);

    await user.click(screen.getByRole('button', { name: '移出 SO-1' }));
    await user.type(within(screen.getByRole('dialog')).getByLabelText('原因'), '少一箱');
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: '移出' }));
    expect(await screen.findByText('已把 SO-1 移出班車。')).toBeInTheDocument();
    expect(remove).toHaveBeenCalledWith('facility-1', 'load-1', 'shipment-1', '少一箱');
  });

  it('停止加箱被擋下時列出每張有問題的單，處理好再送一次；停止後不能再掃', async () => {
    const user = userEvent.setup();
    vi.spyOn(outbound, 'closeLoading')
      .mockResolvedValueOnce({ completed: false, shipments: [
        { shipmentId: 'shipment-2', externalOrderNo: 'SO-2', problems: [problem({ type: 'CARTONS_NOT_LOADED', expected: 2, actual: 1 })] },
        { shipmentId: 'shipment-3', externalOrderNo: 'SO-3', problems: [problem({ type: 'NOT_PACKED' })] }] })
      .mockResolvedValueOnce({ completed: true, shipments: [] });
    await openLoad(user, [load({ shipments: [loaded] })], [load({ status: 'LOADING_CLOSED', shipments: [loaded] })]);
    await user.click(screen.getByRole('button', { name: '停止加箱' }));
    const submit = within(screen.getByRole('dialog')).getByRole('button', { name: '停止加箱' });
    await user.click(submit);
    const alert = await screen.findByRole('alert');
    expect(alert).toHaveTextContent('有 2 張單要先處理');
    expect(alert).toHaveTextContent('SO-2共 2 箱，只有 1 箱在車上。');
    expect(alert).toHaveTextContent('SO-3還沒包裝完成。');
    await user.click(submit);
    expect(await screen.findByText(/^已停止加箱。/)).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByLabelText('箱號')).not.toBeInTheDocument());
    expect(screen.getByRole('link', { name: '交接清單' })).toBeInTheDocument();
  });

  it('自己的車交接要填司機；完成後班車不再列出，還能再印交接清單', async () => {
    const user = userEvent.setup();
    const handOver = vi.spyOn(outbound, 'handOverLoad').mockResolvedValue({ completed: true, shipments: [] });
    await openLoad(user, [load({ status: 'LOADING_CLOSED', shipments: [loaded] })], []);
    await user.click(screen.getByRole('button', { name: '確認交接' }));
    const dialog = within(screen.getByRole('dialog'));
    expect(dialog.getByLabelText('司機')).toBeRequired();
    await user.type(dialog.getByLabelText('司機'), ' 王司機 ');
    await user.click(dialog.getByRole('button', { name: '確認交接' }));
    expect(await screen.findByText(/^已確認交接 2 箱/)).toBeInTheDocument();
    expect(handOver).toHaveBeenCalledWith('facility-1', 'load-1', '王司機');
    expect(screen.getByRole('link', { name: '交接清單' })).toHaveAttribute('href', '/load-cartons/facility-1/load-1/manifest');
    expect(await screen.findByText(/^沒有等著上車的班車/)).toBeInTheDocument();
  });

  it('從交接清單回來還是同一班車', async () => {
    vi.spyOn(outbound, 'listLoads').mockResolvedValue([load({ status: 'LOADING_CLOSED', shipments: [loaded] })]);
    render(<AsWarehouseStaff><MemoryRouter initialEntries={['/load-cartons?facilityId=facility-1&loadId=load-1']}><LoadCartonsPage /></MemoryRouter></AsWarehouseStaff>);
    expect(await screen.findByRole('button', { name: '確認交接' })).toBeInTheDocument();
  });

  it('物流商的車可以不填司機', async () => {
    const user = userEvent.setup();
    const handOver = vi.spyOn(outbound, 'handOverLoad').mockResolvedValue({ completed: true, shipments: [] });
    await openLoad(user, [load({ deliveryMethod: 'CARRIER', carrierId: 'carrier-1', status: 'LOADING_CLOSED', shipments: [loaded] })]);
    await user.click(screen.getByRole('button', { name: '確認交接' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: '確認交接' }));
    await waitFor(() => expect(handOver).toHaveBeenCalledWith('facility-1', 'load-1', null));
  });
});
