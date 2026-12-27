import { useState } from 'react';
import { Link } from 'react-router';

import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { FacilityDialog } from '../components/SetupDialogs';
import { useWarehouses } from '../hooks/useWarehouses';
import styles from '../inbound/Inbound.module.css';

/** 全部倉庫，不分貨主；點進去維護它的儲位。 */
export function WarehousesPage() {
  const { warehouses, error, reload } = useWarehouses();
  const { maintainWarehouseSetup } = usePermissions();
  const [adding, setAdding] = useState(false);

  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>倉庫與儲位</h2>
      {maintainWarehouseSetup ? <span className={styles.push}>
        <button type="button" className={styles.main} onClick={() => setAdding(true)}>新增倉庫</button>
      </span> : null}
    </div>
    <section className={styles.box}>
      {error ? <p role="alert">倉庫載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>
        : warehouses === null ? <p role="status">載入倉庫中…</p>
          : <DataTable label="倉庫" empty="還沒有倉庫。" headers={['倉庫', '代碼', '儲位']} rows={warehouses.map(warehouse => ({
            key: warehouse.facilityId,
            cells: [
              <Link to={`/warehouses/${warehouse.facilityId}`}>{warehouse.name}</Link>,
              warehouse.code,
              warehouse.locations.length === 0 ? <span className={styles.warn}>還沒有儲位，不能使用</span> : `${warehouse.locations.length} 個`,
            ],
          }))} />}
    </section>
    {adding ? <FacilityDialog onClose={() => setAdding(false)} onSaved={() => { setAdding(false); reload(); }} /> : null}
  </div>;
}
