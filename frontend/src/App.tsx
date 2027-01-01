import { Fragment } from 'react';
import { Navigate, Outlet, Route, Routes } from 'react-router';

import { AuthGate, usePermissions } from './auth/AuthGate';
import { OwnerSessionProvider, useOwnerSession } from './owner/OwnerSession';
import { AppHeader } from './components/AppHeader';
import { AllocationsPage } from './pages/AllocationsPage';
import { CarriersPage } from './pages/CarriersPage';
import { HandoverManifestPage } from './pages/HandoverManifestPage';
import { InboundOrderPage } from './pages/InboundOrderPage';
import { InboundPage } from './pages/InboundPage';
import { OrdersPage } from './pages/OrdersPage';
import { OwnersPage } from './pages/OwnersPage';
import { CartonLabelsPage } from './pages/CartonLabelsPage';
import { LoadCartonsPage } from './pages/LoadCartonsPage';
import { PackingPage } from './pages/PackingPage';
import { PackingWorkPage } from './pages/PackingWorkPage';
import { PickingPage } from './pages/PickingPage';
import { ProductsPage } from './pages/ProductsPage';
import { PutbackPage } from './pages/PutbackPage';
import { RecountsPage } from './pages/RecountsPage';
import { ShipmentsPage } from './pages/ShipmentsPage';
import { StagingPage } from './pages/StagingPage';
import { ShortDatedPage } from './pages/ShortDatedPage';
import { StockPage } from './pages/StockPage';
import { WarehousePage } from './pages/WarehousePage';
import { WarehousesPage } from './pages/WarehousesPage';
import { DeadLettersPage } from './pages/DeadLettersPage';

export function App() {
  return <AuthGate><OwnerSessionProvider><Workspace /></OwnerSessionProvider></AuthGate>;
}

function Workspace() {
  const { viewDeadLetters, viewWarehouseSetup, viewShipments, pickShipments, packShipments, stageCartons, loadCartons, putBackGoods } = usePermissions();
  return (
    <>
      <AppHeader />
      <main>
        <Routes>
          {viewDeadLetters ? <Route path="/dead-letters" element={<DeadLettersPage />} /> : null}
          {viewShipments ? <>
            <Route path="/shipments" element={<ShipmentsPage />} />
            <Route path="/load-cartons/:facilityId/:loadId/manifest" element={<HandoverManifestPage />} />
          </> : null}
          {pickShipments ? <Route path="/picking" element={<PickingPage />} /> : null}
          {packShipments ? <>
            <Route path="/packing" element={<PackingPage />} />
            <Route path="/packing/:shipmentId" element={<PackingWorkPage />} />
            <Route path="/packing/:shipmentId/labels" element={<CartonLabelsPage />} />
          </> : null}
          {stageCartons ? <Route path="/staging" element={<StagingPage />} /> : null}
          {loadCartons ? <Route path="/load-cartons" element={<LoadCartonsPage />} /> : null}
          {putBackGoods ? <Route path="/putback" element={<PutbackPage />} /> : null}
          <Route path="/recounts" element={<RecountsPage />} />
          {viewWarehouseSetup ? <>
            <Route path="/warehouses" element={<WarehousesPage />} />
            <Route path="/warehouses/:facilityId" element={<WarehousePage />} />
            <Route path="/owners" element={<OwnersPage />} />
            <Route path="/carriers" element={<CarriersPage />} />
          </> : null}
          <Route element={<OwnerScope />}>
            <Route path="/inbound" element={<InboundPage />} />
            <Route path="/inbound/:inboundOrderId" element={<InboundOrderPage />} />
            <Route path="/orders" element={<OrdersPage />} />
            <Route path="/allocations" element={<AllocationsPage />} />
            <Route path="/stock" element={<StockPage />} />
            <Route path="/short-dated" element={<ShortDatedPage />} />
            <Route path="/products" element={<ProductsPage />} />
            <Route path="*" element={<Navigate to="/orders" replace />} />
          </Route>
        </Routes>
      </main>
    </>
  );
}

/** 這些頁面要有貨主才能使用；換貨主時重新建立，不留下前一個貨主的內容。 */
function OwnerScope() {
  const session = useOwnerSession()!;
  if (session.loading) return <p>載入貨主中…</p>;
  if (session.error) return <p role="alert">貨主載入失敗：{session.error} <button onClick={session.retry}>重試</button></p>;
  if (!session.owner) return <p>目前沒有可用的貨主。</p>;
  return <Fragment key={session.owner.ownerId}><Outlet /></Fragment>;
}
