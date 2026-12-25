/**
 * 登入、登出與通行證只在這個檔案處理，其他程式只透過 authorizedFetch 呼叫 API。
 * 改用 Keycloak 等 OIDC provider 時，替換這裡的 signIn／signOut 即可。
 */
const STORAGE_KEY = 'archone.accessToken';

export interface CurrentUser {
  userId: string;
  displayName: string;
  role: 'WAREHOUSE_STAFF' | 'OWNER_STAFF' | 'SYSTEM_SUPPORT';
}

export class InvalidCredentialsError extends Error {}

let accessToken = savedAccessToken();
const listeners = new Set<() => void>();

function savedAccessToken() {
  try { return sessionStorage.getItem(STORAGE_KEY); } catch { return null; }
}

function setAccessToken(value: string | null) {
  accessToken = value;
  try {
    if (value === null) sessionStorage.removeItem(STORAGE_KEY);
    else sessionStorage.setItem(STORAGE_KEY, value);
  } catch { /* 無法儲存時，重新整理後需要重新登入，本次操作不受影響。 */ }
  listeners.forEach(listener => listener());
}

export function getAccessToken() {
  return accessToken;
}

export function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => { listeners.delete(listener); };
}

export async function signIn(username: string, password: string): Promise<void> {
  const response = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  });
  if (response.status === 401) throw new InvalidCredentialsError();
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  setAccessToken(((await response.json()) as { accessToken: string }).accessToken);
}

export function signOut() {
  setAccessToken(null);
}

export async function getCurrentUser(): Promise<CurrentUser> {
  const response = await authorizedFetch('/api/auth/me');
  if (!response.ok) throw new Error(`HTTP ${response.status}`);
  return (await response.json()) as CurrentUser;
}

export async function authorizedFetch(path: string, init: RequestInit = {}): Promise<Response> {
  const sentToken = accessToken;
  const response = await fetch(path, sentToken === null ? init
    : { ...init, headers: { ...init.headers, Authorization: `Bearer ${sentToken}` } });
  // 重新登入後才回來的舊回應，不得清掉新的通行證。
  if (response.status === 401 && sentToken !== null && sentToken === accessToken) setAccessToken(null);
  return response;
}
