import { useCallback, useEffect, useState } from 'react';

import { listReleaseQueue, type ReleaseQueueEntry } from '../api/outbound';

/** 一座倉庫還在處理的出貨單。重新讀取時保留原本的清單，畫面不閃動。 */
export function useReleaseQueue(facilityId: string, ownerId: string) {
  const [state, setState] = useState<{ entries: ReleaseQueueEntry[] | null; error: string | null }>({ entries: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    listReleaseQueue(facilityId, ownerId, controller.signal)
      .then(entries => {
        if (!controller.signal.aborted) setState({ entries, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, ownerId, version]);
  return { ...state, reload };
}
