import { useState } from 'react';
import type { ReactNode } from 'react';

import type { CodeAndName, FacilityView, OwnerView, StockLocationView } from '../api/types';
import {
  createFacility, createOwner, createStockLocation, updateFacility, updateOwner, updateStockLocation,
} from '../api/warehouseSetup';
import type { Warehouse } from '../hooks/useWarehouses';
import { ReasonField, TextField } from './Field';
import { SaveDialog } from './SaveDialog';
import styles from './SetupDialogs.module.css';

interface DialogProps { onSaved: () => void; onClose: () => void }

export function FacilityDialog({ facility, ...props }: DialogProps & { facility?: FacilityView }) {
  return <CodeAndNameDialog {...props} noun="倉庫" current={facility}
    save={(fields, reason) => (facility ? updateFacility(facility.facilityId, { ...fields, reason }) : createFacility(fields))} />;
}

export function LocationDialog({ facility, location, ...props }: DialogProps & { facility: FacilityView; location?: StockLocationView }) {
  return <CodeAndNameDialog {...props} noun="儲位" current={location} allowSlash
    save={(fields, reason) => (location
      ? updateStockLocation(facility.facilityId, location.locationId, { ...fields, reason })
      : createStockLocation(facility.facilityId, fields))} />;
}

/** 還沒有儲位的倉庫不能收貨與出貨，因此不能勾選。 */
export function OwnerDialog({ owner, usedFacilityIds = [], warehouses, ...props }: DialogProps & {
  owner?: OwnerView; usedFacilityIds?: readonly string[]; warehouses: readonly Warehouse[];
}) {
  const [facilityIds, setFacilityIds] = useState<ReadonlySet<string>>(new Set(usedFacilityIds));

  function toggle(facilityId: string) {
    const next = new Set(facilityIds);
    if (!next.delete(facilityId)) next.add(facilityId);
    setFacilityIds(next);
  }

  return <CodeAndNameDialog {...props} noun="貨主" current={owner}
    save={(fields, reason) => {
      const details = { ...fields, facilityIds: [...facilityIds] };
      return owner ? updateOwner(owner.ownerId, { ...details, reason }) : createOwner(details);
    }}>
    <fieldset className={styles.warehouses}>
      <legend>可以使用的倉庫</legend>
      {warehouses.length === 0 ? <p>還沒有倉庫。先建立貨主，之後再回來勾選。</p> : warehouses.map(({ facilityId, name, code, locations }) => {
        const unavailable = locations.length === 0 && !facilityIds.has(facilityId);
        return <label key={facilityId}>
          <input type="checkbox" checked={facilityIds.has(facilityId)} disabled={unavailable} onChange={() => toggle(facilityId)} />
          {name}（{code}）{unavailable ? '：還沒有儲位，不能使用' : ''}
        </label>;
      })}
    </fieldset>
  </CodeAndNameDialog>;
}

/** 有 `current` 時是修改，必須填原因，因為每次修改都會留下紀錄。 */
function CodeAndNameDialog({ noun, current, allowSlash = false, save, onSaved, onClose, children }: DialogProps & {
  noun: string; current: CodeAndName | undefined; allowSlash?: boolean;
  save: (fields: CodeAndName, reason: string) => Promise<unknown>; children?: ReactNode;
}) {
  const [code, setCode] = useState(current?.code ?? '');
  const [name, setName] = useState(current?.name ?? '');
  const [reason, setReason] = useState('');

  return <SaveDialog title={current ? `修改${noun} ${current.code}` : `新增${noun}`} onSaved={onSaved} onClose={onClose}
    save={() => save({ code: code.trim(), name: name.trim() }, reason.trim())}>
    <TextField label={`${noun}代碼`} value={code} onChange={setCode}
      pattern={allowSlash ? '[A-Za-z0-9][A-Za-z0-9._\\/\\-]{0,63}' : '[A-Za-z0-9][A-Za-z0-9._\\-]{0,63}'}
      hint={allowSlash ? '英文字母、數字與 . _ / -，例如 A-01' : '英文字母、數字與 . _ -'} />
    <TextField label={`${noun}名稱`} value={name} onChange={setName} />
    {children}
    {current ? <ReasonField label="修改原因" value={reason} onChange={setReason} /> : null}
  </SaveDialog>;
}
