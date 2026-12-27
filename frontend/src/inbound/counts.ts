import { useSyncExternalStore } from 'react';

import { getInboundOrderCounts } from '../api/inbound';
import type { InboundOrderCounts } from '../api/types';

let counts: InboundOrderCounts | null = null;
let latest = 0;
const listeners = new Set<() => void>();

/** 選單與清單分頁共用同一份數量；操作完成後重新讀取。讀取失敗時保留上次的數量。 */
export async function refreshInboundCounts(): Promise<void> {
  const version = ++latest;
  try {
    const next = await getInboundOrderCounts();
    if (version !== latest) return;
    counts = next;
    listeners.forEach(listener => listener());
  } catch { /* 數量只供參考，清單本身會顯示錯誤。 */ }
}

export function useInboundCounts(): InboundOrderCounts | null {
  return useSyncExternalStore(
    listener => { listeners.add(listener); return () => listeners.delete(listener); },
    () => counts,
  );
}
