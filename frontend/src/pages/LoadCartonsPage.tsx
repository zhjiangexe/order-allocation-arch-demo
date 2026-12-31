import { useRef, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';
import { useSearchParams } from 'react-router';

import { loadCarton, type LoadShipment, type OutboundLoad } from '../api/outbound';
import type { CarrierView } from '../api/types';
import { DataTable } from '../components/DataTable';
import { Field } from '../components/Field';
import { LoadHandoverActions } from '../components/LoadHandoverActions';
import { RemoveShipmentDialog } from '../components/RemoveShipmentDialog';
import { Select, SelectOption } from '../components/Select';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { useFacilities } from '../hooks/useFacilities';
import { useLoads } from '../hooks/useLoads';
import { errorLabel } from '../i18n/labels';
import { loadingProblemMessage } from '../i18n/loadingProblems';
import styles from '../inbound/Inbound.module.css';
import { formatTime } from './PackingWorkPage';

/**
 * 上車：選班車，一箱一箱掃上車；全部上車後停止加箱，交接給司機或取貨人。
 * 選了哪座倉庫與哪班車記在網址，印完交接清單回來還是同一班車。
 */
export function LoadCartonsPage() {
  const { facilities, error } = useFacilities();
  const [params, setParams] = useSearchParams();
  const facilityId = params.get('facilityId') ?? '';
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>上車</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={next => setParams({ facilityId: next }, { replace: true })} autoSelectSingle disabled={!facilities}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(facilities ?? []).map(facility =>
          <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
    </div>
    {error ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !facilities ? <p role="status">載入倉庫中…</p>
        : facilityId ? <Loads key={facilityId} facilityId={facilityId} loadId={params.get('loadId') ?? ''}
          onSelect={loadId => setParams({ facilityId, loadId }, { replace: true })} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Loads({ facilityId, loadId, onSelect }: { facilityId: string; loadId: string; onSelect: (loadId: string) => void }) {
  const { loads, error, reload } = useLoads(facilityId);
  const { carriers } = useCarriers();
  const [notice, setNotice] = useState<ReactNode>(null);

  function changed(message: ReactNode) {
    setNotice(message);
    reload();
  }

  if (error && !loads) return <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!loads) return <p role="status">載入班車中…</p>;
  const load = loads.find(candidate => candidate.loadId === loadId);
  return <>
    {error ? <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
    {notice ? <p role="status" className={styles.note}>{notice}</p> : null}
    {loads.length === 0 ? <p className={styles.muted}>沒有等著上車的班車。請主管到「出貨」頁開班車。</p>
      : <div className={styles.row}>
        <Select aria-label="班車" value={load ? loadId : ''} onValueChange={next => { onSelect(next); setNotice(null); }}>
          <SelectOption value="">請選擇班車</SelectOption>
          {loads.map(candidate => <SelectOption key={candidate.loadId} value={candidate.loadId}>
            {`${formatTime(candidate.plannedDepartureAt)} ${deliveryLabel(candidate, carriers)}（${candidate.dockDoorCode}）`}</SelectOption>)}
        </Select>
        <button type="button" onClick={reload}>重新整理</button>
      </div>}
    {load ? <LoadCartons key={load.loadId} facilityId={facilityId} load={load} carriers={carriers} onScanned={reload} onChanged={changed} /> : null}
  </>;
}

function LoadCartons({ facilityId, load, carriers, onScanned, onChanged }: {
  facilityId: string; load: OutboundLoad; carriers: readonly CarrierView[] | null;
  onScanned: () => void; onChanged: (message: ReactNode) => void;
}) {
  const [cartonNo, setCartonNo] = useState('');
  const [removing, setRemoving] = useState<LoadShipment | null>(null);
  const cartonInput = useRef<HTMLInputElement>(null);
  const { state, run } = useAsyncAction((code: string) => loadCarton(facilityId, load.loadId, code));
  const scanned = state.status === 'success' ? state.data : null;

  async function scan(event: FormEvent) {
    event.preventDefault();
    if (state.status === 'pending') return;
    const result = await run(cartonNo.trim().toUpperCase());
    if (result?.loaded) setCartonNo('');
    else cartonInput.current?.select();
    cartonInput.current?.focus();
    onScanned();
  }

  return <>
    <section className={styles.box} aria-label="掃箱上車">
      <div className={styles.row}>
        <h3>{formatTime(load.plannedDepartureAt)} {deliveryLabel(load, carriers)}，門口 {load.dockDoorCode}</h3>
        <span className={styles.push}><LoadHandoverActions facilityId={facilityId} load={load} onChanged={onChanged} /></span>
      </div>
      {load.status === 'LOADING_CLOSED'
        ? <p className={styles.note}>已經停止加箱。印出交接清單給司機或取貨人簽名，再按「確認交接」。</p>
        : <form onSubmit={event => void scan(event)}>
          <fieldset className={styles.putaway}>
            <legend>搬上車前掃箱號</legend>
            <Field label="箱號">
              <input ref={cartonInput} autoFocus required maxLength={32} placeholder="CTN…" value={cartonNo} onChange={event => setCartonNo(event.target.value)} />
            </Field>
            <button type="submit" className={styles.main} disabled={state.status === 'pending'}>上車</button>
            {state.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(state.message)}</p> : null}
            {scanned && !scanned.loaded ? <div role="alert" className={styles.full}>
              <p className={styles.bad}>{scanned.cartonNo} 不能上車。{scanned.externalOrderNo} 有 {scanned.problems.length} 個問題：</p>
              <ul>{scanned.problems.map(problem => <li key={JSON.stringify(problem)}>{loadingProblemMessage(problem)}</li>)}</ul>
            </div> : null}
          </fieldset>
        </form>}
      {scanned?.loaded && load.status === 'OPEN' ? <p role="status" className={styles.note}>{scanned.cartonNo} 已上車。
        {scanned.cartonsLoaded === scanned.cartonCount ? <strong>{scanned.externalOrderNo} 的 {scanned.cartonCount} 箱都上車了。</strong>
          : `${scanned.externalOrderNo} 已上車 ${scanned.cartonsLoaded}／${scanned.cartonCount} 箱。`}</p> : null}
    </section>
    <section className={styles.box}>
      <h3>這班車的出貨單 {load.shipments.length} 張</h3>
      <DataTable label="這班車的出貨單" empty="這班車還沒有出貨單。" headers={['訂單', '目前狀態', '已上車', '操作']}
        rows={load.shipments.map(shipment => ({
          key: shipment.shipmentId,
          cells: [
            shipment.externalOrderNo,
            <span className={shipment.progress === 'LOADED' ? styles.ok : shipment.progress === 'CANCELLED' ? styles.bad : undefined}>
              {progressLabel(shipment)}</span>,
            shipment.progress === 'NOT_PACKED' ? '—' : `${shipment.cartonsLoaded}／${shipment.cartonCount} 箱`,
            <button type="button" aria-label={`移出 ${shipment.externalOrderNo}`} onClick={() => setRemoving(shipment)}>移出</button>,
          ],
        }))} />
    </section>
    {removing ? <RemoveShipmentDialog facilityId={facilityId} load={load} shipment={removing}
      onSaved={() => { setRemoving(null); onChanged(`已把 ${removing.externalOrderNo} 移出班車。`); }}
      onClose={() => { setRemoving(null); onChanged(null); }} /> : null}
  </>;
}

function progressLabel(shipment: LoadShipment): string {
  switch (shipment.progress) {
    case 'NOT_PACKED':
      return '還沒包好';
    case 'NOT_AT_DOOR':
      return '箱子還沒到齊';
    case 'AT_DOOR':
      return '可以上車';
    case 'LOADED':
      return '都上車了';
    case 'CANCELLED':
      return '訂單取消，箱子要拿走';
  }
}
