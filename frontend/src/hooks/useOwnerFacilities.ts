import { useEffect, useState } from 'react';

import { listFacilities, listStockLocations } from '../api/client';
import { useOwnerSession } from '../owner/OwnerSession';
import type { Warehouse } from './useWarehouses';

/** 看得到的貨主正在使用的倉庫與儲位；貨主人員不能查全部倉庫，所以從貨主去查。 */
export function useOwnerFacilities() {
  const owners = useOwnerSession()?.owners;
  const [state, setState] = useState<{ facilities: Warehouse[] | null; error: string | null }>({ facilities: null, error: null });
  useEffect(() => {
    if (!owners) return;
    let cancelled = false;
    Promise.all(owners.map(owner => listFacilities(owner.ownerId)))
      .then(found => Promise.all([...new Map(found.flat().map(facility => [facility.facilityId, facility])).values()]
        .map(async facility => ({ ...facility, locations: await listStockLocations(facility.facilityId) }))))
      .then(facilities => { if (!cancelled) setState({ facilities, error: null }); })
      .catch((cause: unknown) => {
        if (!cancelled) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => { cancelled = true; };
  }, [owners]);
  return state;
}
