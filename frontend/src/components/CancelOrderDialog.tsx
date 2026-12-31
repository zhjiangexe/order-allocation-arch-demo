import { useRef, useState } from 'react';

import { cancelOrder, type OrderCancellation } from '../api/client';
import { ReasonField } from './Field';
import { SaveDialog } from './SaveDialog';

/** 送出失敗後用同樣的原因再送，會是同一筆申請；改了原因就是新的一筆。 */
export function CancelOrderDialog({ order, onRequested, onClose }: {
  order: { orderId: string; externalOrderNo: string }; onRequested: () => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  const lastRequest = useRef<OrderCancellation | null>(null);

  function save() {
    const trimmed = reason.trim();
    if (lastRequest.current?.reason !== trimmed) {
      lastRequest.current = { requestId: crypto.randomUUID(), requestedAt: new Date().toISOString(), reason: trimmed };
    }
    return cancelOrder(order.orderId, lastRequest.current);
  }

  return <SaveDialog title={`取消訂單 ${order.externalOrderNo}`} submitLabel="確認取消訂單" closeLabel="返回"
    save={save} onSaved={onRequested} onClose={onClose}>
    <p>送出後倉庫會停止處理這張單，不能再恢復。要出貨請重新下單。</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}
