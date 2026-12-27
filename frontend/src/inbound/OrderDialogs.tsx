import { useState } from 'react';

import { adjustAcceptedQuantity, confirmArrival, updateInboundOrderNote } from '../api/inbound';
import type { ArrivalView, InboundOrderView } from '../api/types';
import { ReasonField, TextField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { errorLabel } from '../i18n/labels';
import styles from './Inbound.module.css';
import { MoreExpectedChoice, type MoreExpected } from './MoreExpectedChoice';
import { OrderHeading } from './OrderHeading';
import { parseQuantity } from './parseQuantity';
import { shortagesAfter } from './progress';

/** 只需要說明原因的操作：取消、結束、剩下的不上架。 */
export function ReasonDialog({ title, description, save, onDone, onClose }: {
  title: string; description: string; save: (reason: string) => Promise<unknown>; onDone: () => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  return <SaveDialog title={title} submitLabel={title} save={() => save(reason.trim())} onSaved={onDone} onClose={onClose}>
    <p className={styles.full}>{description}</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

export function NoteDialog({ order, onDone, onClose }: { order: InboundOrderView; onDone: () => void; onClose: () => void }) {
  const [note, setNote] = useState(order.note ?? '');
  return <SaveDialog title="修改備註" submitLabel="儲存備註" onSaved={onDone} onClose={onClose}
    save={() => updateInboundOrderNote(order.inboundOrderId, note.trim() || null)}>
    <TextField label="備註" value={note} onChange={setNote} required={false} pattern=".*" maxLength={1000} wide />
  </SaveDialog>;
}

/**
 * 一車送來一張或多張入庫單時記錄到倉；驗收之後再做。
 *
 * <p>每張單各自送出並記住編號。部分失敗時，再按一次只送還沒成功的單。
 */
export function ArrivalDialog({ orders, ownerName, productName, onDone, onClose }: {
  orders: readonly InboundOrderView[]; ownerName: (ownerId: string) => string; productName?: (skuCode: string) => string;
  onDone: () => void; onClose: () => void;
}) {
  const [arrivals] = useState(() => orders.map(order => ({ order, arrivalId: crypto.randomUUID() })));
  const [sent, setSent] = useState<ReadonlySet<string>>(new Set());

  async function save() {
    const done = new Set(sent);
    const failures: string[] = [];
    for (const { order, arrivalId } of arrivals) {
      if (done.has(arrivalId)) continue;
      try {
        await confirmArrival(order.inboundOrderId, arrivalId);
        done.add(arrivalId);
      } catch (cause) {
        failures.push(`${order.externalOrderNo}：${errorLabel(cause instanceof Error ? cause.message : String(cause))}`);
      }
    }
    setSent(done);
    if (failures.length > 0) throw new Error(`${failures.join(' ')} 再按一次只會送還沒成功的。`);
    return done;
  }

  return <SaveDialog title="記錄到倉" submitLabel={`確認 ${arrivals.length} 張到倉`} save={save} onSaved={onDone} onClose={onClose}>
    <p className={styles.full}>先記錄車已經到了，之後再驗收。</p>
    <ul className={styles.review}>{arrivals.map(({ order, arrivalId }) => <li key={arrivalId}>
      <OrderHeading order={order} ownerName={ownerName(order.ownerId)} />
      {order.lines.map(line => `${productName?.(line.skuCode) ?? line.skuCode} ${line.expectedQuantity} 件`).join('、')}
      {sent.has(arrivalId) ? <span className={styles.ok}>　已記錄</span> : null}
    </li>)}</ul>
  </SaveDialog>;
}

export function AdjustmentDialog({ order, arrival, skuCode, productName, onDone, onClose }: {
  order: InboundOrderView; arrival: ArrivalView; skuCode: string; productName: (skuCode: string) => string;
  onDone: () => void; onClose: () => void;
}) {
  const [line] = useState(() => arrival.lines.find(candidate => candidate.skuCode === skuCode)!);
  const [accepted, setAccepted] = useState(String(line.acceptedQuantity));
  const [more, setMore] = useState<MoreExpected>('');
  const [reason, setReason] = useState('');
  const quantity = parseQuantity(accepted);
  const shortages = quantity === null ? [] : shortagesAfter(order, arrival.arrivalId, arrival.lines
    .map(existing => (existing.skuCode === skuCode ? { skuCode, acceptedQuantity: quantity } : existing)));
  // 只有因到齊而自動結束的單，調低後才需要重新決定。
  const asksMore = order.receivingClosed?.type === 'ALL_RECEIVED' && shortages.length > 0;

  async function save() {
    if (quantity === null || quantity < line.putawayQuantity) throw new Error(`請填 ${line.putawayQuantity} 以上的數量。`);
    if (quantity === line.acceptedQuantity) throw new Error('數量沒有改變。');
    if (asksMore && more === '') throw new Error('數量還沒到齊，請選擇會不會再送。');
    return adjustAcceptedQuantity(order.inboundOrderId, arrival.arrivalId, {
      skuCode, acceptedQuantity: quantity, moreExpected: asksMore ? more === 'yes' : null, reason: reason.trim(),
    });
  }

  return <SaveDialog title="更正良品數量" submitLabel="更正" save={save} onSaved={onDone} onClose={onClose}>
    <p className={styles.big}>{productName(skuCode)}</p>
    <p className={styles.full}>目前良品 {line.acceptedQuantity} 件，其中 {line.putawayQuantity} 件已上架，所以不能低於 {line.putawayQuantity}。</p>
    <TextField label="正確的良品數量" value={accepted} onChange={setAccepted} />
    {asksMore ? <MoreExpectedChoice shortages={shortages} productName={productName} value={more} onChange={setMore} /> : null}
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}
