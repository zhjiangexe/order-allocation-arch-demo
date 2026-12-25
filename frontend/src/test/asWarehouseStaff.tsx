import type { ReactNode } from 'react';

import { CurrentUserContext } from '../auth/AuthGate';

/** 以倉庫人員登入的畫面；給 render 的 wrapper 使用。 */
export function AsWarehouseStaff({ children }: { children: ReactNode }) {
  return <CurrentUserContext.Provider value={{ userId: 'user', displayName: '倉庫人員', role: 'WAREHOUSE_STAFF' }}>
    {children}
  </CurrentUserContext.Provider>;
}
