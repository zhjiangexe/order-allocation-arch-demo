import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as inbound from '../api/inbound';
import * as outbound from '../api/outbound';
import type { LoadShipment, OutboundLoad, ReleaseQueueEntry } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { CurrentUserContext } from '../auth/AuthGate';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { selectOption } from '../test/selectOption';
import { ShipmentsPage } from './ShipmentsPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };

function entry(overrides: Partial<ReleaseQueueEntry> = {}): ReleaseQueueEntry {
  return { shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: OWNER.ownerId,
    deliveryMethod: 'OWN_FLEET', carrierId: null, status: 'CREATED', waveId: null,
    dispatchBy: '2099-01-02T08:00:00Z', releasePriority: 50, expeditedAt: null, createdAt: '2026-12-30T01:00:00Z',
    lineCount: 2, unitCount: 5, pickingWorkReady: false,
    pickingWorkId: null, pickerId: null, pickingStartedAt: null, pickTaskCount: 0, confirmedPickTaskCount: 0,
    shortUnitCount: 0, waitingForStock: false, holdingPlace: null, cartonCount: 0, loadId: null, ...overrides };
}

function onLoad(overrides: Partial<LoadShipment> = {}): LoadShipment {
  return { shipmentId: 'shipment-4', orderId: 'order-4', externalOrderNo: 'SO-4', ownerId: OWNER.ownerId, status: 'RELEASED', progress: 'NOT_PACKED',
    dispatchBy: '2099-01-02T08:00:00Z', stagingRequired: true, cartonCount: 0, cartonsAtDoor: 0, cartonsLoaded: 0, occupiedDockDoorCodes: [], ...overrides };
}

function load(overrides: Partial<OutboundLoad> = {}): OutboundLoad {
  return { loadId: 'load-1', deliveryMethod: 'OWN_FLEET', carrierId: null, dockDoorId: 'door-1', dockDoorCode: 'DOOR-1',
    plannedDepartureAt: '2099-01-02T06:00:00Z', openedAt: '2026-12-31T01:00:00Z', openedBy: 'user',
    status: 'OPEN', loadingClosedAt: null, shipments: [], ...overrides };
}

const QUEUE = [
  entry(),
  entry({ shipmentId: 'shipment-2', orderId: 'order-2', externalOrderNo: 'SO-2', dispatchBy: '2099-01-05T08:00:00Z', unitCount: 3 }),
  entry({ shipmentId: 'shipment-3', orderId: 'order-3', externalOrderNo: 'SO-3', status: 'WAITING_FOR_STOCK' }),
  entry({ shipmentId: 'shipment-4', orderId: 'order-4', externalOrderNo: 'SO-4', status: 'RELEASED', waveId: 'wave-0', pickingWorkReady: true }),
  entry({ shipmentId: 'shipment-9', orderId: 'order-9', externalOrderNo: 'SO-9', status: 'PICKED' }),
];

beforeEach(() => {
  vi.restoreAllMocks();
  supportDialogs();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(outbound, 'listReleaseQueue').mockResolvedValue(QUEUE);
  vi.spyOn(outbound, 'listLoads').mockResolvedValue([]);
  vi.spyOn(warehouseSetup, 'listDockDoors').mockResolvedValue([
    { dockDoorId: 'door-1', facilityId: 'facility-1', code: 'DOOR-1', name: '一號門', disabled: false },
    { dockDoorId: 'door-2', facilityId: 'facility-1', code: 'DOOR-2', name: '二號門', disabled: false },
    { dockDoorId: 'door-3', facilityId: 'facility-1', code: 'DOOR-3', name: '三號門', disabled: true }]);
});

function open(wrap: (page: ReactNode) => ReactNode = page => <AsWarehouseStaff>{page}</AsWarehouseStaff>) {
  render(wrap(<MemoryRouter><OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
    <ShipmentsPage /></OwnerSessionContext.Provider></MemoryRouter>));
}

const table = (name: string) => screen.findByRole('table', { name });
const rowOf = (within_: HTMLElement, orderNo: string) => within(within_).getByText(orderNo).closest('tr')!;

