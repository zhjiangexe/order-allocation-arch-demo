import { useCallback, useState } from 'react';

import type { CarrierView } from '../api/types';
import { listCarrierRecords } from '../api/warehouseSetup';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { CarrierDialog } from '../components/SetupDialogs';
import { carrierChanges, SetupRecords } from '../components/SetupRecords';
import { useCarriers } from '../hooks/useCarriers';
import styles from '../inbound/Inbound.module.css';

/** 全部物流商，以及每一家對包裝的要求。下單時指定的就是這裡沒有停用的那幾家。 */
export function CarriersPage() {
  const { maintainWarehouseSetup } = usePermissions();
  const { carriers, error, reload } = useCarriers();
  const [dialog, setDialog] = useState<'add' | CarrierView | null>(null);
  const [recordsOf, setRecordsOf] = useState<string | null>(null);
  const [savedCount, setSavedCount] = useState(0);
  const shownCarrier = carriers?.find(carrier => carrier.carrierId === recordsOf);

  function saved() {
    setDialog(null);
    setSavedCount(count => count + 1);
    reload();
  }

  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>物流商</h2>
      {maintainWarehouseSetup ? <span className={styles.push}>
        <button type="button" className={styles.main} onClick={() => setDialog('add')}>新增物流商</button>
      </span> : null}
    </div>
    <section className={styles.box}>
      {error && !carriers ? <p role="alert">物流商載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>
        : carriers === null ? <p role="status">載入物流商中…</p>
          : <DataTable label="物流商" empty="還沒有物流商。訂單要交給物流商送，得先在這裡新增。"
            headers={['物流商', '代碼', '每一箱的重量', '多個箱子的物流單號', '狀態', '操作']} rows={carriers.map(carrier => ({
              key: carrier.carrierId,
              cells: [
                carrier.name,
                carrier.code,
                carrier.weightRequired ? '要填' : '不用填',
                carrier.sharedTrackingNoAllowed ? '可以共用一個' : '每一箱各一個',
                carrier.disabled ? <span className={styles.warn}>停用</span> : '啟用',
                <span className={styles.row}>
                  {maintainWarehouseSetup ? <button type="button" aria-label={`修改物流商 ${carrier.code}`} onClick={() => setDialog(carrier)}>修改</button> : null}
                  <button type="button" aria-label={`${carrier.code} 的異動紀錄`} aria-expanded={recordsOf === carrier.carrierId}
                    onClick={() => setRecordsOf(recordsOf === carrier.carrierId ? null : carrier.carrierId)}>異動紀錄</button>
                </span>,
              ],
            }))} />}
    </section>
    {shownCarrier ? <section className={styles.box}>
      <h3>{shownCarrier.name}（{shownCarrier.code}）的異動紀錄</h3>
      <CarrierRecords key={`${shownCarrier.carrierId}:${savedCount}`} carrierId={shownCarrier.carrierId} />
    </section> : null}
    {dialog === null ? null : dialog === 'add'
      ? <CarrierDialog onSaved={saved} onClose={() => setDialog(null)} />
      : <CarrierDialog carrier={dialog} onSaved={saved} onClose={() => setDialog(null)} />}
  </div>;
}

function CarrierRecords({ carrierId }: { carrierId: string }) {
  const load = useCallback((signal: AbortSignal) => listCarrierRecords(carrierId, signal), [carrierId]);
  return <SetupRecords noun="物流商" load={load} otherChanges={carrierChanges} />;
}
