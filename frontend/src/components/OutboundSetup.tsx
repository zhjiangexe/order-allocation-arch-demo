import { useCallback, useEffect, useState } from 'react';

import type { DockDoorView, FacilityView, OutboundSettings } from '../api/types';
import {
  getOutboundSettings, listDockDoorRecords, listDockDoors, listOutboundSettingsRecords,
} from '../api/warehouseSetup';
import { usePermissions } from '../auth/AuthGate';
import styles from '../inbound/Inbound.module.css';
import { DataTable } from './DataTable';
import { RecordList } from './RecordList';
import { DockDoorDialog, StagingDialog } from './SetupDialogs';
import { disabledChanges, SetupRecords } from './SetupRecords';

type Loaded = { dockDoors: DockDoorView[]; settings: OutboundSettings };

/** 一座倉庫出貨用的門口與設定。 */
export function OutboundSetup({ facility }: { facility: FacilityView }) {
  const { facilityId } = facility;
  const { maintainWarehouseSetup } = usePermissions();
  const [loaded, setLoaded] = useState<Loaded | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [dialog, setDialog] = useState<'add-door' | 'staging' | DockDoorView | null>(null);
  const [recordsOf, setRecordsOf] = useState<string | null>(null);
  /** 每次存檔或重試加一，讓清單與打開中的紀錄重新讀取。 */
  const [version, setVersion] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setError(null);
    Promise.all([listDockDoors(facilityId, controller.signal), getOutboundSettings(facilityId, controller.signal)])
      .then(([dockDoors, settings]) => { if (!controller.signal.aborted) setLoaded({ dockDoors, settings }); })
      .catch((cause: unknown) => {
        if (!controller.signal.aborted) setError(cause instanceof Error ? cause.message : String(cause));
      });
    return () => controller.abort();
  }, [facilityId, version]);

  if (error) return <p role="alert">門口與出貨設定載入失敗：{error} <button type="button" onClick={() => setVersion(version + 1)}>重試</button></p>;
  if (loaded === null) return <p role="status">載入門口與出貨設定中…</p>;

  const { dockDoors, settings } = loaded;
  const props = { facility, onClose: () => setDialog(null), onSaved: () => { setDialog(null); setVersion(version + 1); } };
  const recordsButton = (id: string, label: string) => <button type="button" aria-label={`${label} 的異動紀錄`} aria-expanded={recordsOf === id}
    onClick={() => setRecordsOf(recordsOf === id ? null : id)}>異動紀錄</button>;
  const shownDoor = dockDoors.find(({ dockDoorId }) => dockDoorId === recordsOf);

  return <>
    <section className={styles.box}>
      <div className={styles.row}>
        <h3>門口</h3>
        {maintainWarehouseSetup ? <span className={styles.push}>
          <button type="button" className={styles.main} onClick={() => setDialog('add-door')}>新增門口</button>
        </span> : null}
      </div>
      <DataTable label="門口" empty="還沒有門口。箱子上車前要先集中到門口。" headers={['代碼', '名稱', '狀態', '操作']}
        rows={dockDoors.map(dockDoor => ({
          key: dockDoor.dockDoorId,
          cells: [dockDoor.code, dockDoor.name, dockDoor.disabled ? '停用' : '啟用', <span className={styles.row}>
            {maintainWarehouseSetup ? <button type="button" aria-label={`修改門口 ${dockDoor.code}`} onClick={() => setDialog(dockDoor)}>修改</button> : null}
            {recordsButton(dockDoor.dockDoorId, dockDoor.code)}
          </span>],
        }))} />
    </section>
    {shownDoor ? <section className={styles.box}>
      <h3>{shownDoor.name}（{shownDoor.code}）的異動紀錄</h3>
      <DockDoorRecords key={`${shownDoor.dockDoorId}:${version}`} dockDoor={shownDoor} />
    </section> : null}
    <section className={styles.box}>
      <div className={styles.row}>
        <h3>出貨設定</h3>
        <span className={`${styles.row} ${styles.push}`}>
          {recordsButton('settings', '出貨設定')}
          {maintainWarehouseSetup ? <button type="button" onClick={() => setDialog('staging')}>{settings.stagingRequired ? '關閉集貨' : '開啟集貨'}</button> : null}
        </span>
      </div>
      <p><strong>集貨：{stagingLabel(settings)}</strong>　{settings.stagingRequired
        ? '包裝完成的箱子要先集中到門口，整張單都到了才能上車。'
        : '包裝完成就直接算已集貨。'}</p>
    </section>
    {recordsOf === 'settings' ? <section className={styles.box}>
      <h3>出貨設定的異動紀錄</h3>
      <SettingsRecords key={version} facilityId={facilityId} />
    </section> : null}
    {dialog === null ? null : dialog === 'add-door' ? <DockDoorDialog {...props} />
      : dialog === 'staging' ? <StagingDialog {...props} settings={settings} />
        : <DockDoorDialog {...props} dockDoor={dialog} />}
  </>;
}

const stagingLabel = ({ stagingRequired }: OutboundSettings) => (stagingRequired ? '開啟' : '關閉');

function DockDoorRecords({ dockDoor: { facilityId, dockDoorId } }: { dockDoor: DockDoorView }) {
  const load = useCallback((signal: AbortSignal) => listDockDoorRecords(facilityId, dockDoorId, signal), [facilityId, dockDoorId]);
  return <SetupRecords noun="門口" load={load} otherChanges={disabledChanges} />;
}

function SettingsRecords({ facilityId }: { facilityId: string }) {
  const load = useCallback((signal: AbortSignal) => listOutboundSettingsRecords(facilityId, signal), [facilityId]);
  return <RecordList load={load} empty="還沒有人改過，使用預設值。" title={() => '修改出貨設定'}
    changes={({ before, after }) => [`集貨：${stagingLabel(before)} → ${stagingLabel(after)}`]} />;
}
