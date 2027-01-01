import { useCallback, useEffect, useState } from 'react';

import { listRecounts } from '../api/stock';
import type { StockRecount } from '../api/types';

/** 一座倉庫還沒複查完的，以及最近完成的。重新讀取時保留原本的清單，畫面不閃動。 */
export function useRecounts(facilityId: string) {
  const [state, setState] = useState<{ recounts: StockRecount[] | null; error: string | null }>({ recounts: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    listRecounts(facilityId, controller.signal)
      .then(recounts => {
        if (!controller.signal.aborted) setState({ recounts, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, version]);
  return { ...state, reload };
}
