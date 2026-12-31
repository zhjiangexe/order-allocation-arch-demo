import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, expect, it, vi } from 'vitest';

import { ApiError } from '../api/client';
import * as outbound from '../api/outbound';
import * as warehouseSetup from '../api/warehouseSetup';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { HandoverManifestPage } from './HandoverManifestPage';

beforeEach(() => {
  vi.restoreAllMocks();
  vi.spyOn(warehouseSetup, 'listCarriers').mockResolvedValue([]);
});

const open = () => render(<AsWarehouseStaff><MemoryRouter initialEntries={['/load-cartons/facility-1/load-1/manifest']}>
  <Routes><Route path="/load-cartons/:facilityId/:loadId/manifest" element={<HandoverManifestPage />} /></Routes>
</MemoryRouter></AsWarehouseStaff>);

it('列出每張單的每一箱、總箱數與簽名欄', async () => {
  const get = vi.spyOn(outbound, 'getHandoverManifest').mockResolvedValue({
    loadId: 'load-1', facilityId: 'facility-1', deliveryMethod: 'OWN_FLEET', carrierId: null, dockDoorCode: 'DOOR-1',
    plannedDepartureAt: '2099-01-02T06:00:00Z', loadingClosedAt: '2099-01-02T05:00:00Z', handedOverAt: '2099-01-02T05:30:00Z', receiverName: '王司機', cartonCount: 3,
    shipments: [
      { shipmentId: 'shipment-1', externalOrderNo: 'SO-1', ownerId: 'owner-1', shipToZone: '100', shipToAddress: '台北市測試路 1 號',
        cartons: [{ cartonNo: 'CTN0000000001', trackingNo: 'TRK-1', weightGrams: 1500 }, { cartonNo: 'CTN0000000002', trackingNo: null, weightGrams: null }] },
      { shipmentId: 'shipment-2', externalOrderNo: 'SO-2', ownerId: 'owner-1', shipToZone: '200', shipToAddress: '基隆市測試路 2 號',
        cartons: [{ cartonNo: 'CTN0000000003', trackingNo: null, weightGrams: null }] }] });
  open();
  const cartons = await screen.findByRole('table', { name: '交接的箱子' });
  expect(get).toHaveBeenCalledWith('facility-1', 'load-1', expect.anything());
  expect(within(cartons).getAllByRole('row')).toHaveLength(4);
  expect(within(cartons).getByText('CTN0000000001').closest('tr')).toHaveTextContent('SO-12 箱owner-1100 台北市測試路 1 號CTN0000000001TRK-11.5 公斤');
  expect(screen.getByRole('link', { name: '回到上車' })).toHaveAttribute('href', '/load-cartons?facilityId=facility-1&loadId=load-1');
  expect(screen.getByText('2 張單，3 箱')).toBeInTheDocument();
  expect(screen.getByText('司機或取貨人：王司機')).toBeInTheDocument();
});

it('還沒停止加箱時說明原因', async () => {
  vi.spyOn(outbound, 'getHandoverManifest').mockRejectedValue(new ApiError(409, JSON.stringify({ code: 'OUTBOUND_LOADING_MANIFEST_NOT_READY' })));
  open();
  expect(await screen.findByRole('alert')).toHaveTextContent('停止加箱之後才有交接清單。');
});
