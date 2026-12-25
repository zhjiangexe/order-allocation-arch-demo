import { useId, useState } from 'react';
import type { FormEvent } from 'react';

import styles from './LoginPage.module.css';
import { InvalidCredentialsError, signIn } from './session';

export function LoginPage({ expired }: { expired: boolean }) {
  const usernameId = useId();
  const passwordId = useId();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [pending, setPending] = useState(false);
  const [error, setError] = useState<string | null>(null);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (pending) return;
    setPending(true);
    setError(null);
    try {
      await signIn(username, password);
    } catch (cause) {
      setPassword('');
      setError(cause instanceof InvalidCredentialsError ? '帳號或密碼錯誤。' : '目前無法登入，請稍後再試。');
    } finally {
      setPending(false);
    }
  }

  return <form className={styles.form} onSubmit={event => void submit(event)}>
    <h1 className={styles.title}>ALLOCATION!</h1>
    {expired ? <p role="status">登入已過期，請重新登入。以同一帳號登入可繼續剛才的操作。</p> : null}
    <label className={styles.field} htmlFor={usernameId}>帳號
      <input id={usernameId} className={styles.input} value={username} onChange={event => setUsername(event.target.value)}
        autoComplete="username" autoCapitalize="none" maxLength={64} required autoFocus />
    </label>
    <label className={styles.field} htmlFor={passwordId}>密碼
      <input id={passwordId} className={styles.input} type="password" value={password}
        onChange={event => setPassword(event.target.value)} autoComplete="current-password" maxLength={200} required />
    </label>
    {error ? <p className={styles.error} role="alert">{error}</p> : null}
    <button className={styles.submit} type="submit" disabled={pending}>{pending ? '登入中…' : '登入'}</button>
  </form>;
}
