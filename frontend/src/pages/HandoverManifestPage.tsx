import { useCallback, useEffect, useState } from 'react';
import { Link, useParams } from 'react-router';

import { getHandoverManifest, type HandoverManifest } from '../api/outbound';
import { usePermissions } from '../auth/AuthGate';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { errorLabel, weightLabel } from '../i18n/labels';
import inbound from '../inbound/Inbound.module.css';
import { useOwnerSession } from '../owner/OwnerSession';
import packing from './Packing.module.css';
import { formatTime } from './PackingWorkPage';
import styles from './HandoverManifestPage.module.css';

/** 交接清單：這班車載走的每一張單與每一箱，印出來給司機或取貨人簽名。 */
export function HandoverManifestPage() {
  const { facilityId = '', loadId = '' } = useParams();
  const { loadCartons } = usePermissions();
  const { manifest, error, reload } = useManifest(facilityId, loadId);
  const { carriers } = useCarriers();
  const owners = useOwnerSession()?.owners;
  if (error) return <div className={inbound.page}>
    <p role="alert">交接清單載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p>
  </div>;
  if (!manifest) return <div className={inbound.page}><p role="status">載入交接清單中…</p></div>;
  const ownerName = (ownerId: string) => owners?.find(owner => owner.ownerId === ownerId)?.name ?? ownerId;
  return <div className={inbound.page}>
    <div className={inbound.row}>
      <h2>交接清單</h2>
      <span className={`${inbound.push} ${packing.screenOnly}`}>
        {loadCartons ? <Link to={`/load-cartons?facilityId=${facilityId}&loadId=${loadId}`}>回到上車</Link> : null}
        <button type="button" className={inbound.main} onClick={() => window.print()}>列印</button>
      </span>
    </div>
    <dl className={styles.summary}>
      <div><dt>怎麼送</dt><dd>{deliveryLabel(manifest, carriers)}</dd></div>
      <div><dt>門口</dt><dd>{manifest.dockDoorCode}</dd></div>
      <div><dt>預計離開</dt><dd>{formatTime(manifest.plannedDepartureAt)}</dd></div>
      <div><dt>共</dt><dd>{manifest.shipments.length} 張單，{manifest.cartonCount} 箱</dd></div>
      {manifest.handedOverAt ? <div><dt>交接時間</dt><dd>{formatTime(manifest.handedOverAt)}</dd></div> : null}
    </dl>
    <table className={styles.cartons} aria-label="交接的箱子">
      <thead><tr><th>訂單</th><th>貨主</th><th>送到</th><th>箱號</th><th>物流單號</th><th>重量</th></tr></thead>
      {manifest.shipments.map(shipment => <tbody key={shipment.shipmentId}>
        {shipment.cartons.map((carton, index) => <tr key={carton.cartonNo}>
          {index === 0 ? <>
            <th scope="rowgroup" rowSpan={shipment.cartons.length}>{shipment.externalOrderNo}<br />{shipment.cartons.length} 箱</th>
            <td rowSpan={shipment.cartons.length}>{ownerName(shipment.ownerId)}</td>
            <td rowSpan={shipment.cartons.length}>{shipment.shipToZone} {shipment.shipToAddress}</td>
          </> : null}
          <td>{carton.cartonNo}</td><td>{carton.trackingNo ?? '—'}</td><td>{carton.weightGrams === null ? '—' : weightLabel(carton.weightGrams)}</td>
        </tr>)}
      </tbody>)}
    </table>
    <div className={styles.signatures}>
      <p>司機或取貨人：{manifest.receiverName ?? ''}</p>
      <p>倉庫人員：</p>
    </div>
  </div>;
}

function useManifest(facilityId: string, loadId: string) {
  const [state, setState] = useState<{ manifest: HandoverManifest | null; error: string | null }>({ manifest: null, error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    getHandoverManifest(facilityId, loadId, controller.signal)
      .then(manifest => { if (!controller.signal.aborted) setState({ manifest, error: null }); })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState({ manifest: null, error: cause instanceof Error ? cause.message : String(cause) });
      });
    return () => controller.abort();
  }, [facilityId, loadId, version]);
  return { ...state, reload };
}
