import styles from './Inbound.module.css';
import type { Shortage } from './progress';

export type MoreExpected = '' | 'yes' | 'no';

/** 良品還沒到齊時，由人員決定還會不會再送；不替使用者預選。 */
export function MoreExpectedChoice({ shortages, productName, value, onChange }: {
  shortages: readonly Shortage[]; productName: (skuCode: string) => string; value: MoreExpected; onChange: (value: MoreExpected) => void;
}) {
  return <fieldset className={styles.choice}>
    <legend>還差：{shortages.map(shortage => `${productName(shortage.skuCode)} ${shortage.quantity} 件`).join('、')}</legend>
    <label className={styles.pick}>
      <input type="radio" name="more-expected" checked={value === 'yes'} onChange={() => onChange('yes')} />
      還會再送，繼續等下一車
    </label>
    <label className={styles.pick}>
      <input type="radio" name="more-expected" checked={value === 'no'} onChange={() => onChange('no')} />
      不會再送，結束這張單（之後不能再收，要另外開單）
    </label>
  </fieldset>;
}
