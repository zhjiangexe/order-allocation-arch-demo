import { useRef, useState } from 'react';
import type { FormEvent } from 'react';

import { getCartonStaging, stageCarton, type CartonStaging } from '../api/outbound';
import { DataTable } from '../components/DataTable';
import { Field } from '../components/Field';
import { Select, SelectOption } from '../components/Select';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { deliveryLabel, useCarriers } from '../hooks/useCarriers';
import { useFacilities } from '../hooks/useFacilities';
import { useLoads } from '../hooks/useLoads';
import { errorLabel } from '../i18n/labels';
import styles from '../inbound/Inbound.module.css';
import { formatTime } from './PackingWorkPage';

/** 集貨：掃箱號，畫面告訴你要放到哪個門口；放好後掃門口確認。 */
export function StagingPage() {
  const { facilities, error } = useFacilities();
  const [facilityId, setFacilityId] = useState('');
  return <div className={styles.page}>
    <div className={styles.row}>
      <h2>集貨</h2>
      <Select aria-label="倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle disabled={!facilities}>
        <SelectOption value="">請選擇倉庫</SelectOption>
        {(facilities ?? []).map(facility =>
          <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
    </div>
    {error ? <p role="alert">倉庫載入失敗：{error}，請重新載入頁面。</p>
      : !facilities ? <p role="status">載入倉庫中…</p>
        : facilityId ? <Staging key={facilityId} facilityId={facilityId} />
          : <p className={styles.muted}>請先選擇倉庫。</p>}
  </div>;
}

function Staging({ facilityId }: { facilityId: string }) {
  const { loads, dockDoors, error, reload } = useLoads(facilityId);
  const { carriers } = useCarriers();
  const [cartonNo, setCartonNo] = useState('');
  const [doorCode, setDoorCode] = useState('');
  const [target, setTarget] = useState<CartonStaging | null>(null);
  const [staged, setStaged] = useState<CartonStaging | null>(null);
  const [unknownDoor, setUnknownDoor] = useState<string | null>(null);
  const cartonInput = useRef<HTMLInputElement>(null);
  const { state: finding, run: find } = useAsyncAction((code: string) => getCartonStaging(facilityId, code));
  const { state: saving, run: stage, reset } = useAsyncAction((code: string, dockDoorId: string) => stageCarton(facilityId, code, dockDoorId));

  const doorName = (dockDoorId: string) => {
    const dockDoor = dockDoors.find(candidate => candidate.dockDoorId === dockDoorId);
    return dockDoor ? `${dockDoor.name}（${dockDoor.code}）` : dockDoorId;
  };

  async function scanCarton(event: FormEvent) {
    event.preventDefault();
    if (finding.status === 'pending') return;
    setTarget(null);
    setStaged(null);
    setUnknownDoor(null);
    setDoorCode('');
    reset();
    const found = await find(cartonNo.trim().toUpperCase());
    if (found) setTarget(found);
    else cartonInput.current?.select();
  }

  async function scanDoor(event: FormEvent) {
    event.preventDefault();
    if (!target || saving.status === 'pending') return;
    const scanned = doorCode.trim();
    const dockDoor = dockDoors.find(candidate => candidate.code.toUpperCase() === scanned.toUpperCase());
    setUnknownDoor(dockDoor ? null : scanned);
    if (!dockDoor) return;
    const saved = await stage(target.cartonNo, dockDoor.dockDoorId);
    setDoorCode('');
    if (!saved) return;
    setStaged(saved);
    setTarget(null);
    setCartonNo('');
    reload();
    cartonInput.current?.focus();
  }

  if (error && !loads) return <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p>;
  if (!loads) return <p role="status">載入班車中…</p>;
  const waiting = loads.flatMap(load => load.shipments.filter(shipment => shipment.progress === 'NOT_AT_DOOR').map(shipment => ({ load, shipment })));
  return <>
    <section className={styles.box}>
      <form onSubmit={event => void scanCarton(event)}>
        <fieldset className={styles.putaway}>
          <legend>第 1 步：掃箱號</legend>
          <Field label="箱號">
            <input ref={cartonInput} autoFocus required maxLength={32} placeholder="CTN…" value={cartonNo} onChange={event => setCartonNo(event.target.value)} />
          </Field>
          <button type="submit" disabled={finding.status === 'pending'}>查要放哪裡</button>
          {finding.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(finding.message)}</p> : null}
        </fieldset>
      </form>
      {target ? <form onSubmit={event => void scanDoor(event)}>
        <fieldset className={styles.putaway}>
          <legend>第 2 步：放到門口，掃門口</legend>
          <p className={styles.big}>放到 {doorName(target.dockDoorId)}</p>
          <p className={styles.full}>{target.cartonNo}：{target.externalOrderNo} 的第 {target.sequenceNo}／{target.cartonCount} 箱，
            {deliveryLabel(target, carriers)} {formatTime(target.plannedDepartureAt)} 離開</p>
          {target.currentDockDoorId === target.dockDoorId ? <p className={`${styles.full} ${styles.ok}`}>這一箱已經在這個門口了，可以直接掃下一箱。</p>
            : target.currentDockDoorId ? <p className={`${styles.full} ${styles.warn}`}>這一箱現在在 {doorName(target.currentDockDoorId)}，班車換門了，請搬過來。</p> : null}
          <Field label="門口">
            <input autoFocus required maxLength={64} value={doorCode} onChange={event => setDoorCode(event.target.value)} />
          </Field>
          <button type="submit" className={styles.main} disabled={saving.status === 'pending'}>確認放好了</button>
          {unknownDoor ? <p role="alert" className={`${styles.full} ${styles.bad}`}>這座倉庫沒有門口「{unknownDoor}」，請再掃一次。</p> : null}
          {saving.status === 'failure' ? <p role="alert" className={`${styles.full} ${styles.bad}`}>{errorLabel(saving.message)}</p> : null}
        </fieldset>
      </form> : null}
      {staged ? <p role="status" className={styles.note}>{staged.cartonNo} 已放到 {doorName(staged.dockDoorId)}。
        {staged.allAtDoor ? <strong>{staged.externalOrderNo} 的 {staged.cartonCount} 箱都到了。</strong>
          : `${staged.externalOrderNo} 已到 ${staged.cartonsAtDoor}／${staged.cartonCount} 箱。`}</p> : null}
    </section>
    <section className={styles.box}>
      {error ? <p role="alert">班車載入失敗：{error} <button type="button" onClick={reload}>重試</button></p> : null}
      <div className={styles.row}>
        <h3>還沒到齊的出貨單 {waiting.length} 張</h3>
        <span className={styles.push}><button type="button" onClick={reload}>重新整理</button></span>
      </div>
      <p className={styles.muted}>包好、已經排進班車的單才會出現在這裡，早離開的班車排前面。</p>
      <DataTable label="還沒到齊的出貨單" empty="沒有要送到門口的箱子。" headers={['訂單', '門口', '怎麼送', '班車離開', '已到門口']}
        rows={waiting.map(({ load, shipment }) => ({
          key: shipment.shipmentId,
          cells: [
            shipment.externalOrderNo, load.dockDoorCode, deliveryLabel(load, carriers), formatTime(load.plannedDepartureAt),
            `${shipment.cartonsAtDoor + shipment.cartonsLoaded}／${shipment.cartonCount} 箱`,
          ],
        }))} />
    </section>
  </>;
}
