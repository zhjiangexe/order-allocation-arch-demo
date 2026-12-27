import { describe, expect, it } from 'vitest';

import { arrival, inboundOrder, putaway } from '../test/inbound';
import { excessesAfter, nextStep, remainingToPutAway, shortagesAfter } from './progress';

const inspected = (acceptedQuantity: number, putawayQuantity = 0) =>
  [{ skuCode: 'TEA-500', acceptedQuantity, damagedQuantity: 0, putawayQuantity }];

describe('nextStep', () => {
  it('先排除問題，再驗收，再上架，最後才是等車', () => {
    const waiting = arrival({ arrivalId: 'a', sequence: 2 });
    const shelving = arrival({ arrivalId: 'b', status: 'PUTTING_AWAY', lines: inspected(10, 4), putaways: [putaway()] });
    const broken = arrival({ arrivalId: 'c', status: 'STOCK_UPDATING', putaways: [putaway({ status: 'NEEDS_ATTENTION' })] });

    expect(nextStep(inboundOrder({ arrivals: [waiting, shelving, broken] }))).toEqual({ kind: 'check-problem' });
    expect(nextStep(inboundOrder({ arrivals: [shelving, waiting] }))).toEqual({ kind: 'inspect', arrival: waiting });
    expect(nextStep(inboundOrder({ arrivals: [shelving] }))).toEqual({ kind: 'put-away', arrival: shelving });
    expect(nextStep(inboundOrder())).toEqual({ kind: 'arrive-and-inspect' });
  });

  it('已不再收貨且都上架完，沒有下一步', () => {
    const receivingClosed = { type: 'ALL_RECEIVED' as const, reason: null, at: '', userId: null };
    expect(nextStep(inboundOrder({ receivingClosed, arrivals: [arrival({ status: 'STOCKED', lines: inspected(10, 10) })] }))).toBeNull();
  });
});

describe('數量', () => {
  it('提前結束的車，剩下的良品不再算待上架', () => {
    expect(remainingToPutAway(arrival({ status: 'PUTTING_AWAY', lines: inspected(10, 4) }))).toBe(6);
    expect(remainingToPutAway(arrival({ status: 'STOCKED', lines: inspected(10, 4) }))).toBe(0);
  });

  it('加上其他車已收的，撤回的車不算；重新驗收時取代同一車原本的數量', () => {
    const order = inboundOrder({ arrivals: [
      arrival({ arrivalId: 'a', status: 'AWAITING_PUTAWAY', lines: inspected(6) }),
      arrival({ arrivalId: 'b', status: 'WITHDRAWN', lines: inspected(9) }),
    ] });
    expect(shortagesAfter(order, null, [{ skuCode: 'TEA-500', acceptedQuantity: 3 }]))
      .toEqual([{ skuCode: 'TEA-500', quantity: 1 }, { skuCode: 'CUP-1', quantity: 5 }]);
    expect(shortagesAfter(order, 'a', [{ skuCode: 'TEA-500', acceptedQuantity: 3 }]))
      .toEqual([{ skuCode: 'TEA-500', quantity: 7 }, { skuCode: 'CUP-1', quantity: 5 }]);
    expect(excessesAfter(order, null, [{ skuCode: 'TEA-500', acceptedQuantity: 6 }])).toEqual([{ skuCode: 'TEA-500', quantity: 2 }]);
  });
});
