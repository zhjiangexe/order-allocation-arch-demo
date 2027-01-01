import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import * as outbound from '../api/outbound';
import type { ReleaseQueueEntry } from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { OwnerSessionContext } from '../owner/OwnerSession';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { PackingPage } from './PackingPage';

const OWNER = { ownerId: 'owner-1', code: 'OWNER-A', name: '甲貨主' };

function entry(overrides: Partial<ReleaseQueueEntry>): ReleaseQueueEntry {
  return { shipmentId: 'shipment-1', orderId: 'order-1', externalOrderNo: 'SO-1', ownerId: OWNER.ownerId,
    deliveryMethod: 'CARRIER', carrierId: 'carrier-1', status: 'PICKED', waveId: 'wave-1',
    dispatchBy: '2099-01-02T08:00:00Z', releasePriority: 50, expeditedAt: null, createdAt: '2026-12-30T01:00:00Z',
    lineCount: 1, unitCount: 960, pickingWorkReady: true, pickingWorkId: 'work-1', pickerId: 'user', pickingStartedAt: null,
    pickTaskCount: 1, confirmedPickTaskCount: 1, shortUnitCount: 0, waitingForStock: false, holdingPlace: null, cartonCount: 0, loadId: null, ...overrides };
}

beforeEach(() => {
  vi.restoreAllMocks();
  vi.spyOn(warehouseSetup, 'listAllFacilities').mockResolvedValue([{ facilityId: 'facility-1', code: 'WH-NORTH', name: '北部倉' }]);
  vi.spyOn(warehouseSetup, 'listCarriers').mockResolvedValue([
    { carrierId: 'carrier-1', code: 'SWIFT', name: '迅捷貨運', weightRequired: true, sharedTrackingNoAllowed: false, disabled: false }]);
  vi.spyOn(outbound, 'listReleaseQueue').mockResolvedValue([
    entry({ shipmentId: 'shipment-0', externalOrderNo: 'SO-0', status: 'PICKING' }),
    entry({}),
    entry({ shipmentId: 'shipment-2', externalOrderNo: 'PO-2', status: 'PACKING', cartonCount: 80 }),
  ]);
});

function open() {
  render(<AsWarehouseStaff><MemoryRouter>
    <OwnerSessionContext.Provider value={{ owners: [OWNER], owner: OWNER, loading: false, error: null, retry: () => undefined }}>
      <PackingPage /></OwnerSessionContext.Provider></MemoryRouter></AsWarehouseStaff>);
}

describe('PackingPage', () => {
  it('只列出揀完、等著包裝的出貨單，並可以用單號找', async () => {
    const user = userEvent.setup();
    open();
    const table = await screen.findByRole('table', { name: '待包裝的出貨單' });
    expect(screen.getByRole('heading', { name: '待包裝 2 張' })).toBeInTheDocument();
    expect(within(table).queryByText('SO-0')).not.toBeInTheDocument();
    const first = within(table).getByText('SO-1').closest('tr')!;
    expect(first).toHaveTextContent('甲貨主');
    expect(first).toHaveTextContent('1 項 960 件');
    expect(first).toHaveTextContent('還沒開始包');
    expect(await within(first).findByText('迅捷貨運（SWIFT）')).toBeInTheDocument();
    expect(within(first).getByRole('link', { name: '開始包裝' })).toHaveAttribute('href', '/packing/shipment-1');
    const second = within(table).getByText('PO-2').closest('tr')!;
    expect(second).toHaveTextContent('包裝中，已建 80 箱');
    expect(within(second).getByRole('link', { name: '繼續包裝' })).toHaveAttribute('href', '/packing/shipment-2');

    await user.type(screen.getByLabelText('找訂單'), 'po');
    expect(within(screen.getByRole('table', { name: '待包裝的出貨單' })).queryByText('SO-1')).not.toBeInTheDocument();
    expect(screen.getByText('PO-2')).toBeInTheDocument();
    await user.type(screen.getByLabelText('找訂單'), '-99');
    expect(screen.getByText('沒有單號包含「po-99」的待包裝出貨單。')).toBeInTheDocument();
  });
});
