import { Navigate, Route, Routes, useLocation } from 'react-router';

import { AuthGate, usePermissions } from './auth/AuthGate';
import { OwnerSessionProvider, useOwnerSession } from './owner/OwnerSession';
import { AppHeader } from './components/AppHeader';
import { AllocationsPage } from './pages/AllocationsPage';
import { CatalogPage } from './pages/CatalogPage';
import { InboundOrderPage } from './pages/InboundOrderPage';
import { InboundPage } from './pages/InboundPage';
import { OrdersPage } from './pages/OrdersPage';
import { StockPage } from './pages/StockPage';
import { DeadLettersPage } from './pages/DeadLettersPage';

/**
 * 入庫、訂單、配貨佇列、庫存、商品與倉庫；訂單詳情僅追蹤目前選取的一筆訂單。
 */
export function App() {
  return <AuthGate><OwnerSessionProvider><Workspace /></OwnerSessionProvider></AuthGate>;
}

function Workspace() {
  const session = useOwnerSession()!;
  const location = useLocation();
  const { viewDeadLetters } = usePermissions();
  return (
    <>
      <AppHeader />
      <main key={session.owner?.ownerId ?? 'no-owner'}>
        {viewDeadLetters && location.pathname === '/dead-letters' ? <DeadLettersPage /> : session.loading ? <p>載入貨主中…</p> : session.error ? <p role="alert">貨主載入失敗：{session.error} <button onClick={session.retry}>重試</button></p>
          : !session.owner ? <p>目前沒有可用的貨主。</p> : <Routes>
          <Route path="/" element={<Navigate to="/orders" replace />} />
          <Route path="/inbound" element={<InboundPage />} />
          <Route path="/inbound/:inboundOrderId" element={<InboundOrderPage />} />
          <Route path="/orders" element={<OrdersPage />} />
          <Route path="/allocations" element={<AllocationsPage />} />
          <Route path="/stock" element={<StockPage />} />
          <Route path="/catalog" element={<CatalogPage />} />
          <Route path="*" element={<Navigate to="/orders" replace />} />
        </Routes>}
      </main>
    </>
  );
}
