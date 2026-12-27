import { useCallback, useEffect, useState } from 'react';

import { listStockLocations } from '../api/client';
import type { FacilityView, StockLocationView } from '../api/types';
import { listAllFacilities } from '../api/warehouseSetup';

export interface Warehouse extends FacilityView {
  locations: readonly StockLocationView[];
}

/** 全部倉庫與各自的儲位；重新載入時保留原本的內容，畫面不閃動。 */
export function useWarehouses() {
  const [warehouses, setWarehouses] = useState<Warehouse[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);

  useEffect(() => {
    const controller = new AbortController();
    listAllFacilities(controller.signal)
      .then(facilities => Promise.all(facilities.map(async facility => (
        { ...facility, locations: await listStockLocations(facility.facilityId, controller.signal) }))))
      .then(loaded => { if (!controller.signal.aborted) { setWarehouses(loaded); setError(null); } })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
      });
    return () => controller.abort();
  }, [version]);

  return { warehouses, error, reload };
}
