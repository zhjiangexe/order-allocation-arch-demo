import { useEffect, useState } from 'react';

import type { FacilityView } from '../api/types';
import { listAllFacilities } from '../api/warehouseSetup';

/** 全部倉庫，不含儲位。 */
export function useFacilities() {
  const [state, setState] = useState<{ facilities: FacilityView[] | null; error: string | null }>({ facilities: null, error: null });
  useEffect(() => {
    const controller = new AbortController();
    listAllFacilities(controller.signal)
      .then(facilities => setState({ facilities, error: null }))
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState({ facilities: null, error: cause instanceof Error ? cause.message : String(cause) });
      });
    return () => controller.abort();
  }, []);
  return state;
}
