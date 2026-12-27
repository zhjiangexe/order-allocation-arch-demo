import { useState } from 'react';

import { correctStock, type StockCorrection } from '../api/stock';
import type { StockBatchView, StockLocationView } from '../api/types';
import styles from '../inbound/Inbound.module.css';
import { parseQuantity } from '../inbound/parseQuantity';
import { Field, ReasonField, TextField } from './Field';
import { SaveDialog } from './SaveDialog';
import { Select, SelectOption } from './Select';

const PROBLEMS = { quantity: '數量不對', location: '放在別的儲位', expiry: '效期寫錯' } as const;
type Problem = keyof typeof PROBLEMS;

/** 庫存和實物不同時的更正。已保留給訂單的數量不能動，更正前後都會留下紀錄。 */
export function StockCorrectionDialog({ batch, productName, locations, onDone, onClose }: {
  batch: StockBatchView; productName: string; locations: readonly StockLocationView[]; onDone: () => void; onClose: () => void;
}) {
  // 開啟後固定使用當時的數量：人員是看著這個數字去點貨的。
  const [snapshot] = useState(batch);
  const [correctionId] = useState(() => crypto.randomUUID());
  const [problem, setProblem] = useState<Problem>('quantity');
  const [quantity, setQuantity] = useState('');
  const [locationId, setLocationId] = useState('');
  const [expiryDate, setExpiryDate] = useState('');
  const [reason, setReason] = useState('');
  const { onHandQuantity, reservedQuantity } = snapshot;
  const free = onHandQuantity - reservedQuantity;
  const otherLocations = locations.filter(location => location.locationId !== snapshot.locationId);

  function correction(): StockCorrection {
    const count = parseQuantity(quantity);
    const shared = { correctionId, reason: reason.trim() };
    if (problem === 'quantity') {
      if (count === null) throw new Error('請填寫實際點到的件數。');
      if (count < reservedQuantity) throw new Error(`有 ${reservedQuantity} 件已保留給訂單，不能少於這個數量。`);
      if (count === onHandQuantity) throw new Error('數量沒有改變。');
      return { type: problem, ...shared, expectedOnHandQuantity: onHandQuantity, actualOnHandQuantity: count };
    }
    if (!count || count > free) throw new Error(`請填 1 到 ${free} 的件數。`);
    if (problem === 'location') {
      if (locationId === '') throw new Error('請選擇實際的儲位。');
      return { type: problem, ...shared, quantity: count, actualLocationId: locationId };
    }
    if (expiryDate === '' || expiryDate === snapshot.expiryDate) throw new Error('請填寫正確的效期。');
    return { type: problem, ...shared, quantity: count, actualExpiryDate: expiryDate };
  }

  function choose(next: Problem) {
    setProblem(next);
    setQuantity(next === 'quantity' ? '' : String(free));
  }

  return <SaveDialog title="更正庫存" submitLabel="更正" save={async () => correctStock(snapshot.stockQuantId, correction())}
    onSaved={onDone} onClose={onClose}>
    <p className={styles.big}>{productName}　{locations.find(location => location.locationId === snapshot.locationId)?.name ?? snapshot.locationId}</p>
    <p className={styles.full}>入庫日 {snapshot.inDate}，{snapshot.expiryDate ? `效期 ${snapshot.expiryDate}` : '沒有效期'}。
      現在記錄 {onHandQuantity} 件{reservedQuantity > 0 ? `，其中 ${reservedQuantity} 件已保留給訂單，不能更正` : ''}。</p>
    <fieldset className={styles.choice}>
      <legend>哪裡不對？</legend>
      {(Object.keys(PROBLEMS) as Problem[])
        .filter(option => option === 'quantity' || (free > 0 && (option === 'location' ? otherLocations.length > 0 : snapshot.expiryDate !== null)))
        .map(option => <label key={option} className={styles.pick}>
          <input type="radio" name="problem" checked={problem === option} onChange={() => choose(option)} />{PROBLEMS[option]}
        </label>)}
    </fieldset>
    <TextField label={problem === 'quantity' ? '實際總共幾件' : '幾件要更正'} value={quantity} onChange={setQuantity} />
    {problem === 'location' ? <Field label="實際的儲位">
      <Select aria-label="實際的儲位" value={locationId} onValueChange={setLocationId}>
        {otherLocations.map(location => <SelectOption key={location.locationId} value={location.locationId}>{location.name}（{location.code}）</SelectOption>)}
      </Select>
    </Field> : null}
    {problem === 'expiry' ? <Field label="正確的效期"><input type="date" required value={expiryDate}
      onChange={event => setExpiryDate(event.target.value)} /></Field> : null}
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}
