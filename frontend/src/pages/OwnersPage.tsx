import { useCallback, useEffect, useState } from 'react';

import { listFacilities, listOwners } from '../api/client';
import type { FacilityView, OwnerView } from '../api/types';
import { listOwnerRecords } from '../api/warehouseSetup';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { OwnerDialog } from '../components/SetupDialogs';
import { facilityChanges, SetupRecords } from '../components/SetupRecords';
import { useWarehouses } from '../hooks/useWarehouses';
import styles from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';

interface OwnerWithFacilities extends OwnerView {
  facilities: readonly FacilityView[];
}

/** 全部貨主，以及各自能使用哪些倉庫。 */
export function OwnersPage() {
  const session = useOwnerSession();
  const { maintainWarehouseSetup } = usePermissions();
  const { warehouses, error: warehousesError, reload: reloadWarehouses } = useWarehouses();
  const { owners, error: ownersError, reload: reloadOwners } = useOwners();
  const [dialog, setDialog] = useState<'add' | OwnerWithFacilities | null>(null);
  const [recordsOf, setRecordsOf] = useState<string | null>(null);
  const [savedCount, setSavedCount] = useState(0);
  const error = ownersError ?? warehousesError;
  const shownOwner = owners?.find(owner => owner.ownerId === recordsOf);
  const facilityName = (facilityId: string) => warehouses?.find(warehouse => warehouse.facilityId === facilityId)?.name ?? facilityId;

  function saved() {
    setDialog(null);
    setSavedCount(count => count + 1);
    reloadOwners();
    // 頁首的貨主選單共用另一份清單。
    session?.retry();
  }

  function retry() {
    reloadOwners();
    reloadWarehouses();
  }

  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>貨主</h2>
      {maintainWarehouseSetup && warehouses ? <span className={styles.push}>
        <button type="button" className={styles.main} onClick={() => setDialog('add')}>新增貨主</button>
      </span> : null}
    </div>
    <section className={styles.box}>
      {error ? <p role="alert">貨主載入失敗：{error} <button type="button" onClick={retry}>重試</button></p>
        : owners === null || warehouses === null ? <p role="status">載入貨主中…</p>
          : <DataTable label="貨主" empty="還沒有貨主。" headers={['貨主', '代碼', '可以使用的倉庫', '操作']} rows={owners.map(owner => ({
            key: owner.ownerId,
            cells: [
              owner.name,
              owner.code,
              owner.facilities.length === 0 ? <span className={styles.warn}>還沒有，不能收貨與出貨</span> : owner.facilities.map(facility => facility.name).join('、'),
              <span className={styles.row}>
                {maintainWarehouseSetup ? <button type="button" aria-label={`修改貨主 ${owner.code}`} onClick={() => setDialog(owner)}>修改</button> : null}
                <button type="button" aria-label={`${owner.code} 的異動紀錄`} aria-expanded={recordsOf === owner.ownerId}
                  onClick={() => setRecordsOf(recordsOf === owner.ownerId ? null : owner.ownerId)}>異動紀錄</button>
              </span>,
            ],
          }))} />}
    </section>
    {shownOwner ? <section className={styles.box}>
      <h3>{shownOwner.name}（{shownOwner.code}）的異動紀錄</h3>
      <OwnerRecords key={`${shownOwner.ownerId}:${savedCount}`} ownerId={shownOwner.ownerId} facilityName={facilityName} />
    </section> : null}
    {dialog === null || warehouses === null ? null : dialog === 'add'
      ? <OwnerDialog warehouses={warehouses} onSaved={saved} onClose={() => setDialog(null)} />
      : <OwnerDialog warehouses={warehouses} owner={dialog} usedFacilityIds={dialog.facilities.map(facility => facility.facilityId)}
        onSaved={saved} onClose={() => setDialog(null)} />}
  </div>;
}

function OwnerRecords({ ownerId, facilityName }: { ownerId: string; facilityName: (facilityId: string) => string }) {
  const load = useCallback((signal: AbortSignal) => listOwnerRecords(ownerId, signal), [ownerId]);
  return <SetupRecords noun="貨主" load={load} otherChanges={entry => facilityChanges(entry, facilityName)} />;
}

function useOwners() {
  const [owners, setOwners] = useState<OwnerWithFacilities[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);

  useEffect(() => {
    const controller = new AbortController();
    listOwners(controller.signal)
      .then(loaded => Promise.all(loaded.map(async owner => (
        { ...owner, facilities: await listFacilities(owner.ownerId, controller.signal) }))))
      .then(loaded => { if (!controller.signal.aborted) { setOwners(loaded); setError(null); } })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
      });
    return () => controller.abort();
  }, [version]);

  return { owners, error, reload };
}
