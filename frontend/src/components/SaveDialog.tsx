import { useId } from 'react';
import type { FormEvent, ReactNode } from 'react';

import { useAsyncAction } from '../hooks/useAsyncAction';
import { errorLabel } from '../i18n/labels';
import { FormDialog } from './FormDialog';
import styles from './SaveDialog.module.css';

/** 開啟就顯示的表單視窗。`save` 丟出的錯誤顯示在表單下方，填好的內容保留。 */
export function SaveDialog<T>({ title, submitLabel, closeLabel, blocked = false, save, onSaved, onClose, children }: {
  title: string; submitLabel?: string; closeLabel?: string; blocked?: boolean;
  save: () => Promise<T>; onSaved: (result: T) => void; onClose: () => void; children: ReactNode;
}) {
  const formId = useId();
  // 包一層物件：成功時一定不是 null，才能和失敗區分。
  const { state, run } = useAsyncAction(async (action: () => Promise<T>) => ({ saved: await action() }));
  const pending = state.status === 'pending';

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending || blocked) return;
    const result = await run(save);
    if (result) onSaved(result.saved);
  }

  return <FormDialog title={title} {...(submitLabel ? { submitLabel } : {})} {...(closeLabel ? { closeLabel } : {})} open confirmDiscard pending={pending} blocked={blocked}
    formId={formId} onClose={onClose}>
    <form id={formId} onSubmit={event => void submit(event)}>
      <fieldset disabled={pending} className={styles.form}>
        {children}
        {state.status === 'failure' ? <p role="alert" className={styles.error}>{errorLabel(state.message)}</p> : null}
      </fieldset>
    </form>
  </FormDialog>;
}
