import { useState } from 'react';

import { acceptShortDatedGoods, type ShortDatedShipment } from '../api/outbound';
import type { ShortDatedStock } from '../api/stock';
import type { Catalog } from '../api/catalog';
import { usePermissions } from '../auth/AuthGate';
import { CancelOrderDialog } from '../components/CancelOrderDialog';
import { DataTable } from '../components/DataTable';
import { ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { useCatalogState } from '../hooks/useCatalog';
import { useShortDated } from '../hooks/useShortDated';
import { errorLabel, shipmentStatusLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { productNameOf } from '../inbound/InboundDialog';
import { useOwnerSession } from '../owner/OwnerSession';
import { formatTime } from './PackingWorkPage';

/** 快到期：已經揀好但不夠新鮮的單等貨主決定，以及快低於商品設定天數的庫存。 */
export function ShortDatedPage() {
  const ownerId = useOwnerSession()?.owner?.ownerId;
  const { catalog, loading, error } = useCatalogState();
  return <div className={styles.page}>
    <div className={styles.row}><h2>快到期</h2></div>
    {loading ? <p role="status">載入商品與倉庫中…</p> : error ? <p role="alert">商品與倉庫載入失敗：{error}，請重新載入頁面。</p>
      : ownerId ? <ShortDated key={ownerId} ownerId={ownerId} catalog={catalog} />
        : <p className={styles.muted}>請先選擇貨主。</p>}
  </div>;
}

type Decision = { kind: 'accept' | 'cancel'; shipment: ShortDatedShipment };

function ShortDated({ ownerId, catalog }: { ownerId: string; catalog: Catalog }) {
  const { acceptShortDatedGoods: canAccept, cancelOrder } = usePermissions();
  const { data, error, reload } = useShortDated(ownerId);
  const [decision, setDecision] = useState<Decision | null>(null);
  const [result, setResult] = useState<string | null>(null);
  const productName = productNameOf(catalog, ownerId);
  const facilityName = (facilityId: string) =>
    catalog.facilitiesOf(ownerId).find(facility => facility.facilityId === facilityId)?.name ?? facilityId;
  const locationName = (stock: ShortDatedStock) =>
    catalog.locationsOf(stock.facilityId).find(location => location.locationId === stock.locationId)?.name ?? stock.locationId;

  const failure = error ? <p role="alert">快到期清單載入失敗：{errorLabel(error)} <button type="button" onClick={reload}>重試</button></p> : null;
  if (!data) return failure ?? <p role="status">載入快到期清單中…</p>;

  function finish(message: string) {
    setDecision(null);
    setResult(message);
    reload();
  }

  return <>
    {failure}
    {result ? <p role="status" className={styles.note}>{result}</p> : null}
    <section className={styles.box}>
      <div className={styles.row}>
        <h3>等貨主決定的出貨單 {data.shipments.length} 張</h3>
        <span className={styles.push}><button type="button" onClick={reload}>重新整理</button></span>
      </div>
      <p className={styles.muted}>貨已經揀好，但過了出貨期限還沒出，離到期太近。決定之前不能上車，也不能交給司機。
        {canAccept ? '' : '要不要照出，只有貨主人員能決定。'}</p>
      <DataTable label="等貨主決定的出貨單" empty="沒有要決定的出貨單。" headers={['訂單', '倉庫', '狀態', '不夠新鮮的貨', '決定']}
        rows={data.shipments.map(shipment => ({
          key: shipment.shipmentId,
          cells: [
            <>{shipment.externalOrderNo}<br /><span className={styles.muted}>期限 {formatTime(shipment.dispatchBy)}</span></>,
            facilityName(shipment.facilityId), shipmentStatusLabel(shipment.status),
            <GoodsList shipment={shipment} productName={productName} />,
            <div className={styles.rowActions}>
              {canAccept ? <button type="button" aria-label={`照出 ${shipment.externalOrderNo}`}
                onClick={() => setDecision({ kind: 'accept', shipment })}>照出</button> : null}
              {cancelOrder ? <button type="button" aria-label={`取消訂單 ${shipment.externalOrderNo}`}
                onClick={() => setDecision({ kind: 'cancel', shipment })}>取消訂單</button> : null}
            </div>,
          ],
        }))} />
    </section>
    <section className={styles.box}>
      <h3>快低於天數的庫存 {data.stock.length} 批</h3>
      <p className={styles.muted}>已經低於、或 7 天內會低於商品設定的「出貨時至少剩幾天」。沒過期的還可以給要求較低的訂單；系統不會自己報廢。</p>
      <DataTable label="快低於天數的庫存" empty="沒有快低於天數的貨。"
        headers={['商品', '倉庫', '儲位', '效期', '還剩', '商品設定', '狀況', '在手', '已指定']}
        rows={data.stock.map(stock => ({
          key: stock.stockQuantId,
          cells: [productName(stock.sku), facilityName(stock.facilityId), locationName(stock), stock.expiryDate,
            stock.remainingDays < 0 ? '—' : `${stock.remainingDays} 天`,
            stock.minRemainingDays ? `至少剩 ${stock.minRemainingDays} 天` : '沒過期就好',
            <StockCondition stock={stock} />, stock.onHandQuantity, stock.reservedQuantity],
        }))} />
    </section>
    {decision?.kind === 'accept' ? <AcceptDialog shipment={decision.shipment} productName={productName}
      onDone={changed => finish(changed ? `${decision.shipment.externalOrderNo} 已同意照出，倉庫可以上車了。` : `${decision.shipment.externalOrderNo} 已經不用決定了。`)}
      onClose={() => setDecision(null)} /> : null}
    {decision?.kind === 'cancel' ? <CancelOrderDialog order={decision.shipment} onRequested={() => finish(`${decision.shipment.externalOrderNo} 已送出取消。`)}
      onClose={() => setDecision(null)} /> : null}
  </>;
}

function GoodsList({ shipment, productName }: { shipment: ShortDatedShipment; productName: (skuCode: string) => string }) {
  return <ul className={styles.lines}>{shipment.goods.map(goods => <li key={`${goods.skuCode}/${goods.expiryDate}`}>
    {productName(goods.skuCode)} {goods.quantity} 件：效期 {goods.expiryDate}，今天出貨至少要到 {goods.requiredExpiryDate}
  </li>)}</ul>;
}

function StockCondition({ stock }: { stock: ShortDatedStock }) {
  if (stock.remainingDays < 0) return <span className={styles.bad}>已過期</span>;
  const daysLeft = stock.remainingDays - stock.minRemainingDays;
  if (daysLeft < 0) return <span className={styles.warn}>已低於設定</span>;
  return <>{daysLeft + 1} 天後{stock.minRemainingDays ? '低於設定' : '過期'}</>;
}

function AcceptDialog({ shipment, productName, onDone, onClose }: {
  shipment: ShortDatedShipment; productName: (skuCode: string) => string; onDone: (changed: boolean) => void; onClose: () => void;
}) {
  const [reason, setReason] = useState('');
  return <SaveDialog title={`照出 ${shipment.externalOrderNo}`} submitLabel="同意照出" closeLabel="返回"
    save={() => acceptShortDatedGoods(shipment, reason.trim())} onSaved={saved => onDone(saved.changed)} onClose={onClose}>
    <div className={styles.full}>
      <p>同意後，這張單的這些貨在過期以前都可以出：</p>
      <GoodsList shipment={shipment} productName={productName} />
    </div>
    <ReasonField value={reason} onChange={setReason} />
  </SaveDialog>;
}
