import { useCallback, useEffect, useState } from 'react';

import { listPutbackWorks, type PutbackWork } from '../api/outbound';

/** 一座倉庫還沒放完的取消單。重新讀取時保留原本的清單，畫面不閃動。 */
export function usePutbackWorks(facilityId: string) {
  const [state, setState] = useState<{ works: PutbackWork[] | null; error: string | null }>({ works: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    listPutbackWorks(facilityId, controller.signal)
      .then(works => {
        if (!controller.signal.aborted) setState({ works, error: null });
      })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [facilityId, version]);
  return { ...state, reload };
}