describe('ShipmentsPage', () => {
  it('分成待放行與已放行兩區；等待補貨的單不能勾選', async () => {
    open();
    const waiting = await table('待放行的出貨單');
    expect(within(waiting).getAllByRole('row').slice(1).map(row => within(row).getAllByRole('cell')[1]!.textContent)).toEqual(['SO-1', 'SO-2', 'SO-3']);
    expect(within(rowOf(waiting, 'SO-3')).queryByRole('checkbox')).not.toBeInTheDocument();
    expect(rowOf(waiting, 'SO-3')).toHaveTextContent('等待補貨');
    expect(screen.getByRole('heading', { name: '已放行，等待揀貨 1 張' })).toBeInTheDocument();
    expect(rowOf(await table('已放行的出貨單'), 'SO-4')).toHaveTextContent('可以開始揀');
    expect(outbound.listReleaseQueue).toHaveBeenCalledWith('facility-1', '', expect.any(AbortSignal));
  });

  it('放行勾選的出貨單；送出失敗後重送用同一個波次編號，被別人處理掉的會告知', async () => {
    const user = userEvent.setup();
    const release = vi.spyOn(outbound, 'releaseWave')
      .mockRejectedValueOnce(new ApiError(500, '連線中斷'))
      .mockResolvedValueOnce({ waveId: 'wave-1', releasedShipmentIds: ['shipment-1'], skippedShipmentIds: ['shipment-2'] });
    open();
    await table('待放行的出貨單');
    await user.click(screen.getByRole('button', { name: '全部勾選' }));
    await user.click(screen.getByRole('button', { name: '放行勾選的 2 張' }));
    const dialog = screen.getByRole('dialog');
    expect(dialog).toHaveTextContent('2 張出貨單，共 8 件');
    await user.click(within(dialog).getByRole('button', { name: '放行' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('連線中斷');
    await user.click(within(dialog).getByRole('button', { name: '放行' }));

    expect(await screen.findByText('已放行 1 張。另外 1 張在送出前已被別人放行或取消，沒有放行。')).toBeInTheDocument();
    expect(release).toHaveBeenCalledTimes(2);
    expect(release.mock.calls[0]![0].waveId).toBe(release.mock.calls[1]![0].waveId);
    expect(release.mock.calls[1]![0]).toMatchObject({ facilityId: 'facility-1', shipmentIds: ['shipment-1', 'shipment-2'] });
    expect(release.mock.calls[1]![0]).not.toHaveProperty('ownerId');
    await waitFor(() => expect(outbound.listReleaseQueue).toHaveBeenCalledTimes(2));
  });

  it('設定出貨期限後只列出期限內的單，放行時一併記下這個條件', async () => {
    const user = userEvent.setup();
    const release = vi.spyOn(outbound, 'releaseWave')
      .mockResolvedValue({ waveId: 'wave-1', releasedShipmentIds: ['shipment-1'], skippedShipmentIds: [] });
    open();
    const waiting = await table('待放行的出貨單');
    await user.type(screen.getByLabelText('出貨期限到這天為止'), '2099-01-03');
    expect(within(waiting).queryByText('SO-2')).not.toBeInTheDocument();
    await user.click(within(rowOf(waiting, 'SO-1')).getByRole('checkbox'));
    await user.click(screen.getByRole('button', { name: '放行勾選的 1 張' }));
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: '放行' }));
    await waitFor(() => expect(release).toHaveBeenCalled());
    expect(release.mock.calls[0]![0]).toMatchObject({ shipmentIds: ['shipment-1'], dispatchByCutoff: new Date('2099-01-03T23:59:59.999').toISOString() });
  });

  it('收回要填原因；已經開始揀時說明不能收回', async () => {
    const user = userEvent.setup();
    const unrelease = vi.spyOn(outbound, 'unreleaseShipment')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_SHIPMENT_NOT_AWAITING_PICKING' })))
      .mockResolvedValueOnce({ shipmentId: 'shipment-4', changed: true });
    open();
    await user.click(within(rowOf(await table('已放行的出貨單'), 'SO-4')).getByRole('button', { name: '收回' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('原因'), '客戶要改地址');
    await user.click(within(dialog).getByRole('button', { name: '收回' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('已經開始揀貨，不能再收回');
    await user.click(within(dialog).getByRole('button', { name: '收回' }));
    expect(await screen.findByText('已收回 SO-4。')).toBeInTheDocument();
    expect(unrelease).toHaveBeenLastCalledWith('shipment-4', '客戶要改地址');
  });

  it('調到最前面要填原因；調過的單不再出現按鈕', async () => {
    const user = userEvent.setup();
    const expedite = vi.spyOn(outbound, 'expediteShipment').mockResolvedValue({ shipmentId: 'shipment-2', changed: true });
    open();
    const waiting = await table('待放行的出貨單');
    await user.click(within(rowOf(waiting, 'SO-2')).getByRole('button', { name: '調到最前面' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('原因'), '客戶催貨');
    vi.mocked(outbound.listReleaseQueue).mockResolvedValue([
      entry({ shipmentId: 'shipment-2', orderId: 'order-2', externalOrderNo: 'SO-2', expeditedAt: '2026-12-31T02:00:00Z' }), entry()]);
    await user.click(within(dialog).getByRole('button', { name: '調到最前面' }));
    expect(await screen.findByText('已把這張單調到最前面：SO-2。')).toBeInTheDocument();
    expect(expedite).toHaveBeenCalledWith('shipment-2', '客戶催貨');
    await waitFor(() => expect(rowOf(waiting, 'SO-2')).toHaveTextContent('已調到最前面'));
    expect(within(rowOf(waiting, 'SO-2')).queryByRole('button', { name: '調到最前面' })).not.toBeInTheDocument();
  });

  it('揀貨中的單列出在誰手上與進度；別人的單可以寫原因接手，自己手上還有單時說明不能接手', async () => {
    const user = userEvent.setup();
    vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'picker-9', displayName: '王小明' }]);
    vi.mocked(outbound.listReleaseQueue).mockResolvedValue([
      entry({ shipmentId: 'shipment-5', externalOrderNo: 'SO-5', status: 'PICKING', pickingWorkId: 'work-5', pickerId: 'picker-9',
        pickingStartedAt: '2026-12-31T03:00:00Z', pickTaskCount: 3, confirmedPickTaskCount: 1 }),
      entry({ shipmentId: 'shipment-6', externalOrderNo: 'SO-6', status: 'PICKING', pickingWorkId: 'work-6', pickerId: 'user',
        pickTaskCount: 2, confirmedPickTaskCount: 0 }),
    ]);
    const takeOver = vi.spyOn(outbound, 'takeOverPickingWork')
      .mockRejectedValueOnce(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_PICKING_PICKER_HAS_UNFINISHED_WORK' })))
      .mockResolvedValueOnce({ pickingWorkId: 'work-5', changed: true });
    open();
    const picking = await table('揀貨中的出貨單');
    expect(screen.getByRole('heading', { name: '揀貨中 2 張' })).toBeInTheDocument();
    expect(screen.queryByRole('table', { name: '待放行的出貨單' })).not.toBeInTheDocument();
    await waitFor(() => expect(rowOf(picking, 'SO-5')).toHaveTextContent('王小明'));
    expect(rowOf(picking, 'SO-5')).toHaveTextContent('已揀 1／3 筆');
    expect(rowOf(picking, 'SO-6')).toHaveTextContent('在你手上');
    expect(within(rowOf(picking, 'SO-6')).queryByRole('button', { name: '接手' })).not.toBeInTheDocument();

    await user.click(within(rowOf(picking, 'SO-5')).getByRole('button', { name: '接手' }));
    const dialog = screen.getByRole('dialog');
    await user.type(within(dialog).getByLabelText('原因'), '原本的人下班了');
    await user.click(within(dialog).getByRole('button', { name: '接手' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('你手上還有一張沒揀完的單');
    await user.click(within(dialog).getByRole('button', { name: '接手' }));
    expect(await screen.findByText('已接手 SO-5，請到「揀貨」頁繼續。')).toBeInTheDocument();
    expect(takeOver).toHaveBeenLastCalledWith('work-5', '原本的人下班了');
  });

  it('缺貨停下來的單說明缺幾件、貨放在哪裡，不能接手；補到貨後說明等人接著揀', async () => {
    const paused = { status: 'PICKING' as const, pickTaskCount: 3, waitingForStock: true, holdingPlace: '暫放架 3' };
    vi.mocked(outbound.listReleaseQueue).mockResolvedValue([
      entry({ ...paused, shipmentId: 'shipment-5', externalOrderNo: 'SO-5', pickingWorkId: 'work-5', confirmedPickTaskCount: 3, shortUnitCount: 2 }),
      entry({ ...paused, shipmentId: 'shipment-6', externalOrderNo: 'SO-6', pickingWorkId: 'work-6', confirmedPickTaskCount: 2 }),
    ]);
    open();
    const picking = await table('揀貨中的出貨單');
    expect(rowOf(picking, 'SO-5')).toHaveTextContent('缺 2 件，等補貨，已揀的放在 暫放架 3');
    expect(rowOf(picking, 'SO-6')).toHaveTextContent('補到貨了，等人接著揀');
    expect(within(picking).queryByRole('button', { name: '接手' })).not.toBeInTheDocument();
  });

  it('揀完的單列在待包裝，看得到建了幾箱，可以點進去包裝', async () => {
    vi.mocked(outbound.listReleaseQueue).mockResolvedValue([
      entry({ shipmentId: 'shipment-7', externalOrderNo: 'SO-7', status: 'PICKED' }),
      entry({ shipmentId: 'shipment-8', externalOrderNo: 'SO-8', status: 'PACKING', cartonCount: 3 }),
    ]);
    open();
    const packing = await table('待包裝的出貨單');
    expect(screen.getByRole('heading', { name: '待包裝 2 張' })).toBeInTheDocument();
    expect(rowOf(packing, 'SO-7')).toHaveTextContent('還沒開始包');
    expect(rowOf(packing, 'SO-8')).toHaveTextContent('包裝中，已建 3 箱');
    expect(within(rowOf(packing, 'SO-8')).getByRole('link', { name: '包裝' })).toHaveAttribute('href', '/packing/shipment-8');
  });

  it('不是倉庫人員時只能看，沒有放行、收回、調到最前面', async () => {
    open(page => <CurrentUserContext.Provider value={{ userId: 'support', displayName: '系統維運', role: 'SYSTEM_SUPPORT' }}>{page}</CurrentUserContext.Provider>);
    const waiting = await table('待放行的出貨單');
    expect(within(waiting).getByText('SO-1')).toBeInTheDocument();
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /放行|收回|調到最前面|全部勾選|接手/ })).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: '包裝' })).not.toBeInTheDocument();
  });

  describe('班車', () => {
    const PROGRESS = load({ shipments: [
      onLoad(),
      onLoad({ shipmentId: 'shipment-5', externalOrderNo: 'SO-5', status: 'PACKED', progress: 'NOT_AT_DOOR', cartonCount: 3, cartonsAtDoor: 1, occupiedDockDoorCodes: ['DOOR-1', 'DOOR-2'] }),
      onLoad({ shipmentId: 'shipment-6', externalOrderNo: 'SO-6', status: 'STAGED', progress: 'AT_DOOR', cartonCount: 2, cartonsAtDoor: 2, occupiedDockDoorCodes: ['DOOR-1'] }),
      onLoad({ shipmentId: 'shipment-7', externalOrderNo: 'SO-7', status: 'CANCELLED', progress: 'CANCELLED', occupiedDockDoorCodes: ['DOOR-1'] }),
      onLoad({ shipmentId: 'shipment-8', externalOrderNo: 'SO-8', status: 'STAGED', progress: 'LOADED', cartonCount: 2, cartonsLoaded: 2 }),
    ] });

    it('每班車分成還沒包、還沒到門口、已到門口、已上車；箱子還在舊門口和取消的單都會提醒', async () => {
      const user = userEvent.setup();
      vi.spyOn(outbound, 'listLoads').mockResolvedValue([PROGRESS]);
      open();
      const loads = await table('班車');
      expect(within(loads).getAllByRole('cell').slice(1, 7).map(cell => cell.textContent)).toEqual(['自己的車', 'DOOR-1', '1 張', '1 張', '1 張', '1 張']);
      expect(loads).toHaveTextContent('有取消的單');
      await user.click(within(loads).getByRole('button', { name: /^查看/ }));
      expect(rowOf(await table('這班車還沒包的出貨單'), 'SO-4')).toHaveTextContent('還沒有箱子');
      const notAtDoor = rowOf(await table('這班車還沒到門口的出貨單'), 'SO-5');
      expect(notAtDoor).toHaveTextContent('已到 1／3 箱，有箱子在 DOOR-2，要搬過來');
      expect(rowOf(await table('這班車已到門口的出貨單'), 'SO-6')).toHaveTextContent('2 箱都到了');
      expect(rowOf(await table('這班車已上車的出貨單'), 'SO-8')).toHaveTextContent('2 箱都上車了');
      expect(screen.getByRole('alert')).toHaveTextContent('訂單已經取消，但是箱子還在門口或車上');
      expect(within(rowOf(await table('這班車已取消的出貨單'), 'SO-7')).getByRole('button', { name: '移出 SO-7' })).toBeInTheDocument();
    });

    it('開班車後加入同一種送法、還沒排班車的單；停用的門口不能選', async () => {
      const user = userEvent.setup();
      const packed = entry({ shipmentId: 'shipment-10', externalOrderNo: 'SO-10', status: 'PACKED' });
      vi.spyOn(outbound, 'listReleaseQueue').mockResolvedValue([
        packed,
        entry({ shipmentId: 'shipment-11', externalOrderNo: 'SO-11', deliveryMethod: 'CARRIER', carrierId: 'carrier-1' }),
        entry({ shipmentId: 'shipment-12', externalOrderNo: 'SO-12', loadId: 'load-9' }),
      ]);
      const openLoad = vi.spyOn(outbound, 'openLoad').mockImplementation((_, request) => {
        vi.spyOn(outbound, 'listLoads').mockResolvedValue([load({ loadId: request.loadId })]);
        return Promise.resolve({ loadId: request.loadId, changed: true });
      });
      const add = vi.spyOn(outbound, 'addShipmentsToLoad').mockResolvedValue({ addedShipmentIds: ['shipment-10'], skippedShipmentIds: [] });
      open();
      expect(await screen.findByText('有 1 張單包好了，但還沒排進班車。')).toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: '開班車' }));
      const dialog = screen.getByRole('dialog');
      expect(within(dialog).getByRole('button', { name: '開班車' })).toBeDisabled();
      await selectOption(user, within(dialog).getByRole('combobox', { name: '由誰載' }), 'OWN_FLEET');
      await user.click(within(dialog).getByRole('combobox', { name: '門口' }));
      expect(within(dialog).queryByRole('option', { name: /三號門/ })).not.toBeInTheDocument();
      await user.click(within(dialog).getByRole('option', { name: /一號門/ }));
      await user.type(within(dialog).getByLabelText('預計離開時間'), '2099-01-02T14:00');
      await user.click(within(dialog).getByRole('button', { name: '開班車' }));
      await waitFor(() => expect(openLoad).toHaveBeenCalledWith('facility-1', {
        loadId: expect.any(String), deliveryMethod: 'OWN_FLEET', dockDoorId: 'door-1', plannedDepartureAt: new Date('2099-01-02T14:00').toISOString(),
      }));

      await user.click(await screen.findByRole('button', { name: '加入出貨單' }));
      const candidates = within(screen.getByRole('dialog')).getAllByRole('checkbox');
      expect(candidates).toHaveLength(1);
      await user.click(candidates[0]!);
      await user.click(screen.getByRole('button', { name: '加入勾選的 1 張' }));
      expect(await screen.findByText('已加入 1 張。')).toBeInTheDocument();
      expect(add).toHaveBeenCalledWith('facility-1', openLoad.mock.calls[0]![1].loadId, ['shipment-10']);
    });

    it('換門口要填原因，並提醒已經放好的箱子要搬；沒有改時間就送原本的時間；移出也要原因', async () => {
      const user = userEvent.setup();
      const precise = { ...PROGRESS, plannedDepartureAt: '2099-01-02T06:00:30Z' };
      vi.spyOn(outbound, 'listLoads').mockResolvedValue([precise]);
      const change = vi.spyOn(outbound, 'changeLoad').mockResolvedValue({ loadId: 'load-1', changed: true });
      const remove = vi.spyOn(outbound, 'removeShipmentFromLoad').mockResolvedValue({ loadId: 'load-1', changed: true });
      open();
      await user.click(await screen.findByRole('button', { name: /^查看/ }));
      await user.click(screen.getByRole('button', { name: '換門口或改時間' }));
      const dialog = screen.getByRole('dialog');
      await selectOption(user, within(dialog).getByRole('combobox', { name: '門口' }), 'door-2');
      expect(dialog).toHaveTextContent('已經有 3 箱放在 DOOR-1，換門後要搬到新的門口，再掃一次。');
      await user.type(within(dialog).getByLabelText('原因'), '一號門故障');
      await user.click(within(dialog).getByRole('button', { name: '儲存' }));
      expect(await screen.findByText('已修改班車。')).toBeInTheDocument();
      expect(change).toHaveBeenCalledWith('facility-1', 'load-1', { dockDoorId: 'door-2', plannedDepartureAt: '2099-01-02T06:00:30Z', reason: '一號門故障' });

      await user.click(screen.getByRole('button', { name: '移出 SO-4' }));
      await user.type(within(screen.getByRole('dialog')).getByLabelText('原因'), '排錯車');
      await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: '移出' }));
      expect(await screen.findByText('已把 SO-4 移出班車。')).toBeInTheDocument();
      expect(remove).toHaveBeenCalledWith('facility-1', 'load-1', 'shipment-4', '排錯車');
    });

    it('沒有用到的班車可以取消，要填原因；停止加箱後不能再加單或換門口，只能印清單和確認交接', async () => {
      const user = userEvent.setup();
      const list = vi.spyOn(outbound, 'listLoads').mockResolvedValue([load({ shipments: [onLoad()] })]);
      const cancel = vi.spyOn(outbound, 'cancelLoad').mockImplementation(() => {
        list.mockResolvedValue([load({ status: 'LOADING_CLOSED', loadingClosedAt: '2099-01-02T05:00:00Z', shipments: PROGRESS.shipments.slice(-1) })]);
        return Promise.resolve({ loadId: 'load-1', changed: true });
      });
      open();
      await user.click(await screen.findByRole('button', { name: /^查看/ }));
      expect(screen.getByRole('button', { name: '停止加箱' })).toBeDisabled();
      await user.click(screen.getByRole('button', { name: '取消班車' }));
      expect(screen.getByRole('dialog')).toHaveTextContent('上面的 1 張出貨單會一起移出');
      await user.type(within(screen.getByRole('dialog')).getByLabelText('原因'), '司機沒來');
      await user.click(screen.getByRole('button', { name: '取消這班車' }));
      expect(await screen.findByText('已取消班車。')).toBeInTheDocument();
      expect(cancel).toHaveBeenCalledWith('facility-1', 'load-1', '司機沒來');

      const detail = within(screen.getByRole('region', { name: '班車內容' }));
      expect(await detail.findByRole('link', { name: '交接清單' })).toHaveAttribute('href', '/load-cartons/facility-1/load-1/manifest');
      expect(detail.getByRole('button', { name: '確認交接' })).toBeInTheDocument();
      expect(detail.queryByRole('button', { name: /加入出貨單|換門口|停止加箱|取消班車/ })).not.toBeInTheDocument();
    });

    it('班車紀錄列出改前改後與原因；系統維運人員看得到但不能操作', async () => {
      const user = userEvent.setup();
      vi.spyOn(outbound, 'listLoads').mockResolvedValue([PROGRESS]);
      const time = { plannedDepartureAtBefore: null, plannedDepartureAt: PROGRESS.plannedDepartureAt, userId: 'user', receiverName: null };
      vi.spyOn(outbound, 'listLoadRecords').mockResolvedValue([
        { ...time, type: 'CHANGED', at: '2026-12-31T03:00:00Z', dockDoorCodeBefore: 'DOOR-2', dockDoorCode: 'DOOR-1',
          plannedDepartureAtBefore: PROGRESS.plannedDepartureAt, externalOrderNo: null, reason: '二號門故障' },
        { ...time, type: 'SHIPMENT_ADDED', at: '2026-12-31T02:00:00Z', dockDoorCodeBefore: null, dockDoorCode: 'DOOR-2', externalOrderNo: 'SO-4', reason: null },
        { ...time, type: 'OPENED', at: '2026-12-31T01:00:00Z', dockDoorCodeBefore: null, dockDoorCode: 'DOOR-2', externalOrderNo: null, reason: null },
      ]);
      open(page => <CurrentUserContext.Provider value={{ userId: 'support', displayName: '維運', role: 'SYSTEM_SUPPORT' }}>{page}</CurrentUserContext.Provider>);
      await user.click(await screen.findByRole('button', { name: /^查看/ }));
      expect(screen.queryByRole('button', { name: /開班車|加入出貨單|換門口|移出|停止加箱|取消班車/ })).not.toBeInTheDocument();
      await user.click(screen.getByRole('button', { name: '班車紀錄' }));
      const [changed, added] = await within(await screen.findByRole('list', { name: '班車紀錄' })).findAllByText(/修改班車|加入出貨單/);
      expect(changed!.closest('li')).toHaveTextContent('門口：DOOR-2 → DOOR-1');
      expect(changed!.closest('li')).toHaveTextContent('原因：二號門故障');
      expect(changed!.closest('li')).not.toHaveTextContent('預計離開');
      expect(added!.closest('li')).toHaveTextContent('訂單：SO-4');
    });
  });
});
