import { useMemo } from 'react';

import type { OwnerView } from '../api/types';
import { useOwnerSession } from '../owner/OwnerSession';

/** 倉庫人員看得到所有貨主；清單還沒載入或查不到時先用編號，物件保持同一個才不會重複載入商品。 */
export function useOwner(ownerId: string): OwnerView {
  const owners = useOwnerSession()?.owners;
  return useMemo(
    () => owners?.find(owner => owner.ownerId === ownerId) ?? { ownerId, code: ownerId, name: ownerId }, [owners, ownerId]);
}
