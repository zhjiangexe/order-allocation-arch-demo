import { request } from './client';
import type {
  CarrierDetails, CarrierView, CodeAndName, DockDoorDetails, DockDoorView, FacilityView, OutboundSettings, OutboundSettingsRecordView,
  OwnerDetails, OwnerView, SetupRecordView, StockLocationView,
} from './types';

type WithReason<T> = T & { reason: string };

/** 全部倉庫，包含還沒有分配給任何貨主的；貨主能用的倉庫另外查 `listFacilities`。 */
export function listAllFacilities(signal?: AbortSignal): Promise<FacilityView[]> {
  return request('/facilities', signal ? { signal } : {});
}

export function createFacility(facility: CodeAndName): Promise<FacilityView> {
  return send('/facilities', 'POST', facility);
}

export function updateFacility(facilityId: string, facility: WithReason<CodeAndName>): Promise<FacilityView> {
  return send(facilityPath(facilityId), 'PUT', facility);
}

export function listFacilityRecords(facilityId: string, signal?: AbortSignal): Promise<SetupRecordView[]> {
  return request(`${facilityPath(facilityId)}/records`, signal ? { signal } : {});
}

/** 倉庫的第一個儲位建好後，後端同時開通這座倉庫的收貨與出貨。 */
export function createStockLocation(facilityId: string, location: CodeAndName): Promise<StockLocationView> {
  return send(`${facilityPath(facilityId)}/locations`, 'POST', location);
}

export function updateStockLocation(facilityId: string, locationId: string, location: WithReason<CodeAndName>): Promise<StockLocationView> {
  return send(locationPath(facilityId, locationId), 'PUT', location);
}

export function listStockLocationRecords(facilityId: string, locationId: string, signal?: AbortSignal): Promise<SetupRecordView[]> {
  return request(`${locationPath(facilityId, locationId)}/records`, signal ? { signal } : {});
}

/** 倉庫的全部門口，包含已停用的。 */
export function listDockDoors(facilityId: string, signal?: AbortSignal): Promise<DockDoorView[]> {
  return request(`${facilityPath(facilityId)}/dock-doors`, signal ? { signal } : {});
}

/** 新增的門口一律是啟用的；停用用修改。 */
export function createDockDoor(facilityId: string, dockDoor: CodeAndName): Promise<DockDoorView> {
  return send(`${facilityPath(facilityId)}/dock-doors`, 'POST', dockDoor);
}

export function updateDockDoor(facilityId: string, dockDoorId: string, dockDoor: WithReason<DockDoorDetails>): Promise<DockDoorView> {
  return send(dockDoorPath(facilityId, dockDoorId), 'PUT', dockDoor);
}

export function listDockDoorRecords(facilityId: string, dockDoorId: string, signal?: AbortSignal): Promise<Array<SetupRecordView<DockDoorDetails>>> {
  return request(`${dockDoorPath(facilityId, dockDoorId)}/records`, signal ? { signal } : {});
}

export function getOutboundSettings(facilityId: string, signal?: AbortSignal): Promise<OutboundSettings> {
  return request(`${facilityPath(facilityId)}/outbound-settings`, signal ? { signal } : {});
}

export function updateOutboundSettings(facilityId: string, settings: WithReason<OutboundSettings>): Promise<OutboundSettings> {
  return send(`${facilityPath(facilityId)}/outbound-settings`, 'PUT', settings);
}

export function listOutboundSettingsRecords(facilityId: string, signal?: AbortSignal): Promise<OutboundSettingsRecordView[]> {
  return request(`${facilityPath(facilityId)}/outbound-settings/records`, signal ? { signal } : {});
}

export function createOwner(owner: OwnerDetails): Promise<OwnerView> {
  return send('/owners', 'POST', owner);
}

export function updateOwner(ownerId: string, owner: WithReason<OwnerDetails>): Promise<OwnerView> {
  return send(`/owners/${encodeURIComponent(ownerId)}`, 'PUT', owner);
}

export function listOwnerRecords(ownerId: string, signal?: AbortSignal): Promise<Array<SetupRecordView<OwnerDetails>>> {
  return request(`/owners/${encodeURIComponent(ownerId)}/records`, signal ? { signal } : {});
}

/** 全部物流商，包含已停用的。 */
export function listCarriers(signal?: AbortSignal): Promise<CarrierView[]> {
  return request('/carriers', signal ? { signal } : {});
}

/** 新增的物流商一律是啟用的；停用用修改。 */
export function createCarrier(carrier: Omit<CarrierDetails, 'disabled'>): Promise<CarrierView> {
  return send('/carriers', 'POST', carrier);
}

export function updateCarrier(carrierId: string, carrier: WithReason<CarrierDetails>): Promise<CarrierView> {
  return send(`/carriers/${encodeURIComponent(carrierId)}`, 'PUT', carrier);
}

export function listCarrierRecords(carrierId: string, signal?: AbortSignal): Promise<Array<SetupRecordView<CarrierDetails>>> {
  return request(`/carriers/${encodeURIComponent(carrierId)}/records`, signal ? { signal } : {});
}

function send<T>(path: string, method: 'POST' | 'PUT', body: object): Promise<T> {
  return request(path, { method, body: JSON.stringify(body) });
}

function facilityPath(facilityId: string) {
  return `/facilities/${encodeURIComponent(facilityId)}`;
}

function locationPath(facilityId: string, locationId: string) {
  return `${facilityPath(facilityId)}/locations/${encodeURIComponent(locationId)}`;
}

function dockDoorPath(facilityId: string, dockDoorId: string) {
  return `${facilityPath(facilityId)}/dock-doors/${encodeURIComponent(dockDoorId)}`;
}
