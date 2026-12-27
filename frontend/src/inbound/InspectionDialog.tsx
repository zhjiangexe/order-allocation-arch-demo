import { useState } from 'react';

import { completeInspection, confirmArrival, reinspectArrival } from '../api/inbound';
import type { ArrivalView, InboundOrderView, InspectionLine } from '../api/types';
import { ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { errorLabel } from '../i18n/labels';
import styles from './Inbound.module.css';
import { MoreExpectedChoice, type MoreExpected } from './MoreExpectedChoice';
import { OrderHeading } from './OrderHeading';
import { parseQuantity } from './parseQuantity';
import { acceptedInOtherArrivals, activeArrivals, decidedByStaff, excessesAfter, shortagesAfter } from './progress';

interface Row { skuCode: string; present: boolean; accepted: string; damaged: string }

/**
 * 記錄一車有哪些商品、良品與不良各幾件。
 *
 * <p>`arrival` 為 `null` 時會先記錄到倉再送出驗收。到倉成功但驗收失敗時，再按一次只會接著同一車，不會多出一車。
 */
export function InspectionDialog({ order, arrival, ownerName, productName, onDone, onClose }: {
  order: InboundOrderView; arrival: ArrivalView | null; ownerName: string; productName: (skuCode: string) => string;
  onDone: () => void; onClose: () => void;
}) {
  // 開啟後固定使用當時的入庫單，背景更新不會改變填到一半的內容。
  const [snapshot] = useState(() => ({ order, arrivalId: arrival?.arrivalId ?? null }));
  const [newArrivalId] = useState(() => crypto.randomUUID());
  const [arrived, setArrived] = useState(arrival !== null);
  const [rows, setRows] = useState<Row[]>(() => order.lines.map(line => {
    const inspected = arrival?.lines.find(candidate => candidate.skuCode === line.skuCode);
    return {
      skuCode: line.skuCode,
      present: inspected !== undefined && inspected.acceptedQuantity + inspected.damagedQuantity > 0,
      accepted: inspected ? String(inspected.acceptedQuantity) : '',
      damaged: String(inspected?.damagedQuantity ?? 0),
    };
  }));
  const [more, setMore] = useState<MoreExpected>('');
  const [reason, setReason] = useState('');
  const [confirmedExcess, setConfirmedExcess] = useState('');

  const again = arrival !== null && arrival.inspected !== null;
  const title = again ? `第 ${arrival.sequence} 車重新驗收` : arrival ? `驗收第 ${arrival.sequence} 車` : '到倉並完成驗收';
  const submitLabel = again ? '重新驗收' : arrival ? '完成驗收' : '到倉並完成驗收';

  const entered = rows.filter(row => row.present && row.accepted !== '')
    .map(row => ({ skuCode: row.skuCode, acceptedQuantity: Number(row.accepted) }));
  const shortages = shortagesAfter(snapshot.order, snapshot.arrivalId, entered);
  const signature = JSON.stringify(entered);
  const excessConfirmed = confirmedExcess === signature;
  // 還有別車等著驗收時一定還有貨，不必問；人員已決定不再收貨時維持原決定。
  const otherArrivalWaiting = activeArrivals(snapshot.order)
    .some(other => other.arrivalId !== snapshot.arrivalId && other.status === 'AWAITING_INSPECTION');
  const undecided = shortages.length > 0 && !decidedByStaff(snapshot.order);
  const asksMore = undecided && !otherArrivalWaiting && entered.length > 0;
  const absent = rows.filter(row => !row.present).map(row => productName(row.skuCode));

  function update(skuCode: string, change: Partial<Row>) {
    setRows(rows.map(row => (row.skuCode === skuCode ? { ...row, ...change } : row)));
  }

  async function save() {
    const lines = rows.filter(row => row.present).map((row): InspectionLine => {
      const acceptedQuantity = parseQuantity(row.accepted);
      const damagedQuantity = parseQuantity(row.damaged);
      const name = productName(row.skuCode);
      if (acceptedQuantity === null || damagedQuantity === null) throw new Error(`請填寫「${name}」的良品與不良數量，沒有就填 0。`);
      if (acceptedQuantity + damagedQuantity === 0) throw new Error(`「${name}」良品與不良都是 0。這車沒有的話，請取消勾選。`);
      return { skuCode: row.skuCode, acceptedQuantity, damagedQuantity };
    });
    if (lines.length === 0) throw new Error('請至少勾選一個這車有的商品。');
    if (asksMore && more === '') throw new Error('數量還沒到齊，請選擇會不會再送。');
    const excesses = excessesAfter(snapshot.order, snapshot.arrivalId, lines);
    if (excesses.length > 0 && !excessConfirmed) {
      setConfirmedExcess(signature);
      throw new Error(`${excesses.map(excess => `「${productName(excess.skuCode)}」比預告多 ${excess.quantity} 件`).join('、')}。請再點一次；確定沒錯，再按一次送出。`);
    }
    const moreExpected = undecided ? otherArrivalWaiting || more === 'yes' : null;
    const { inboundOrderId } = snapshot.order;
    if (again) return reinspectArrival(inboundOrderId, arrival.arrivalId, { lines, moreExpected, reason: reason.trim() });
    const arrivalId = snapshot.arrivalId ?? newArrivalId;
    if (!arrived) {
      await confirmArrival(inboundOrderId, arrivalId);
      setArrived(true);
    }
    try {
      return await completeInspection(inboundOrderId, arrivalId, { lines, moreExpected });
    } catch (cause) {
      if (snapshot.arrivalId !== null) throw cause;
      throw new Error(`車已經記錄到倉，但驗收還沒存好。再按一次會接著同一車。（${errorLabel(cause instanceof Error ? cause.message : String(cause))}）`);
    }
  }

  return <SaveDialog title={title} submitLabel={excessConfirmed ? '數量沒錯，確認送出' : submitLabel}
    save={save} onSaved={onDone} onClose={onClose}>
    <OrderHeading order={order} ownerName={ownerName} />
    <label className={styles.pick}>
      <input type="checkbox" checked={rows.every(row => row.present)}
        onChange={event => setRows(rows.map(row => ({ ...row, present: event.target.checked })))} />
      全選：每種商品這車都有
    </label>
    <table className={styles.entry}>
      <thead><tr><th>這車有</th><th>預告</th><th>良品</th><th>不良</th></tr></thead>
      <tbody>{rows.map(row => {
        const name = productName(row.skuCode);
        const expected = order.lines.find(line => line.skuCode === row.skuCode)!.expectedQuantity;
        const others = acceptedInOtherArrivals(snapshot.order, snapshot.arrivalId, row.skuCode);
        return <tr key={row.skuCode}>
          <td data-label="這車有"><label className={styles.pick}>
            <input type="checkbox" checked={row.present} onChange={event => update(row.skuCode, { present: event.target.checked })} />
            {name}
          </label></td>
          <td data-label="預告">{expected}{others > 0 ? `（其他車收 ${others}）` : ''}</td>
          <td data-label="良品"><QuantityInput label={`${name} 良品`} value={row.accepted}
            onChange={accepted => update(row.skuCode, { accepted, present: true })} /></td>
          <td data-label="不良"><QuantityInput label={`${name} 不良`} value={row.damaged}
            onChange={damaged => update(row.skuCode, { damaged, present: true })} /></td>
        </tr>;
      })}</tbody>
    </table>
    {entered.length > 0 && absent.length > 0 ? <p className={styles.note}>本車未到：{absent.join('、')}</p> : null}
    {asksMore ? <MoreExpectedChoice shortages={shortages} productName={productName} value={more} onChange={setMore} /> : null}
    {again ? <ReasonField label="為什麼要重新驗收？" value={reason} onChange={setReason} /> : null}
  </SaveDialog>;
}

function QuantityInput({ label, value, onChange }: { label: string; value: string; onChange: (value: string) => void }) {
  return <input className={styles.quantity} aria-label={label} inputMode="numeric" value={value}
    onChange={event => onChange(event.target.value)} />;
}
