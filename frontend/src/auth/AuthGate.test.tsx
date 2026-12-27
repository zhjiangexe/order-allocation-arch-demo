import { transferableAbortController } from 'node:util';
import { act, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { useState } from 'react';
import { createMemoryRouter, RouterProvider, useBlocker, useNavigate } from 'react-router';
import { afterEach, beforeEach, expect, it, vi } from 'vitest';

import { AuthGate, LOGOUT_PATH, useCurrentUser } from './AuthGate';
import { authorizedFetch, getAccessToken, signOut } from './session';

const warehouse = { userId: 'u1', displayName: '倉庫人員', role: 'WAREHOUSE_STAFF' };
const owner = { userId: 'u2', displayName: '甲貨主人員', role: 'OWNER_STAFF' };
const accounts: Record<string, typeof warehouse> = { warehouse, 'owner-a': owner };

/** 模擬後端：通行證就是「token-帳號-第幾次登入」，revoked 內的視為過期。 */
const revoked = new Set<string>();
let logins = 0;
const backend = vi.fn(async (path: string, init: RequestInit = {}) => {
  if (path === '/api/auth/login') {
    const { username, password } = JSON.parse(String(init.body)) as { username: string; password: string };
    if (password !== 'right' || !accounts[username]) return new Response('{"code":"LOGIN_FAILED"}', { status: 401 });
    return Response.json({ accessToken: `token/${username}/${++logins}` });
  }
  const token = new Headers(init.headers).get('Authorization')?.replace('Bearer ', '');
  if (!token || revoked.has(token)) return new Response(null, { status: 401 });
  return Response.json(path === '/api/auth/me' ? accounts[token.split('/')[1]!] : []);
});

function Workspace() {
  const user = useCurrentUser()!;
  const [draft, setDraft] = useState('');
  const [unconfirmed, setUnconfirmed] = useState(false);
  const blocker = useBlocker(unconfirmed);
  const navigate = useNavigate();
  return <>
    <p>使用者：{user.displayName}</p>
    <input aria-label="草稿" value={draft} onChange={event => setDraft(event.target.value)} />
    <button onClick={() => void authorizedFetch('/api/orders')}>呼叫 API</button>
    <button onClick={() => setUnconfirmed(true)}>有未確認的操作</button>
    <button onClick={() => void navigate(LOGOUT_PATH)}>登出</button>
    {blocker.state === 'blocked' ? <button onClick={() => blocker.proceed()}>仍要離開</button> : null}
  </>;
}

function mount() {
  const router = createMemoryRouter([{ path: '*', element: <AuthGate><Workspace /></AuthGate> }], { initialEntries: ['/stock'] });
  return { ...render(<RouterProvider router={router} />), router };
}

async function logIn(user: ReturnType<typeof userEvent.setup>, username: string, password = 'right') {
  await user.clear(screen.getByLabelText('帳號'));
  await user.type(screen.getByLabelText('帳號'), username);
  await user.type(screen.getByLabelText('密碼'), password);
  await user.click(screen.getByRole('button', { name: '登入' }));
}

beforeEach(() => {
  // React Router 的 Node Request 必須搭配同一 realm 的 AbortSignal。
  vi.stubGlobal('AbortController', class { constructor() { return transferableAbortController(); } });
  vi.stubGlobal('fetch', backend);
  HTMLDialogElement.prototype.showModal = function (this: HTMLDialogElement) { this.setAttribute('open', ''); };
});
afterEach(() => { act(() => signOut()); revoked.clear(); backend.mockClear(); vi.unstubAllGlobals(); });

it('未登入時只顯示登入頁，不呼叫任何業務 API', () => {
  mount();
  expect(screen.getByRole('button', { name: '登入' })).toBeVisible();
  expect(screen.queryByLabelText('草稿')).not.toBeInTheDocument();
  expect(backend).not.toHaveBeenCalled();
});

it('登入後顯示使用者，並在每次呼叫附上通行證', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  expect(await screen.findByText('使用者：倉庫人員')).toBeVisible();
  await user.click(screen.getByRole('button', { name: '呼叫 API' }));
  expect(new Headers(backend.mock.lastCall![1]!.headers).get('Authorization')).toBe(`Bearer ${getAccessToken()}`);
});

