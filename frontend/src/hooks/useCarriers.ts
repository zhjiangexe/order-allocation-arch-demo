import { useCallback, useEffect, useState } from 'react';

import type { CarrierView } from '../api/types';
import { listCarriers } from '../api/warehouseSetup';
import { deliveryMethodLabel } from '../i18n/labels';

/** 全部物流商，包含已停用的；重新載入時保留原本的內容，畫面不閃動。 */
export function useCarriers() {
  const [carriers, setCarriers] = useState<CarrierView[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);

  useEffect(() => {
    const controller = new AbortController();
    listCarriers(controller.signal)
      .then(loaded => { if (!controller.signal.aborted) { setCarriers(loaded); setError(null); } })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
      });
    return () => controller.abort();
  }, [version]);

  return { carriers, error, reload };
}

/** 「怎麼送」顯示的字：交給物流商時是那一家的名稱，名稱還沒載入時先說是物流商。 */
export function deliveryLabel(
  delivery: { deliveryMethod: string; carrierId: string | null }, carriers: readonly CarrierView[] | null,
): string {
  const carrier = carriers?.find(candidate => candidate.carrierId === delivery.carrierId);
  return carrier ? `${carrier.name}（${carrier.code}）` : deliveryMethodLabel(delivery.deliveryMethod);
}
