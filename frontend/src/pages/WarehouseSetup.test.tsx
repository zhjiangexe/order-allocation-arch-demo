import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as setup from '../api/warehouseSetup';
import { CurrentUserContext } from '../auth/AuthGate';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { OwnersPage } from './OwnersPage';
import { WarehousePage } from './WarehousePage';
import { WarehousesPage } from './WarehousesPage';

const NORTH = { facilityId: 'north', code: 'WH-NORTH', name: '北部倉' };
const EMPTY = { facilityId: 'empty', code: 'WH-EMPTY', name: '新倉庫' };
const LOCATION = { locationId: 'a-01', facilityId: 'north', code: 'A-01', name: '靠門口' };
const DOOR = { dockDoorId: 'door-1', facilityId: 'north', code: 'DOOR-1', name: '一號門', disabled: false };
const OWNER = { ownerId: 'owner-a', code: 'OWNER-A', name: '甲貨主' };
const retry = vi.fn();

function mount(path: string, Wrapper: (props: { children: ReactNode }) => ReactNode = AsWarehouseStaff) {
  render(<Wrapper>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry }}>
      <MemoryRouter initialEntries={[path]}><Routes>
        <Route path="/warehouses" element={<WarehousesPage />} />
        <Route path="/warehouses/:facilityId" element={<WarehousePage />} />
        <Route path="/owners" element={<OwnersPage />} />
      </Routes></MemoryRouter>
    </OwnerSessionContext.Provider>
  </Wrapper>);
  return userEvent.setup();
}

function AsSupport({ children }: { children: ReactNode }) {
  return <CurrentUserContext.Provider value={{ userId: 'support', displayName: '維運人員', role: 'SYSTEM_SUPPORT' }}>{children}</CurrentUserContext.Provider>;
}

