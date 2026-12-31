import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactNode } from 'react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import * as client from '../api/client';
import * as inbound from '../api/inbound';
import * as setup from '../api/warehouseSetup';
import { CurrentUserContext } from '../auth/AuthGate';
import { AsWarehouseStaff } from '../test/asWarehouseStaff';
import { supportDialogs } from '../test/dialogs';
import { CarriersPage } from './CarriersPage';

const SWIFT = { carrierId: 'swift', code: 'SWIFT', name: '迅捷貨運', weightRequired: true, sharedTrackingNoAllowed: false, disabled: false };
const OLDLINE = { carrierId: 'oldline', code: 'OLDLINE', name: '舊線快遞', weightRequired: false, sharedTrackingNoAllowed: true, disabled: true };

function mount(Wrapper: (props: { children: ReactNode }) => ReactNode = AsWarehouseStaff) {
  render(<Wrapper><CarriersPage /></Wrapper>);
  return userEvent.setup();
}

function AsSupport({ children }: { children: ReactNode }) {
  return <CurrentUserContext.Provider value={{ userId: 'support', displayName: '維運人員', role: 'SYSTEM_SUPPORT' }}>{children}</CurrentUserContext.Provider>;
}

describe('物流商建檔', () => {
  beforeEach(() => {
    supportDialogs();
    vi.spyOn(setup, 'listCarriers').mockResolvedValue([OLDLINE, SWIFT]);
    vi.spyOn(inbound, 'listUserNames').mockResolvedValue([{ userId: 'user', displayName: '倉庫人員' }]);
  });
  afterEach(() => { vi.restoreAllMocks(); });

  it('清單寫出每一家對包裝的要求與是否停用', async () => {
    mount();
    const table = await screen.findByRole('table', { name: '物流商' });
    const swift = within(table).getByRole('row', { name: /迅捷貨運/ });
    expect(swift).toHaveTextContent('要填');
    expect(swift).toHaveTextContent('每一箱各一個');
    expect(swift).toHaveTextContent('啟用');
    const oldline = within(table).getByRole('row', { name: /舊線快遞/ });
    expect(oldline).toHaveTextContent('不用填');
    expect(oldline).toHaveTextContent('可以共用一個');
    expect(oldline).toHaveTextContent('停用');
  });

  it('新增時沒有停用這一格；代碼重複時以中文說明並保留輸入', async () => {
    const create = vi.spyOn(setup, 'createCarrier')
      .mockRejectedValueOnce(new client.ApiError(409, '{"code":"CATALOG_CARRIER_CODE_EXISTS"}')).mockResolvedValue(SWIFT);
    const user = mount();
    await user.click(await screen.findByRole('button', { name: '新增物流商' }));
    const dialog = screen.getByRole('dialog', { name: '新增物流商' });
    expect(within(dialog).queryByRole('checkbox', { name: /停用/ })).not.toBeInTheDocument();
    await user.type(within(dialog).getByLabelText(/物流商代碼/), 'ISLAND');
    await user.type(within(dialog).getByLabelText('物流商名稱'), '環島物流');
    await user.click(within(dialog).getByRole('checkbox', { name: '每一箱都要填重量' }));
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(await within(dialog).findByRole('alert')).toHaveTextContent('這個物流商代碼已經有人用了');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));

    expect(create).toHaveBeenLastCalledWith({ code: 'ISLAND', name: '環島物流', weightRequired: true, sharedTrackingNoAllowed: false });
    await waitFor(() => expect(setup.listCarriers).toHaveBeenCalledTimes(2));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
  });

  it('停用是一次修改，必須填原因；紀錄只列出改變的內容', async () => {
    const update = vi.spyOn(setup, 'updateCarrier').mockResolvedValue({ ...SWIFT, disabled: true });
    vi.spyOn(setup, 'listCarrierRecords').mockResolvedValue([{
      at: '2026-12-27T02:00:00Z', userId: 'user', reason: '合約到期',
      before: { ...SWIFT }, after: { ...SWIFT, disabled: true },
    }, {
      at: '2026-12-20T02:00:00Z', userId: 'user', reason: null, before: null, after: { ...SWIFT },
    }]);
    const user = mount();
    await user.click(await screen.findByRole('button', { name: '修改物流商 SWIFT' }));
    const dialog = screen.getByRole('dialog', { name: '修改物流商 SWIFT' });
    expect(within(dialog).getByRole('checkbox', { name: '每一箱都要填重量' })).toBeChecked();
    await user.click(within(dialog).getByRole('checkbox', { name: /停用/ }));
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).not.toHaveBeenCalled();
    await user.type(within(dialog).getByLabelText('修改原因'), '合約到期');
    await user.click(within(dialog).getByRole('button', { name: '送出' }));
    expect(update).toHaveBeenCalledWith('swift', {
      code: 'SWIFT', name: '迅捷貨運', weightRequired: true, sharedTrackingNoAllowed: false, disabled: true, reason: '合約到期',
    });

    await user.click(await screen.findByRole('button', { name: 'SWIFT 的異動紀錄' }));
    const records = await screen.findByRole('list', { name: '異動紀錄' });
    const [latest, first] = [...records.children];
    expect(latest).toHaveTextContent('狀態：啟用 → 停用');
    expect(latest).not.toHaveTextContent('代碼：');
    expect(latest).not.toHaveTextContent('重量');
    expect(latest).toHaveTextContent('原因：合約到期');
    expect(first).toHaveTextContent('每一箱都要填重量：要');
    expect(first).toHaveTextContent('多個箱子共用一個物流單號：不可以');
    expect(first).not.toHaveTextContent('狀態');
  });

  it('系統維運人員只能查看', async () => {
    mount(AsSupport);
    expect(await screen.findByRole('button', { name: 'SWIFT 的異動紀錄' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: /新增|修改/ })).not.toBeInTheDocument();
  });
});
