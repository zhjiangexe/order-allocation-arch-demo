import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation } from 'react-router';

import type { Catalog } from '../api/catalog';
import { getStockInFacility, listCommittableStock, listStockRecords } from '../api/stock';
import { facilityStockLines, type StockLine } from '../api/stockLines';
import type { CommittableStockView, StockBatchView, StockQuantView, StockRecordView } from '../api/types';
import { usePermissions } from '../auth/AuthGate';
import { DataTable } from '../components/DataTable';
import { Select, SelectOption } from '../components/Select';
import { StockCorrectionDialog } from '../components/StockCorrectionDialog';
import { StockTable } from '../components/StockTable';
import { useCatalogState } from '../hooks/useCatalog';
import { useUserNames } from '../hooks/useUserNames';
import { stockRecordTypeLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { productNameOf } from '../inbound/InboundDialog';
import { NewOrderLink } from '../inbound/NewOrderLink';
import { useOwnerSession } from '../owner/OwnerSession';

/** 一個貨主在一個倉庫的全部庫存與異動紀錄；增加庫存一律從入庫單進來，這裡只能更正。 */
export function StockPage() {
  const ownerId = useOwnerSession()?.owner?.ownerId;
  const { catalog, loading, error } = useCatalogState();
  // 從入庫單過來更正時，直接打開同一個倉庫。
  const requested = (useLocation().state as { facilityId?: string } | null)?.facilityId;
  const [facilityId, setFacilityId] = useState(requested ?? '');
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>庫存</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!ownerId || loading}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(ownerId ? catalog.facilitiesOf(ownerId) : []).map(facility =>
          <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
    </div>
    {loading ? <p role="status">載入商品與倉庫中…</p> : error ? <p role="alert">商品與倉庫載入失敗：{error}，請重新載入頁面。</p>
      : ownerId && facilityId ? <FacilityStock key={facilityId} ownerId={ownerId} facilityId={facilityId} catalog={catalog} />
        : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function FacilityStock({ ownerId, facilityId, catalog }: { ownerId: string; facilityId: string; catalog: Catalog }) {
  const { correctStock, createInboundOrder } = usePermissions();
  const { stock, committable, records, error, reload } = useFacilityStock(ownerId, facilityId);
  const [correcting, setCorrecting] = useState<{ line: StockLine; batch: StockBatchView } | null>(null);
  const locations = catalog.locationsOf(facilityId);
  const locationName = (locationId: string) => locations.find(location => location.locationId === locationId)?.name ?? locationId;
  const productName = productNameOf(catalog, ownerId);

  function finish() {
    setCorrecting(null);
    reload();
  }

  return <>
    {error ? <p role="alert">庫存載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    {!stock ? error ? null : <p role="status">載入庫存中…</p> : <>
      <section className={styles.box}>
        <StockTable lines={facilityStockLines(catalog, ownerId, stock, committable)} locationName={locationName}
          onCorrect={correctStock ? (line, batch) => setCorrecting({ line, batch }) : undefined}
          supplyLink={createInboundOrder ? line => (line.sku
            ? <NewOrderLink draft={{ ownerId, facilityId, quantities: { [line.skuCode]: '' } }} /> : null) : undefined} />
      </section>
      <StockHistory records={records} productName={productName} locationName={locationName} />
    </>}
    {correcting ? <StockCorrectionDialog batch={correcting.batch} productName={productName(correcting.line.skuCode)}
      locations={locations} onDone={finish} onClose={finish} /> : null}
  </>;
}

function StockHistory({ records, productName, locationName }: {
  records: readonly StockRecordView[]; productName: (skuCode: string) => string; locationName: (locationId: string) => string;
}) {
  const nameOf = useUserNames(useMemo(() => records.map(entry => entry.userId), [records]));
  return <section className={styles.box}>
    <h3>庫存異動紀錄</h3>
    <p className={styles.muted}>最近 50 筆。只會新增，不能修改或刪除。</p>
    <DataTable label="庫存異動紀錄" empty="還沒有異動。" headers={['時間', '操作人', '動作', '內容（改前 → 改後）', '原因']} rows={records.map(entry => ({
      key: `${entry.type}:${entry.referenceId}`,
      cells: [
        new Date(entry.at).toLocaleString('zh-TW', { hour12: false, dateStyle: 'short', timeStyle: 'short' }),
        nameOf(entry.userId),
        stockRecordTypeLabel(entry.type),
        <ul className={styles.lines}>{entry.changes.map(change => <li key={change.stockQuantId}>
          {productName(change.sku)}　{locationName(change.locationId)}　{change.expiryDate ? `效期 ${change.expiryDate}` : '沒有效期'}：
          {change.onHandBefore} → {change.onHandAfter} 件
        </li>)}</ul>,
        entry.reason ?? (entry.inboundOrderId ? <Link to={`/inbound/${entry.inboundOrderId}`}>查看入庫單</Link> : null),
      ],
    }))} />
  </section>;
}

function useFacilityStock(ownerId: string, facilityId: string) {
  const [state, setState] = useState<{
    stock: StockQuantView | null; committable: CommittableStockView[]; records: StockRecordView[]; error: string | null;
  }>({ stock: null, committable: [], records: [], error: null });
  const [version, setVersion] = useState(0);
  const reload = useCallback(() => setVersion(current => current + 1), []);
  useEffect(() => {
    const controller = new AbortController();
    Promise.all([getStockInFacility(ownerId, facilityId, controller.signal), listCommittableStock(ownerId, facilityId, controller.signal),
      listStockRecords(ownerId, facilityId, controller.signal)])
      .then(([stock, committable, records]) => { if (!controller.signal.aborted) setState({ stock, committable, records, error: null }); })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setState(previous => ({ ...previous, error: cause instanceof Error ? cause.message : String(cause) }));
      });
    return () => controller.abort();
  }, [ownerId, facilityId, version]);
  return { ...state, reload };
}
