import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as outbound from '../api/outbound';
import type { CartonStaging } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { StagingPage } from './StagingPage';

function staging(overrides: Partial<CartonStaging> = {}): CartonStaging {
  return { cartonNo: 'CTN0000000002', sequenceNo: 2, cartonCount: 3, shipmentId: 'shipment-1', externalOrderNo: 'SO-1', ownerId: 'owner-1', loadId: 'load-1',
    deliveryMethod: 'OWN_FLEET', carrierId: null, plannedDepartureAt: '2099-01-02T06:00:00Z', dockDoorId: 'door-1', currentDockDoorId: null,
    cartonsAtDoor: 1, allAtDoor: false, ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(warehouseSetup, 'listCarriers').mockResolvedValue([]);
  vi.spyOn(warehouseSetup, 'listDockDoors').mockResolvedValue([
    { dockDoorId: 'door-1', facilityId: 'facility-1', code: 'DOOR-1', name: '一號門', disabled: false },
    { dockDoorId: 'door-2', facilityId: 'facility-1', code: 'DOOR-2', name: '二號門', disabled: false }]);
  vi.spyOn(outbound, 'listLoads').mockResolvedValue([]);
});

const open = () => render(<AsWarehouseStaff><MemoryRouter><StagingPage /></MemoryRouter></AsWarehouseStaff>);

describe('StagingPage', () => {
  it('掃箱號後告訴你放哪個門口；掃錯門口被擋下，掃對後回到箱號準備掃下一箱', async () => {
    const user = userEvent.setup();
    const find = vi.spyOn(outbound, 'getCartonStaging').mockResolvedValue(staging());
    const stage = vi.spyOn(outbound, 'stageCarton')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_STAGING_WRONG_DOCK_DOOR' })))
      .mockResolvedValueOnce(staging({ currentDockDoorId: 'door-1', cartonsAtDoor: 3, allAtDoor: true }));
    open();
    await user.type(await screen.findByLabelText('箱號'), 'ctn0000000002{Enter}');
    expect(await screen.findByText('放到 一號門（DOOR-1）')).toBeInTheDocument();
    expect(find).toHaveBeenCalledWith('facility-1', 'CTN0000000002');
    expect(screen.getByLabelText('門口')).toHaveFocus();

    await user.keyboard('DOOR-9{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('這座倉庫沒有門口「DOOR-9」');
    expect(stage).not.toHaveBeenCalled();
    await user.clear(screen.getByLabelText('門口'));
    await user.type(screen.getByLabelText('門口'), 'DOOR-2{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('掃到的不是這班車的門口');
    expect(stage).toHaveBeenLastCalledWith('facility-1', 'CTN0000000002', 'door-2');

    await user.type(screen.getByLabelText('門口'), 'door-1{Enter}');
    expect(await screen.findByRole('status')).toHaveTextContent('SO-1 的 3 箱都到了。');
    expect(stage).toHaveBeenLastCalledWith('facility-1', 'CTN0000000002', 'door-1');
    await waitFor(() => expect(screen.getByLabelText('箱號')).toHaveFocus());
    expect(screen.getByLabelText('箱號')).toHaveValue('');
  });

  it('不能集貨的箱子說明原因；換門前放好的箱子提醒要搬', async () => {
    const user = userEvent.setup();
    vi.spyOn(outbound, 'getCartonStaging')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_STAGING_SHIPMENT_NOT_ON_LOAD' })))
      .mockResolvedValueOnce(staging({ currentDockDoorId: 'door-2' }));
    open();
    await user.type(await screen.findByLabelText('箱號'), 'CTN0000000002{Enter}');
    expect(await screen.findByRole('alert')).toHaveTextContent('這張單還沒排進班車');
    expect(screen.queryByLabelText('門口')).not.toBeInTheDocument();
    await user.type(screen.getByLabelText('箱號'), '{Enter}');
    expect(await screen.findByText(/這一箱現在在 二號門（DOOR-2），班車換門了，請搬過來。/)).toBeInTheDocument();
  });
});
