import { useState } from 'react';
import type { ReactNode } from 'react';
import { Link } from 'react-router';

import { cancelLoad, closeLoading, handOverLoad, type BlockedShipment, type OutboundLoad } from '../api/outbound';
import { usePermissions } from '../auth/AuthGate';
import { loadingProblemMessage } from '../i18n/loadingProblems';
import styles from '../inbound/Inbound.module.css';
import { Field, ReasonField } from './Field';
import { SaveDialog } from './SaveDialog';

type Dialog = 'close' | 'handover' | 'cancel';

export const manifestPath = (facilityId: string, loadId: string) => `/load-cartons/${facilityId}/${loadId}/manifest`;

/**
 * 班車的下一步：停止加箱、列印交接清單、確認交接，或取消沒有用到的班車。
 *
 * @param onChanged 完成後的說明；沒有完成就關閉視窗時是 null，仍要重新讀取
 */
export function LoadHandoverActions({ facilityId, load, onChanged }: {
  facilityId: string; load: OutboundLoad; onChanged: (message: ReactNode) => void;
}) {
  const { loadCartons } = usePermissions();
  const [dialog, setDialog] = useState<Dialog | null>(null);
  const closed = load.status === 'LOADING_CLOSED';
  const cartonsLoaded = load.shipments.reduce((sum, shipment) => sum + shipment.cartonsLoaded, 0);
  const manifestLink = <Link to={manifestPath(facilityId, load.loadId)}>交接清單</Link>;

  function finish(message: ReactNode) {
    setDialog(null);
    onChanged(message);
  }

  return <>
    {closed ? manifestLink : null}
    {loadCartons ? <>
      {cartonsLoaded === 0 ? <button type="button" onClick={() => setDialog('cancel')}>取消班車</button> : null}
      {closed ? <button type="button" className={styles.main} onClick={() => setDialog('handover')}>確認交接</button>
        : <button type="button" disabled={cartonsLoaded === 0} onClick={() => setDialog('close')}>停止加箱</button>}
    </> : null}
    {dialog === 'close' ? <CloseLoadingDialog facilityId={facilityId} loadId={load.loadId} cartonsLoaded={cartonsLoaded}
      onDone={() => finish('已停止加箱。')} onClose={() => finish(null)} /> : null}
    {dialog === 'handover' ? <HandOverDialog facilityId={facilityId} load={load} cartonsLoaded={cartonsLoaded}
      onDone={() => finish(<>已確認交接 {cartonsLoaded} 箱，可以再印一次{manifestLink}。</>)} onClose={() => finish(null)} /> : null}
    {dialog === 'cancel' ? <CancelLoadDialog facilityId={facilityId} load={load}
      onDone={() => finish('已取消班車。')} onClose={() => finish(null)} /> : null}
  </>;
}

function CloseLoadingDialog({ facilityId, loadId, cartonsLoaded, onDone, onClose }: {
  facilityId: string; loadId: string; cartonsLoaded: number; onDone: () => void; onClose: () => void;
}) {
  const [blocked, setBlocked] = useState<BlockedShipment[]>([]);
  return <SaveDialog title="停止加箱" submitLabel="停止加箱" save={() => closeLoading(facilityId, loadId)}
    onSaved={result => (result.completed ? onDone() : setBlocked(result.shipments))} onClose={onClose}>
    <p className={styles.big}>車上有 {cartonsLoaded} 箱</p>
    <p className={styles.full}>停止後不能再掃箱上車，也不能恢復。</p>
    <BlockedShipments shipments={blocked} />
  </SaveDialog>;
}

function HandOverDialog({ facilityId, load, cartonsLoaded, onDone, onClose }: {
  facilityId: string; load: OutboundLoad; cartonsLoaded: number; onDone: () => void; onClose: () => void;
}) {
  const [receiverName, setReceiverName] = useState('');
  const [blocked, setBlocked] = useState<BlockedShipment[]>([]);
  const required = load.deliveryMethod !== 'CARRIER';
  return <SaveDialog title="確認交接" submitLabel="確認交接"
    save={() => handOverLoad(facilityId, load.loadId, receiverName.trim() || null)}
    onSaved={result => (result.completed ? onDone() : setBlocked(result.shipments))} onClose={onClose}>
    <p className={styles.big}>共 {cartonsLoaded} 箱</p>
    <p className={styles.full}>確認後會扣庫存，不能取消。</p>
    <Field label={load.deliveryMethod === 'OWNER_PICKUP' ? '取貨人' : required ? '司機' : '司機（可以不填）'}>
      <input autoFocus required={required} maxLength={64} value={receiverName} onChange={event => setReceiverName(event.target.value)} />
    </Field>
    <BlockedShipments shipments={blocked} />
  </SaveDialog>;
}

function CancelLoadDialog({ facilityId, load, onDone, onClose }: {
  facilityId: string; load: OutboundLoad; onDone: () => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  return <SaveDialog title="取消班車" submitLabel="取消這班車" closeLabel="返回" save={() => cancelLoad(facilityId, load.loadId, reason.trim())} onSaved={onDone} onClose={onClose}>
    <p className={styles.full}>{load.shipments.length > 0
      ? `上面的 ${load.shipments.length} 張出貨單會一起移出，要再排到別班車。` : '這班車沒有出貨單。'}</p>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}

function BlockedShipments({ shipments }: { shipments: readonly BlockedShipment[] }) {
  if (shipments.length === 0) return null;
  return <div role="alert" className={styles.full}>
    <p className={styles.bad}>還不能完成，有 {shipments.length} 張單要先處理。補上箱子，或關閉視窗後把整張單移出。</p>
    <ul>{shipments.map(shipment => <li key={shipment.shipmentId}>{shipment.externalOrderNo}
      <ul>{shipment.problems.map(problem => <li key={JSON.stringify(problem)}>{loadingProblemMessage(problem)}</li>)}</ul>
    </li>)}</ul>
  </div>;
}
