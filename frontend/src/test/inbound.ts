import type { ArrivalView, InboundOrderView, PutawayView } from '../api/types';

const ACTION = { at: '2026-12-27T02:00:00Z', userId: 'user', reason: null };

export function putaway(overrides: Partial<PutawayView> = {}): PutawayView {
  return { putawayId: 'putaway-1', skuCode: 'TEA-500', locationId: 'location-1', inDate: '2026-12-27', expiryDate: '2027-06-30',
    quantity: 4, status: 'STOCKED', putAway: ACTION, ...overrides };
}

export function arrival(overrides: Partial<ArrivalView> = {}): ArrivalView {
  return { arrivalId: 'arrival-1', sequence: 1, status: 'AWAITING_INSPECTION', arrived: ACTION, withdrawn: null, inspected: null,
    putawayClosed: null, lines: [], putaways: [], ...overrides };
}

/** 預告烏龍茶 10 件、馬克杯 5 件；累計數量由各車算出。 */
export function inboundOrder(overrides: Partial<InboundOrderView> = {}): InboundOrderView {
  const arrivals = overrides.arrivals ?? [];
  const lines = [['TEA-500', 10], ['CUP-1', 5]].map(([skuCode, expected]) => {
    const inspected = arrivals.filter(one => one.status !== 'WITHDRAWN').flatMap(one => one.lines).filter(line => line.skuCode === skuCode);
    const sum = (field: 'acceptedQuantity' | 'damagedQuantity' | 'putawayQuantity') => inspected.reduce((total, line) => total + line[field], 0);
    const expectedQuantity = Number(expected);
    return { skuCode: String(skuCode), expectedQuantity, acceptedQuantity: sum('acceptedQuantity'), damagedQuantity: sum('damagedQuantity'),
      putawayQuantity: sum('putawayQuantity'), outstandingQuantity: Math.max(0, expectedQuantity - sum('acceptedQuantity')),
      excessQuantity: Math.max(0, sum('acceptedQuantity') - expectedQuantity) };
  });
  return { inboundOrderId: 'order-1', ownerId: 'owner-1', facilityId: 'facility-1', externalOrderNo: 'PO-1', expectedArrivalDate: '2026-12-27',
    note: null, status: 'AWAITING_ARRIVAL', overdue: false, created: ACTION, cancelled: null, receivingClosed: null, lines, arrivals, ...overrides };
}
