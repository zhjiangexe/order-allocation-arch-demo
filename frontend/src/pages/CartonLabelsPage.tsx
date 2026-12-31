import { Link, useParams } from 'react-router';

import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { errorLabel } from '../i18n/labels';
import inbound from '../inbound/Inbound.module.css';
import styles from './Packing.module.css';
import { useOwner, usePacking } from './PackingWorkPage';

/** 箱號標籤：一箱一張，貼在箱子外面。按列印時只印標籤，一張一頁。 */
export function CartonLabelsPage() {
  const { shipmentId = '' } = useParams();
  const { packing, error, reload } = usePacking(shipmentId);
  const { carriers } = useCarriers();
  const owner = useOwner(packing?.ownerId ?? '');
  if (error && !packing) return <div className={inbound.page}>
    <p role="alert">箱號標籤載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p>
  </div>;
  if (!packing) return <div className={inbound.page}><p role="status">載入箱號標籤中…</p></div>;
  const cartons = packing.cartons.filter(carton => carton.status === 'PACKED');
  return <div className={inbound.page}>
    <div className={`${inbound.row} ${styles.screenOnly}`}>
      <h2>箱號標籤</h2>
      <span>{packing.externalOrderNo}，共 {cartons.length} 箱</span>
      <span className={inbound.push}>
        <Link to={`/packing/${packing.shipmentId}`}>回到包裝</Link>
        <button type="button" className={inbound.main} disabled={cartons.length === 0} onClick={() => window.print()}>列印</button>
      </span>
    </div>
    {packing.status === 'IN_PROGRESS' ? <p className={`${inbound.note} ${styles.screenOnly}`}>
      這張出貨單還沒完成包裝。之後再建箱或移除箱子，「第幾箱／共幾箱」會改變，要重新列印。</p> : null}
    {cartons.length === 0 ? <p className={inbound.muted}>這張出貨單沒有可以列印的箱子。</p> : null}
    <div className={styles.labels}>
      {cartons.map(carton => <article key={carton.cartonId} className={styles.label} aria-label={`箱號標籤 ${carton.cartonNo}`}>
        <p className={styles.cartonNo}>{carton.cartonNo}</p>
        <p className={styles.sequence}>第 {carton.sequenceNo} 箱／共 {carton.cartonCount} 箱</p>
        <p>訂單：{packing.externalOrderNo}</p>
        <p>貨主：{owner.name}</p>
        <p>怎麼送：{deliveryLabel(packing, carriers)}</p>
        {carton.trackingNo ? <p>物流單號：{carton.trackingNo}</p> : null}
        <p className={styles.address}>送到：{packing.shipToZone} {packing.shipToAddress}</p>
      </article>)}
    </div>
  </div>;
}
