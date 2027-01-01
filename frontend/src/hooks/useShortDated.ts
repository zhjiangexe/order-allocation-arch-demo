import { useCallback, useEffect, useState } from 'react';

import { listShortDatedShipments, type ShortDatedShipment } from '../api/outbound';
import { listShortDatedStock, type ShortDatedStock } from '../api/stock';

interface ShortDated { shipments: ShortDatedShipment[]; stock: ShortDatedStock[] }

/** 一個貨主在等他決定的出貨單，以及快到期的庫存。重新讀取時保留原本的清單，畫面不閃動。 */
export function useShortDated(ownerId: string) {
  const [state, setState] = useState<{ data: ShortDated | null; error: string | null }>({ data: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    Promise.all([listShortDatedShipments(ownerId, controller.signal), listShortDatedStock(ownerId, controller.signal)])
      .then(([shipments, stock]) => { if (!controller.signal.aborted) setState({ data: { shipments, stock }, error: null }); })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [ownerId, version]);
  return { ...state, reload };
}
