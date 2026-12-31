import { useEffect, useId, useRef } from 'react';
import type { ReactNode } from 'react';

import styles from './FormDialog.module.css';

/** 用視窗顯示一份紀錄：清單長的時候，放在清單下面會看不到。 */
export function RecordsDialog({ title, onClose, children }: { title: string; onClose: () => void; children: ReactNode }) {
  const dialog = useRef<HTMLDialogElement>(null);
  const titleId = useId();
  useEffect(() => {
    const element = dialog.current!;
    element.showModal();
    return () => element.close();
  }, []);
  return <dialog ref={dialog} className={styles.dialog} aria-labelledby={titleId}
    onCancel={event => { event.preventDefault(); onClose(); }}>
    <header className={styles.header}><h2 id={titleId}>{title}</h2></header>
    <div className={styles.content}>{children}</div>
    <footer className={styles.footer}><button type="button" onClick={onClose}>關閉</button></footer>
  </dialog>;
}
