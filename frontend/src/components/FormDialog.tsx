import { useEffect, useId, useRef, useState } from 'react';
import type { ReactNode } from 'react';
import styles from './FormDialog.module.css';

/**
 * @param closeLabel 視窗本身就是在取消某件事時換個說法，免得和送出混淆
 * @param confirmDiscard 填過內容後第一次關閉只提醒，再按一次才放棄
 */
export function FormDialog({ title, submitLabel = '送出', closeLabel = '取消', open, pending, blocked = false, confirmDiscard = false, formId, onClose, children }: {
  title: string; submitLabel?: string; closeLabel?: string; open: boolean; pending: boolean; blocked?: boolean; confirmDiscard?: boolean;
  formId: string; onClose: () => void; children: ReactNode;
}) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  const [edited, setEdited] = useState(false);
  const [warned, setWarned] = useState(false);
  useEffect(() => {
    if (!open) return;
    const element = dialog.current!;
    const previous = document.activeElement;
    const overflow = document.body.style.overflow;
    element.showModal();
    document.body.style.overflow = 'hidden';
    return () => {
      element.close();
      document.body.style.overflow = overflow;
      if (previous instanceof HTMLElement && previous.isConnected) previous.focus();
    };
  }, [open]);
  function requestClose() {
    if (pending) return;
    if (confirmDiscard && edited && !warned) setWarned(true);
    else onClose();
  }
  return <dialog ref={dialog} className={styles.dialog} aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); requestClose(); }}>
    <header className={styles.header}><h2 id={titleId}>{title}</h2></header>
    <div className={styles.content} onInput={() => { setEdited(true); setWarned(false); }}>{children}</div>
    <footer className={styles.footer}>
      {warned ? <p role="alert" className={styles.warning}>填好的內容還沒送出。再按一次「{closeLabel}」就會放棄。</p> : null}
      <button type="button" disabled={pending} onClick={requestClose}>{closeLabel}</button>
      <button type="submit" form={formId} disabled={pending || blocked} className={styles.submit}>
        {pending ? '送出中…' : submitLabel}
      </button>
    </footer>
  </dialog>;
}
