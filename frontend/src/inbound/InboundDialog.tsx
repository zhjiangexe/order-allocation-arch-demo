import type { Catalog } from '../api/catalog';
import { cancelInboundOrder, closePutaway, closeReceiving } from '../api/inbound';
import type { ArrivalView, InboundOrderView } from '../api/types';
import { InspectionDialog } from './InspectionDialog';
import { AdjustmentDialog, ArrivalDialog, NoteDialog, ReasonDialog } from './OrderDialogs';
import { remainingToPutAway } from './progress';
import { PutawayDialog } from './PutawayDialog';

export type InboundAction =
  | { kind: 'arrive' }
  | { kind: 'inspect'; arrival: ArrivalView | null }
  | { kind: 'put-away'; arrival: ArrivalView }
  | { kind: 'adjust'; arrival: ArrivalView; skuCode: string }
  | { kind: 'close-putaway'; arrival: ArrivalView }
  | { kind: 'close-receiving' }
  | { kind: 'cancel' }
  | { kind: 'edit-note' };

/** 一張入庫單的各種操作視窗；清單與詳情共用。 */
export function InboundDialog({ action, order, ownerName, catalog, onDone, onClose }: {
  action: InboundAction; order: InboundOrderView; ownerName: string; catalog: Catalog; onDone: () => void; onClose: () => void;
}) {
  const productName = productNameOf(catalog, order.ownerId);
  const shared = { order, ownerName, productName, onDone, onClose };
  switch (action.kind) {
    case 'arrive':
      return <ArrivalDialog orders={[order]} ownerName={() => ownerName} productName={productName} onDone={onDone} onClose={onClose} />;
    case 'inspect': return <InspectionDialog {...shared} arrival={action.arrival} />;
    case 'put-away': return <PutawayDialog {...shared} arrival={action.arrival} catalog={catalog} />;
    case 'adjust': return <AdjustmentDialog {...shared} arrival={action.arrival} skuCode={action.skuCode} />;
    case 'close-putaway':
      return <ReasonDialog title="剩下的不上架" onDone={onDone} onClose={onClose}
        description={`第 ${action.arrival.sequence} 車還有 ${remainingToPutAway(action.arrival)} 件沒有上架，之後不能再上架。`}
        save={reason => closePutaway(order.inboundOrderId, action.arrival.arrivalId, reason)} />;
    case 'close-receiving':
      return <ReasonDialog title="不會再送，結束" description="結束後不能再收貨，之後送來的要另外開單。" onDone={onDone} onClose={onClose}
        save={reason => closeReceiving(order.inboundOrderId, reason)} />;
    case 'cancel':
      return <ReasonDialog title="取消入庫單" description="取消後不能恢復，單子和紀錄都會留著。" onDone={onDone} onClose={onClose}
        save={reason => cancelInboundOrder(order.inboundOrderId, reason)} />;
    case 'edit-note': return <NoteDialog order={order} onDone={onDone} onClose={onClose} />;
  }
}

/** 查不到商品時顯示規格編碼。 */
export function productNameOf(catalog: Catalog, ownerId: string) {
  return (skuCode: string) => {
    const sku = catalog.findSku(ownerId, skuCode);
    return sku ? `${sku.productName}・${sku.specName}` : skuCode;
  };
}