it('帳密錯誤時顯示訊息、清空密碼並保留帳號', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse', 'wrong');
  expect(await screen.findByRole('alert')).toHaveTextContent('帳號或密碼錯誤');
  expect(screen.getByLabelText('帳號')).toHaveValue('warehouse');
  expect(screen.getByLabelText('密碼')).toHaveValue('');
});

it('後端故障時不說成帳密錯誤', async () => {
  const user = userEvent.setup();
  backend.mockResolvedValueOnce(new Response(null, { status: 500 }));
  mount();
  await logIn(user, 'warehouse');
  expect(await screen.findByRole('alert')).toHaveTextContent('目前無法登入');
});

it('重新整理後仍是登入狀態', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  await screen.findByText('使用者：倉庫人員');
  expect(sessionStorage.getItem('archone.accessToken')).toBe(getAccessToken());
});

it('通行證過期時蓋上登入頁；同一人登入後保留原畫面內容', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  await user.type(await screen.findByLabelText('草稿'), '未送出的資料');
  revoked.add(getAccessToken()!);
  await user.click(screen.getByRole('button', { name: '呼叫 API' }));
  expect(await screen.findByText(/登入已過期/)).toBeVisible();
  expect(screen.getByRole('dialog', { name: '登入' })).toContainElement(screen.getByLabelText('帳號'));
  expect(screen.getByLabelText('草稿')).not.toBeVisible();
  await logIn(user, 'warehouse');
  await waitFor(() => expect(screen.getByLabelText('草稿')).toBeVisible());
  expect(screen.getByLabelText('草稿')).toHaveValue('未送出的資料');
});

it('過期後換另一人登入時，看不到前一位的內容', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  await user.type(await screen.findByLabelText('草稿'), '倉庫的資料');
  revoked.add(getAccessToken()!);
  await user.click(screen.getByRole('button', { name: '呼叫 API' }));
  await screen.findByText(/登入已過期/);
  await logIn(user, 'owner-a');
  expect(await screen.findByText('使用者：甲貨主人員')).toBeVisible();
  expect(screen.getByLabelText('草稿')).toHaveValue('');
});

it('登出會清除通行證與畫面內容，並回到登入頁', async () => {
  const user = userEvent.setup();
  const { router } = mount();
  await logIn(user, 'warehouse');
  await user.click(await screen.findByRole('button', { name: '登出' }));
  expect(await screen.findByRole('button', { name: '登入' })).toBeVisible();
  expect(screen.queryByText(/登入已過期/)).not.toBeInTheDocument();
  expect(screen.queryByLabelText('草稿')).not.toBeInTheDocument();
  expect(sessionStorage.getItem('archone.accessToken')).toBeNull();
  await waitFor(() => expect(router.state.location.pathname).toBe('/orders'));
});

it('有未確認的操作時，登出要先確認', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  await user.click(await screen.findByRole('button', { name: '有未確認的操作' }));
  await user.click(screen.getByRole('button', { name: '登出' }));
  expect(getAccessToken()).not.toBeNull();
  await user.click(await screen.findByRole('button', { name: '仍要離開' }));
  expect(await screen.findByRole('button', { name: '登入' })).toBeVisible();
});

it('舊通行證的 401 較晚回來時，不會把新的登入踢掉', async () => {
  const user = userEvent.setup();
  mount();
  await logIn(user, 'warehouse');
  await screen.findByText('使用者：倉庫人員');
  let respond!: (response: Response) => void;
  backend.mockImplementationOnce(() => new Promise<Response>(resolve => { respond = resolve; }));
  const late = authorizedFetch('/api/orders');
  await user.click(screen.getByRole('button', { name: '登出' }));
  await logIn(user, 'warehouse');
  await screen.findByText('使用者：倉庫人員');
  await act(async () => { respond(new Response(null, { status: 401 })); await late; });
  expect(screen.getByText('使用者：倉庫人員')).toBeVisible();
});
