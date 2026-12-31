import { useCallback, useState } from 'react';
import { Link, useParams } from 'react-router';

import type { StockLocationView } from '../api/types';
import { listFacilityRecords, listStockLocationRecords } from '../api/warehouseSetup';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { OutboundSetup } from '../components/OutboundSetup';
import { FacilityDialog, LocationDialog } from '../components/SetupDialogs';
import { SetupRecords } from '../components/SetupRecords';
import { useWarehouses, type Warehouse } from '../hooks/useWarehouses';
import styles from '../inbound/Inbound.module.css';

/** 一座倉庫與它的儲位、門口和出貨設定。 */
export function WarehousePage() {
  const { facilityId } = useParams();
  const { warehouses, error, reload } = useWarehouses();
  const warehouse = warehouses?.find(candidate => candidate.facilityId === facilityId);

  return <div className={styles.page}>
    <p><Link to="/warehouses">← 回倉庫清單</Link></p>
    {error ? <p role="alert">倉庫載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>
      : warehouses === null ? <p role="status">載入倉庫中…</p>
        : warehouse ? <WarehouseDetail warehouse={warehouse} reload={reload} /> : <p role="alert">找不到這座倉庫。</p>}
  </div>;
}

function WarehouseDetail({ warehouse, reload }: { warehouse: Warehouse; reload: () => void }) {
  const { maintainWarehouseSetup } = usePermissions();
  const [dialog, setDialog] = useState<'edit-facility' | 'add-location' | StockLocationView | null>(null);
  const [recordsOf, setRecordsOf] = useState<string | null>(null);
  const [savedCount, setSavedCount] = useState(0);
  const props = { onClose: () => setDialog(null), onSaved: saved };

  function saved() {
    setDialog(null);
    setSavedCount(count => count + 1);
    reload();
  }

  const recordsButton = (id: string, label: string) => <button type="button" aria-label={`${label} 的異動紀錄`} aria-expanded={recordsOf === id}
    onClick={() => setRecordsOf(recordsOf === id ? null : id)}>異動紀錄</button>;
  const shownLocation = warehouse.locations.find(location => location.locationId === recordsOf);

  return <>
    <div className={styles.row}>
      <h2>{warehouse.name}（{warehouse.code}）</h2>
      <span className={`${styles.row} ${styles.push}`}>
        {recordsButton(warehouse.facilityId, warehouse.code)}
        {maintainWarehouseSetup ? <button type="button" onClick={() => setDialog('edit-facility')}>修改倉庫</button> : null}
      </span>
    </div>
    {recordsOf === warehouse.facilityId ? <section className={styles.box}>
      <h3>{warehouse.name} 的異動紀錄</h3>
      <FacilityRecords key={savedCount} facilityId={warehouse.facilityId} />
    </section> : null}
    <section className={styles.box}>
      <div className={styles.row}>
        <h3>儲位</h3>
        {maintainWarehouseSetup ? <span className={styles.push}>
          <button type="button" className={styles.main} onClick={() => setDialog('add-location')}>新增儲位</button>
        </span> : null}
      </div>
      <DataTable label="儲位" empty="還沒有儲位。先新增儲位，才能分配給貨主使用。" headers={['代碼', '名稱', '操作']}
        rows={warehouse.locations.map(location => ({
          key: location.locationId,
          cells: [location.code, location.name, <span className={styles.row}>
            {maintainWarehouseSetup ? <button type="button" aria-label={`修改儲位 ${location.code}`} onClick={() => setDialog(location)}>修改</button> : null}
            {recordsButton(location.locationId, location.code)}
          </span>],
        }))} />
    </section>
    {shownLocation ? <section className={styles.box}>
      <h3>{shownLocation.name}（{shownLocation.code}）的異動紀錄</h3>
      <LocationRecords key={`${shownLocation.locationId}:${savedCount}`} location={shownLocation} />
    </section> : null}
    <OutboundSetup facility={warehouse} />
    {dialog === null ? null : dialog === 'edit-facility' ? <FacilityDialog {...props} facility={warehouse} />
      : dialog === 'add-location' ? <LocationDialog {...props} facility={warehouse} />
        : <LocationDialog {...props} facility={warehouse} location={dialog} />}
  </>;
}

function FacilityRecords({ facilityId }: { facilityId: string }) {
  const load = useCallback((signal: AbortSignal) => listFacilityRecords(facilityId, signal), [facilityId]);
  return <SetupRecords noun="倉庫" load={load} />;
}

function LocationRecords({ location: { facilityId, locationId } }: { location: StockLocationView }) {
  const load = useCallback((signal: AbortSignal) => listStockLocationRecords(facilityId, locationId, signal), [facilityId, locationId]);
  return <SetupRecords noun="儲位" load={load} />;
}
