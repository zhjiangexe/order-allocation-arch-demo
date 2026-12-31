import { useState } from 'react';

import { removeShipmentFromLoad, type LoadShipment, type OutboundLoad } from '../api/outbound';
import styles from '../inbound/Inbound.module.css';
import { ReasonField } from './Field';
import { SaveDialog } from './SaveDialog';

/** 把整張出貨單移出班車。箱子在門口或車上時，先說明要搬到哪裡。 */
export function RemoveShipmentDialog({ facilityId, load, shipment, onSaved, onClose }: {
  facilityId: string; load: OutboundLoad; shipment: LoadShipment; onSaved: () => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  const cancelled = shipment.progress === 'CANCELLED';
  return <SaveDialog title="移出班車" submitLabel="移出" onSaved={onSaved} onClose={onClose}
    save={() => removeShipmentFromLoad(facilityId, load.loadId, shipment.shipmentId, reason.trim())}>
    <p className={styles.big}>{shipment.externalOrderNo}</p>
    {shipment.cartonsLoaded > 0
      ? <p className={`${styles.full} ${styles.warn}`}>這張單有 {shipment.cartonsLoaded} 箱在車上，請先把箱子搬下車。</p> : null}
    <p className={styles.full}>{cancelled ? '請先確認箱子已經拿走。'
      : shipment.cartonsLoaded + shipment.occupiedDockDoorCodes.length > 0
        ? '移出後可以再排到別班車，到時要把箱子搬到那班車的門口。' : '移出後可以再排到別班車。'}</p>
    {load.status === 'LOADING_CLOSED'
      ? <p className={`${styles.full} ${styles.warn}`}>這班車的交接清單會改變，印過的請重印。</p> : null}
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}
