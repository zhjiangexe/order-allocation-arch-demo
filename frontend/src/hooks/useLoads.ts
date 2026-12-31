import { useCallback, useEffect, useState } from 'react';

import { listLoads, type OutboundLoad } from '../api/outbound';
import type { DockDoorView } from '../api/types';
import { listDockDoors } from '../api/warehouseSetup';

/** 一座倉庫的班車與門口（門口包含已停用的）。重新讀取時保留原本的清單，畫面不閃動。 */
export function useLoads(facilityId: string) {
  const [state, setState] = useState<{ loads: OutboundLoad[] | null; dockDoors: DockDoorView[]; error: string | null }>(
    { loads: null, dockDoors: [], error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    Promise.all([listLoads(facilityId, controller.signal), listDockDoors(facilityId, controller.signal)])
      .then(([loads, dockDoors]) => {
        if (!controller.signal.aborted) setState({ loads, dockDoors, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, version]);
  return { ...state, reload };
}