describe('倉庫、儲位與貨主建檔', () => {
  beforeEach(() => {
    supportDialogs();
    retry.mockClear();
    vi.spyOn(setup, 'listAllFacilities').mockResolvedValue([EMPTY, NORTH]);
    vi.spyOn(client, 'listStockLocations').mockImplementation(async facilityId => (facilityId === 'north' ? [LOCATION] : []));
    vi.spyOn(setup, 'listDockDoors').mockImplementation(async facilityId => (facilityId === 'north' ? [DOOR] : []));
    vi.spyOn(setup, 'getOutboundSettings').mockResolvedValue({ stagingRequired: true });
    vi.spyOn(client, 'listOwners').mockResolvedValue([OWNER]);
    vi.spyOn(client, 'listFacilities').mockResolvedValue([NORTH]);
    vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
  });
  afterEach(() => { vi.restoreAllMocks(); });

  it('倉庫清單標示還沒有儲位的倉庫；新增後重新載入', async () => {
    const create = vi.spyOn(setup, 'createFacility').mockResolvedValue(EMPTY);
    const user = mount('/warehouses');
    const table = await screen.findByRole('table', { name: '倉庫' });
    expect(within(table).getByRole('row', { name: /新倉庫/ })).toHaveTextContent('還沒有儲位，不能使用');
    expect(within(table).getByRole('row', { name: /北部倉/ })).toHaveTextContent('1 個');

    await user.click(screen.getByRole('button', { name: '新增倉庫' }));
    const dialog = screen.getByRole('dialog', { name: '新增倉庫' });
    await user.type(within(dialog).getByLabelText(/倉庫代碼/), 'WH-SOUTH');
    await user.type(within(dialog).getByLabelText('倉庫名稱'), '南部倉');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenCalledWith({ code: 'WH-SOUTH', name: '南部倉' });
    await waitFor(() => expect(setup.listAllFacilities).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('從清單進入倉庫後新增第一個儲位；代碼重複時以中文說明並保留輸入', async () => {
    const create = vi.spyOn(setup, 'createStockLocation')
      .mockRejectedValueOnce(new client.ApiError(409, '{"code":"INVENTORY_STOCK_LOCATION_CODE_EXISTS"}')).mockResolvedValue(LOCATION);
    const user = mount('/warehouses');
    await user.click(await screen.findByRole('link', { name: '新倉庫' }));
    expect(await screen.findByText('還沒有儲位。先新增儲位，才能分配給貨主使用。')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '新增儲位' }));
    const dialog = screen.getByRole('dialog', { name: '新增儲位' });
    await user.type(within(dialog).getByLabelText(/儲位代碼/), 'A/1-01');
    await user.type(within(dialog).getByLabelText('儲位名稱'), '第一格');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('已經有相同代碼的儲位');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenLastCalledWith('empty', { code: 'A/1-01', name: '第一格' });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
  });

  it('修改儲位必須填原因；紀錄只列出改變的內容', async () => {
    const update = vi.spyOn(setup, 'updateStockLocation').mockResolvedValue(LOCATION);
    vi.spyOn(setup, 'listStockLocationRecords').mockResolvedValue([{
      at: '2026-12-27T02:00:00Z', userId: 'user', reason: '方便辨認',
      before: { code: 'A-01', name: '第一格' }, after: { code: 'A-01', name: '靠門口' },
    }]);
    const user = mount('/warehouses/north');
    await user.click(await screen.findByRole('button', { name: '修改儲位 A-01' }));
    const dialog = screen.getByRole('dialog', { name: '修改儲位 A-01' });
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).not.toHaveBeenCalled();
    await user.type(within(dialog).getByLabelText('修改原因'), '方便辨認');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).toHaveBeenCalledWith('north', 'a-01', { code: 'A-01', name: '靠門口', reason: '方便辨認' });

    await user.click(await screen.findByRole('button', { name: 'A-01 的異動紀錄' }));
    const records = await screen.findByRole('list', { name: '異動紀錄' });
    expect(records).toHaveTextContent('名稱：第一格 → 靠門口');
    expect(records).not.toHaveTextContent('代碼：');
    expect(records).toHaveTextContent('原因：方便辨認');
    await waitFor(() => expect(records).toHaveTextContent('倉庫人員'));
  });

  it('貨主只能勾選有儲位的倉庫；存檔後頁首的貨主選單也更新', async () => {
    const create = vi.spyOn(setup, 'createOwner').mockResolvedValue(OWNER);
    const user = mount('/owners');
    await user.click(await screen.findByRole('button', { name: '新增貨主' }));
    const dialog = screen.getByRole('dialog', { name: '新增貨主' });
    expect(within(dialog).getByRole('checkbox', { name: /新倉庫/ })).toBeDisabled();
    await user.type(within(dialog).getByLabelText(/貨主代碼/), 'OWNER-B');
    await user.type(within(dialog).getByLabelText('貨主名稱'), '乙貨主');
    await user.click(within(dialog).getByRole('checkbox', { name: /北部倉/ }));
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenCalledWith({ code: 'OWNER-B', name: '乙貨主', facilityIds: ['north'] });
    await waitFor(() => expect(retry).toHaveBeenCalledOnce());
  });

  it('修改貨主時帶入目前可用的倉庫；紀錄寫出開始與不再使用的倉庫', async () => {
    const update = vi.spyOn(setup, 'updateOwner').mockResolvedValue(OWNER);
    vi.spyOn(setup, 'listOwnerRecords').mockResolvedValue([{
      at: '2026-12-27T02:00:00Z', userId: 'user', reason: '換倉',
      before: { code: 'OWNER-A', name: '甲貨主', facilityIds: ['empty'] },
      after: { code: 'OWNER-A', name: '甲貨主', facilityIds: ['north'] },
    }]);
    const user = mount('/owners');
    await user.click(await screen.findByRole('button', { name: '修改貨主 OWNER-A' }));
    const dialog = screen.getByRole('dialog', { name: '修改貨主 OWNER-A' });
    expect(within(dialog).getByRole('checkbox', { name: /北部倉/ })).toBeChecked();
    await user.click(within(dialog).getByRole('checkbox', { name: /北部倉/ }));
    await user.type(within(dialog).getByLabelText('修改原因'), '結束合作');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).toHaveBeenCalledWith('owner-a', { code: 'OWNER-A', name: '甲貨主', facilityIds: [], reason: '結束合作' });

    await user.click(await screen.findByRole('button', { name: 'OWNER-A 的異動紀錄' }));
    const records = await screen.findByRole('list', { name: '異動紀錄' });
    expect(records).toHaveTextContent('開始使用倉庫：北部倉');
    expect(records).toHaveTextContent('不再使用倉庫：新倉庫');
  });

  it('新增門口；代碼重複時以中文說明', async () => {
    const create = vi.spyOn(setup, 'createDockDoor')
      .mockRejectedValueOnce(new client.ApiError(409, '{"code":"OUTBOUND_DOCK_DOOR_CODE_EXISTS"}')).mockResolvedValue(DOOR);
    const user = mount('/warehouses/empty');
    await user.click(await screen.findByRole('button', { name: '新增門口' }));
    const dialog = screen.getByRole('dialog', { name: '新增門口' });
    expect(within(dialog).queryByRole('checkbox')).not.toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/門口代碼/), 'DOOR-1');
    await user.type(within(dialog).getByLabelText('門口名稱'), '一號門');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('已經有相同代碼的門口');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenLastCalledWith('empty', { code: 'DOOR-1', name: '一號門' });
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(setup.listDockDoors).toHaveBeenCalledTimes(2);
  });

  it('停用門口要填原因；紀錄寫出狀態的改變', async () => {
    const update = vi.spyOn(setup, 'updateDockDoor').mockResolvedValue({ ...DOOR, disabled: true });
    vi.spyOn(setup, 'listDockDoorRecords').mockResolvedValue([{
      at: '2026-12-31T02:00:00Z', userId: 'user', reason: '鐵捲門故障',
      before: { code: 'DOOR-1', name: '一號門', disabled: false }, after: { code: 'DOOR-1', name: '一號門', disabled: true },
    }]);
    const user = mount('/warehouses/north');
    await user.click(await screen.findByRole('button', { name: '修改門口 DOOR-1' }));
    const dialog = screen.getByRole('dialog', { name: '修改門口 DOOR-1' });
    await user.click(within(dialog).getByRole('checkbox', { name: /停用/ }));
    await user.type(within(dialog).getByLabelText('修改原因'), '鐵捲門故障');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).toHaveBeenCalledWith('north', 'door-1', { code: 'DOOR-1', name: '一號門', disabled: true, reason: '鐵捲門故障' });

    await user.click(await screen.findByRole('button', { name: 'DOOR-1 的異動紀錄' }));
    expect(await screen.findByRole('list', { name: '異動紀錄' })).toHaveTextContent('狀態：啟用 → 停用');
  });

  it('關閉集貨要填原因，並說明只影響之後放行的單', async () => {
    const update = vi.spyOn(setup, 'updateOutboundSettings').mockResolvedValue({ stagingRequired: false });
    vi.spyOn(setup, 'listOutboundSettingsRecords').mockResolvedValue([{
      at: '2026-12-31T02:00:00Z', userId: 'user', reason: '包裝台就在門口',
      before: { stagingRequired: true }, after: { stagingRequired: false },
    }]);
    const user = mount('/warehouses/north');
    expect(await screen.findByText('集貨：開啟')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: '關閉集貨' }));
    const dialog = screen.getByRole('dialog', { name: '關閉集貨' });
    expect(dialog).toHaveTextContent('只影響之後放行的出貨單');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).not.toHaveBeenCalled();
    await user.type(within(dialog).getByLabelText('修改原因'), '包裝台就在門口');
    vi.mocked(setup.getOutboundSettings).mockResolvedValue({ stagingRequired: false });
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).toHaveBeenCalledWith('north', { stagingRequired: false, reason: '包裝台就在門口' });
    expect(await screen.findByText('集貨：關閉')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: '出貨設定 的異動紀錄' }));
    expect(await screen.findByRole('list', { name: '異動紀錄' })).toHaveTextContent('集貨：開啟 → 關閉');
  });

  it('系統維運人員只能查看', async () => {
    mount('/warehouses/north', AsSupport);
    expect(await screen.findByRole('button', { name: 'A-01 的異動紀錄' })).toBeInTheDocument();
    expect(await screen.findByRole('button', { name: 'DOOR-1 的異動紀錄' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /新增|修改|關閉集貨/ })).not.toBeInTheDocument();
  });
});
