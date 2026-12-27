import { useState } from 'react';

import type { Catalog } from '../api/catalog';
import { confirmPutaway } from '../api/inbound';
import type { ArrivalView, InboundOrderView } from '../api/types';
import { Field, ReasonField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { Select, SelectOption } from '../components/Select';
import { errorLabel } from '../i18n/labels';
import styles from './Inbound.module.css';
import { OrderHeading } from './OrderHeading';
import { parseQuantity } from './parseQuantity';
import { remainingToPutAway, today } from './progress';

interface Row { putawayId: string; skuCode: string; quantity: string; locationId: string; expiryDate: string }

/**
 * 一次上架一車的多個商品，送出前先核對。
 *
 * <p>每一列有自己的編號並各自送出。中途失敗時，再按一次只送還沒成功的列，庫存不會重複增加。
 */
export function PutawayDialog({ order, arrival, ownerName, catalog, productName, onDone, onClose }: {
  order: InboundOrderView; arrival: ArrivalView; ownerName: string; catalog: Catalog; productName: (skuCode: string) => string;
  onDone: () => void; onClose: () => void;
}) {
  const [snapshot] = useState(arrival);
  const [rows, setRows] = useState<Row[]>(() => arrival.lines
    .filter(line => remainingToPutAway(arrival, line.skuCode) > 0)
    .map(line => ({
      putawayId: crypto.randomUUID(), skuCode: line.skuCode, quantity: String(remainingToPutAway(arrival, line.skuCode)),
      locationId: '', expiryDate: '',
    })));
  const [inDate, setInDate] = useState(today);
  const [asksReason, setAsksReason] = useState(false);
  const [reason, setReason] = useState('');
  const [reviewing, setReviewing] = useState(false);
  const [sent, setSent] = useState<ReadonlySet<string>>(new Set());

  const locations = catalog.locationsOf(order.facilityId);
  const locationName = (locationId: string) => locations.find(location => location.locationId === locationId)?.name ?? locationId;
  const hasExpiryDate = (skuCode: string) => catalog.findSku(order.ownerId, skuCode)?.hasExpiryDate ?? true;
  const excesses = [...new Set(rows.map(row => row.skuCode))].map(skuCode => {
    const remaining = remainingToPutAway(snapshot, skuCode);
    const total = rows.filter(row => row.skuCode === skuCode).reduce((sum, row) => sum + (parseQuantity(row.quantity) ?? 0), 0);
    return { skuCode, remaining, total, accepted: snapshot.lines.find(line => line.skuCode === skuCode)!.acceptedQuantity };
  }).filter(excess => excess.total > excess.remaining);

  function update(putawayId: string, change: Partial<Row>) {
    setRows(rows.map(row => (row.putawayId === putawayId ? { ...row, ...change } : row)));
  }

  function split(row: Row) {
    const quantity = parseQuantity(row.quantity) ?? 0;
    setRows(rows.flatMap(existing => (existing !== row ? [existing] : [
      { ...row, quantity: String(Math.ceil(quantity / 2) || '') },
      { ...row, putawayId: crypto.randomUUID(), quantity: String(Math.floor(quantity / 2) || ''), locationId: '' },
    ])));
  }

  function review() {
    for (const row of rows) {
      const name = productName(row.skuCode);
      if (!parseQuantity(row.quantity)) throw new Error(`請填寫「${name}」的件數。`);
      if (row.locationId === '') throw new Error(`請選擇「${name}」的儲位。`);
      if (hasExpiryDate(row.skuCode) && row.expiryDate === '') throw new Error(`請填寫「${name}」的效期。`);
    }
    if (excesses.length > 0 && !asksReason) {
      // 清掉數量，逼著重新點過再填，而不是直接補一個原因。
      setAsksReason(true);
      setRows(rows.map(row => (excesses.some(excess => excess.skuCode === row.skuCode) ? { ...row, quantity: '' } : row)));
      throw new Error(`${excesses.map(excess => `「${productName(excess.skuCode)}」最多還能上架 ${excess.remaining} 件，剛才填了 ${excess.total} 件。`).join('')}請重新點數；如果真的比較多，重新輸入數量並填寫原因。`);
    }
    if (excesses.length > 0 && reason.trim() === '') throw new Error('數量比良品多，請填寫原因。');
    setReviewing(true);
    return null;
  }

  async function send() {
    const remaining = new Map(snapshot.lines.map(line => [line.skuCode, remainingToPutAway(snapshot, line.skuCode)]));
    const done = new Set(sent);
    for (const row of rows) {
      const quantity = parseQuantity(row.quantity)!;
      const left = remaining.get(row.skuCode)!;
      remaining.set(row.skuCode, Math.max(0, left - quantity));
      if (done.has(row.putawayId)) continue;
      try {
        await confirmPutaway(order.inboundOrderId, arrival.arrivalId, {
          putawayId: row.putawayId, skuCode: row.skuCode, locationId: row.locationId, inDate, quantity,
          expiryDate: hasExpiryDate(row.skuCode) ? row.expiryDate : null,
          overageReason: quantity > left ? reason.trim() : null,
        });
      } catch (cause) {
        const message = errorLabel(cause instanceof Error ? cause.message : String(cause));
        throw new Error(done.size === 0 ? message
          : `已上架 ${done.size} 筆，還有 ${rows.length - done.size} 筆沒有送出。再按一次只會送剩下的。（${message}）`);
      }
      done.add(row.putawayId);
      setSent(new Set(done));
    }
    return done;
  }

  return <SaveDialog title={reviewing ? '核對後再送出' : `第 ${arrival.sequence} 車上架`} submitLabel={reviewing ? '確認上架' : '下一步：核對'}
    blocked={rows.length === 0} save={async () => (reviewing ? send() : review())}
    onSaved={result => { if (result) onDone(); }} onClose={onClose}>
    <OrderHeading order={order} ownerName={ownerName} />
    {reviewing ? <>
      <p className={styles.full}>送出後庫存就會增加。入庫日 {inDate}</p>
      <ul className={styles.review}>{rows.map(row => <li key={row.putawayId}>
        <strong>{productName(row.skuCode)}　{row.quantity} 件 → {locationName(row.locationId)}</strong>{' '}
        {hasExpiryDate(row.skuCode) ? <>效期 {row.expiryDate}{row.expiryDate < today() ? <span className={styles.bad}>　已過期</span> : null}</> : '沒有效期'}
        {sent.has(row.putawayId) ? <span className={styles.ok}>　已上架</span> : null}
      </li>)}</ul>
      {excesses.map(excess => <p key={excess.skuCode} className={styles.note}>
        「{productName(excess.skuCode)}」良品會從 {excess.accepted} 改成 {excess.accepted + excess.total - excess.remaining}，原因：{reason.trim()}
      </p>)}
      <button type="button" disabled={sent.size > 0} onClick={() => setReviewing(false)}>回去修改</button>
    </> : <>
      <ul className={styles.plain}>{snapshot.lines.map(line => <li key={line.skuCode}>
        {productName(line.skuCode)}：已上架 {line.putawayQuantity}／良品 {line.acceptedQuantity}
      </li>)}</ul>
      <Field label="入庫日"><input type="date" required value={inDate} onChange={event => setInDate(event.target.value)} /></Field>
      {rows.map((row, index) => {
        const name = productName(row.skuCode);
        return <fieldset key={row.putawayId} className={styles.putaway}>
          <legend>{name}</legend>
          <Field label="本次上架"><input className={styles.quantity} aria-label={`${name} 本次上架`} inputMode="numeric"
            value={row.quantity} onChange={event => update(row.putawayId, { quantity: event.target.value })} /></Field>
          <Field label="儲位">
            <Select aria-label={`${name} 儲位`} value={row.locationId} autoSelectSingle
              onValueChange={locationId => update(row.putawayId, { locationId })}>
              {locations.map(location => <SelectOption key={location.locationId} value={location.locationId}>{location.name}（{location.code}）</SelectOption>)}
            </Select>
          </Field>
          {hasExpiryDate(row.skuCode)
            ? <Field label="效期"><input type="date" aria-label={`${name} 效期`} value={row.expiryDate}
              onChange={event => update(row.putawayId, { expiryDate: event.target.value })} /></Field>
            : <p className={styles.muted}>沒有效期</p>}
          <span className={styles.rowActions}>
            <button type="button" onClick={() => split(row)}>拆成兩個儲位</button>
            {rows.length > 1 ? <button type="button" onClick={() => setRows(rows.filter((_, i) => i !== index))}>這次不上</button> : null}
          </span>
        </fieldset>;
      })}
      {asksReason ? <ReasonField label="為什麼比良品多？" value={reason} onChange={setReason} /> : null}
    </>}
  </SaveDialog>;
}
