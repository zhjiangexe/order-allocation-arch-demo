import { Link } from 'react-router';

import type { OrderDraft } from './CreateOrderDialog';

/** 開啟入庫清單並帶入內容建立入庫單；數量只是建議，送出前仍可修改。 */
export function NewOrderLink({ draft }: { draft: Partial<OrderDraft> }) {
  return <Link to="/inbound" state={{ newOrder: draft }}>建立入庫單補貨</Link>;
}
