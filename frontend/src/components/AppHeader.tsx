import { useEffect } from 'react';

import { refreshInboundCounts, useInboundCounts } from '../inbound/counts';
import { Select, SelectOption } from './Select';
import { useOwnerSession } from '../owner/OwnerSession';
import { LOGOUT_PATH, useCurrentUser, usePermissions } from '../auth/AuthGate';
import { NavLink, useLocation, useNavigate } from 'react-router';

import styles from './AppHeader.module.css';

export function AppHeader() {
  const session = useOwnerSession();
  const user = useCurrentUser();
  const { viewDeadLetters, viewWarehouseSetup, viewShipments, pickShipments, packShipments, stageCartons, loadCartons, putBackGoods } = usePermissions();
  const location = useLocation();
  const navigate = useNavigate();
  const needsAttention = useInboundCounts()?.needsAttention ?? 0;
  // 這些頁面不只看一個貨主，選了也沒有作用。
  const showsOwner = !['/dead-letters', '/inbound', '/shipments', '/picking', '/packing', '/staging', '/load-cartons', '/putback', '/recounts', '/warehouses', '/owners', '/carriers'].some(path => location.pathname.startsWith(path));
  useEffect(() => { void refreshInboundCounts(); }, [location.pathname]);
  return (
    <header className={styles.header}>
      <h1 className={styles.title}>ALLOCATION!</h1>
      <nav className={styles.nav}>
        <NavLink to="/inbound" className={linkClass}>
          入庫管理{needsAttention ? <span className={styles.badge} title="需要處理" aria-label={`${needsAttention} 筆需要處理`}>{needsAttention}</span> : null}
        </NavLink>
        <NavLink to="/orders" className={linkClass}>
          訂單
        </NavLink>
        <NavLink to="/allocations" className={linkClass}>
          配貨佇列
        </NavLink>
        {viewShipments ? <NavLink to="/shipments" className={linkClass}>
          出貨
        </NavLink> : null}
        {pickShipments ? <NavLink to="/picking" className={linkClass}>
          揀貨
        </NavLink> : null}
        {packShipments ? <NavLink to="/packing" className={linkClass}>
          包裝
        </NavLink> : null}
        {stageCartons ? <NavLink to="/staging" className={linkClass}>
          集貨
        </NavLink> : null}
        {loadCartons ? <NavLink to="/load-cartons" className={linkClass}>
          上車
        </NavLink> : null}
        {putBackGoods ? <NavLink to="/putback" className={linkClass}>
          放回
        </NavLink> : null}
        <NavLink to="/stock" className={linkClass}>
          庫存
        </NavLink>
        <NavLink to="/short-dated" className={linkClass}>
          快到期
        </NavLink>
        <NavLink to="/recounts" className={linkClass}>
          複查
        </NavLink>
        <NavLink to="/products" className={linkClass}>
          商品
        </NavLink>
        {viewWarehouseSetup ? <>
          <NavLink to="/warehouses" className={linkClass}>
            倉庫與儲位
          </NavLink>
          <NavLink to="/owners" className={linkClass}>
            貨主
          </NavLink>
          <NavLink to="/carriers" className={linkClass}>
            物流商
          </NavLink>
        </> : null}
        {viewDeadLetters ? <NavLink to="/dead-letters" className={linkClass}>
          DLT 訊息
        </NavLink> : null}
      </nav>
      <div className={styles.session}>
      {showsOwner ? <label className={styles.owner}>貨主
        <Select aria-label="目前貨主" value={session?.owner?.ownerId ?? ''}
          disabled={!session?.owners.length || session.loading}
          onValueChange={ownerId => {
            if (ownerId !== session?.owner?.ownerId)
              void navigate(location.pathname, { state: { selectedOwnerId: ownerId } });
          }}>
          {!session?.owners.length ? <SelectOption value="">{session?.loading ? '載入中…' : '沒有貨主'}</SelectOption> : null}
          {session?.owners.map(owner => <SelectOption key={owner.ownerId} value={owner.ownerId}>{owner.name}（{owner.code}）</SelectOption>)}
        </Select>
      </label> : null}
      {user ? <>
        <span>{user.displayName}</span>
        <button type="button" onClick={() => void navigate(LOGOUT_PATH)}>登出</button>
      </> : null}
      </div>
    </header>
  );
}

function linkClass({ isActive }: { isActive: boolean }) {
  return isActive ? `${styles.link} ${styles.active}` : styles.link;
}
