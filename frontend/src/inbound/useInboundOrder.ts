import { useCallback, useEffect, useState } from 'react';

import { getInboundOrder, listInboundOrderRecords } from '../api/inbound';
import { ApiError } from '../api/client';
import type { InboundOrderRecordView, InboundOrderView } from '../api/types';
import { refreshInboundCounts } from './counts';
import { isStockUpdating } from './progress';

const POLL_INTERVAL_MS = 2000;

/** 只在有上架紀錄「庫存更新中」時，每次查詢結束約 2 秒後再查一次；切到別的分頁時暫停。 */
export function useInboundOrder(inboundOrderId: string) {
  const [state, setState] = useState<{ order: InboundOrderView | null; records: InboundOrderRecordView[]; error: string | null }>(
    { order: null, records: [], error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);

  useEffect(() => {
    const controller = new AbortController();
    let timer: ReturnType<typeof setTimeout> | undefined;
    let polling = false;
    async function load() {
      clearTimeout(timer);
      try {
        const [order, records] = await Promise.all([
          getInboundOrder(inboundOrderId, controller.signal), listInboundOrderRecords(inboundOrderId, controller.signal),
        ]);
        if (controller.signal.aborted) return;
        setState({ order, records, error: null });
        const updating = isStockUpdating(order);
        if (polling && !updating) void refreshInboundCounts();
        polling = updating;
        if (polling && !document.hidden) timer = setTimeout(() => void load(), POLL_INTERVAL_MS);
      } catch (cause) {
        if (controller.signal.aborted) return;
        polling = false;
        const error = cause instanceof ApiError && cause.status === 404 ? '找不到這張入庫單。'
          : cause instanceof Error ? cause.message : String(cause);
        setState(previous => ({ ...previous, error }));
      }
    }
    const resume = () => { if (!document.hidden && polling) void load(); };
    document.addEventListener('visibilitychange', resume);
    void load();
    return () => {
      clearTimeout(timer);
      controller.abort();
      document.removeEventListener('visibilitychange', resume);
    };
  }, [inboundOrderId, version]);

  return { ...state, reload };
}
