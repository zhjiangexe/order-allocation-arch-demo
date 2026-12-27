import type { ReactNode } from 'react';

import styles from './Field.module.css';

/** 標籤在上、輸入在下的一格。內容是 `Select` 時，另外用 `aria-label` 命名。 */
export function Field({ label, hint, wide = false, children }: {
  label: string; hint?: string | undefined; wide?: boolean; children: ReactNode;
}) {
  return <label className={wide ? `${styles.field} ${styles.wide}` : styles.field}>
    <span>{label}</span>
    {children}
    {hint ? <small>{hint}</small> : null}
  </label>;
}

export function TextField({ label, value, onChange, pattern = '.*\\S.*', maxLength = 255, required = true, hint, wide = false }: {
  label: string; value: string; onChange: (value: string) => void;
  pattern?: string; maxLength?: number; required?: boolean; hint?: string; wide?: boolean;
}) {
  return <Field label={label} hint={hint} wide={wide}>
    <input required={required} pattern={pattern} maxLength={maxLength} title={hint} value={value}
      onChange={event => onChange(event.target.value)} />
  </Field>;
}

/** 每次修改都會留下紀錄，因此修改類的操作都要說明原因。 */
export function ReasonField({ label = '原因', value, onChange }: { label?: string; value: string; onChange: (value: string) => void }) {
  return <TextField label={label} value={value} onChange={onChange} maxLength={512} wide />;
}
