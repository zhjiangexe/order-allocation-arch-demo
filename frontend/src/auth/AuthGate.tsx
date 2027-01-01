import { createContext, useContext, useEffect, useRef, useState, useSyncExternalStore } from 'react';
import type { ReactNode } from 'react';
import { useLocation, useNavigate } from 'react-router';

import styles from './AuthGate.module.css';
import { LoginPage } from './LoginPage';
import { getAccessToken, getCurrentUser, signOut, subscribe, type CurrentUser } from './session';

export const CurrentUserContext = createContext<CurrentUser | null>(null);
export const useCurrentUser = () => useContext(CurrentUserContext);

/** 只決定畫面要不要顯示；真正的權限由後端檢查。 */
export function usePermissions() {
  const role = useCurrentUser()?.role;
  return {
    correctStock: role === 'WAREHOUSE_STAFF',
    /** 到架上重新數。 */
    countStock: role === 'WAREHOUSE_STAFF',
    /** 確認別人數到的結果，或要求重數。 */
    confirmCounts: role === 'WAREHOUSE_STAFF' || role === 'OWNER_STAFF',
    placeOrder: role === 'WAREHOUSE_STAFF' || role === 'OWNER_STAFF',
    cancelOrder: role === 'WAREHOUSE_STAFF' || role === 'OWNER_STAFF',
    /** 貨不夠新鮮時決定要不要照出；倉庫不能替貨主決定。 */
    acceptShortDatedGoods: role === 'OWNER_STAFF',
    /** 到倉、驗收、上架等倉庫內的操作。 */
    handleInbound: role === 'WAREHOUSE_STAFF',
    createInboundOrder: role === 'WAREHOUSE_STAFF' || role === 'OWNER_STAFF',
    maintainProducts: role === 'WAREHOUSE_STAFF' || role === 'OWNER_STAFF',
    /** 放行、收回、調到最前面。 */
    releaseShipments: role === 'WAREHOUSE_STAFF',
    /** 領單、掃描確認與接手。 */
    pickShipments: role === 'WAREHOUSE_STAFF',
    /** 把取消的訂單已經拿走的貨放回儲位。 */
    putBackGoods: role === 'WAREHOUSE_STAFF',
    /** 建箱、填物流單號與重量、完成包裝。 */
    packShipments: role === 'WAREHOUSE_STAFF',
    /** 開班車、換門口、把出貨單排進班車。 */
    planLoads: role === 'WAREHOUSE_STAFF',
    /** 掃箱號與門口。 */
    stageCartons: role === 'WAREHOUSE_STAFF',
    /** 掃箱上車、停止加箱、確認交接、取消班車。 */
    loadCartons: role === 'WAREHOUSE_STAFF',
    /** 派工清單列出整座倉庫的出貨單。 */
    viewShipments: role === 'WAREHOUSE_STAFF' || role === 'SYSTEM_SUPPORT',
    /** 倉庫、儲位與貨主。 */
    maintainWarehouseSetup: role === 'WAREHOUSE_STAFF',
    viewWarehouseSetup: role === 'WAREHOUSE_STAFF' || role === 'SYSTEM_SUPPORT',
    viewDeadLetters: role === 'SYSTEM_SUPPORT',
  };
}

/** 登出是一次頁面切換，頁面若設了離頁確認才攔得到。 */
export const LOGOUT_PATH = '/logout';

/**
 * 登入後才顯示 children。
 *
 * 通行證過期時只蓋上登入頁、保留 children 的狀態：上架的重試識別碼只存在畫面上，清掉後重做可能重複上架。
 * 換成另一位使用者登入時則重新建立，不會看到前一位的資料。
 */
export function AuthGate({ children }: { children: ReactNode }) {
  const accessToken = useSyncExternalStore(subscribe, getAccessToken);
  const [session, setSession] = useState<{ accessToken: string; user: CurrentUser } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [attempt, setAttempt] = useState(0);
  const loggingOut = useLocation().pathname === LOGOUT_PATH;
  const navigate = useNavigate();

  useEffect(() => {
    if (!loggingOut) return;
    signOut();
    setSession(null);
    void navigate('/orders', { replace: true });
  }, [loggingOut, navigate]);

  useEffect(() => {
    if (accessToken === null) return;
    let cancelled = false;
    setError(null);
    getCurrentUser()
      .then(user => { if (!cancelled) setSession({ accessToken, user }); })
      .catch((cause: unknown) => { if (!cancelled) setError(cause instanceof Error ? cause.message : String(cause)); });
    return () => { cancelled = true; };
  }, [accessToken, attempt]);

  const ready = accessToken !== null && session?.accessToken === accessToken;
  return <>
    {ready ? null : <Cover>
      {accessToken === null ? <LoginPage expired={session !== null} />
        : error ? <p role="alert">無法確認登入狀態：{error} <button type="button" onClick={() => setAttempt(value => value + 1)}>重試</button></p>
          : <p role="status">確認登入狀態中…</p>}
    </Cover>}
    {session && !loggingOut ? <div key={session.user.userId} hidden={!ready}>
      <CurrentUserContext.Provider value={session.user}>{children}</CurrentUserContext.Provider>
    </div> : null}
  </>;
}

/**
 * 蓋住整個畫面的 modal。children 可能停在另一個 modal（例如履約側欄），它會鎖住頁面其餘部分；
 * 只有更晚開啟的 modal 才能操作，所以這裡不能用一般元素。
 */
function Cover({ children }: { children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => { ref.current?.showModal(); }, []);
  return <dialog ref={ref} className={styles.cover} aria-label="登入" onClose={() => ref.current?.showModal()}>{children}</dialog>;
}
