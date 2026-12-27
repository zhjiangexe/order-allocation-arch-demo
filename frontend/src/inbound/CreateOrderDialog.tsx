import { useState } from 'react';
import { Link } from 'react-router';

import { ApiError } from '../api/client';
import { createInboundOrder, listInboundOrders } from '../api/inbound';
import type { InboundOrderView, OwnerView } from '../api/types';
import { Field, TextField } from '../components/Field';
import { SaveDialog } from '../components/SaveDialog';
import { Select, SelectOption } from '../components/Select';
import { useCatalogState } from '../hooks/useCatalog';
import { errorCode, inboundOrderStatusLabel } from '../i18n/labels';
import styles from './Inbound.module.css';
import { parseQuantity } from './parseQuantity';
import { today } from './progress';

export interface OrderDraft { ownerId: string; facilityId: string; externalOrderNo: string; quantities: Record<string, string> }

export function CreateOrderDialog({ owners, draft, onCreated, onClose }: {
  owners: readonly OwnerView[]; draft: Partial<OrderDraft>; onCreated: (order: InboundOrderView) => void; onClose: () => void;
}) {
  const [inboundOrderId] = useState(() => crypto.randomUUID());
  const [ownerId, setOwnerId] = useState(draft.ownerId ?? owners[0]!.ownerId);
  const [facilityId, setFacilityId] = useState(draft.facilityId ?? '');
  const [externalOrderNo, setExternalOrderNo] = useState(draft.externalOrderNo ?? '');
  const [expectedArrivalDate, setExpectedArrivalDate] = useState(today);
  const [note, setNote] = useState('');
  const [quantities, setQuantities] = useState<Record<string, string>>(draft.quantities ?? {});
  // 指定了商品但沒有數量時，先幫忙找到那個商品。
  const [keyword, setKeyword] = useState(() => Object.entries(draft.quantities ?? {}).find(([, quantity]) => quantity === '')?.[0] ?? '');
  const [duplicates, setDuplicates] = useState<InboundOrderView[] | null>(null);
  const { catalog, loading, error } = useCatalogState(owners.find(owner => owner.ownerId === ownerId));

  const skus = catalog.productsOf(ownerId).flatMap(product => catalog.skusOf(ownerId, product.productCode));
  const normalized = keyword.trim().toLocaleLowerCase();
  // 填過數量的一直顯示，換關鍵字找下一個商品時才不會以為前面的不見了。
  const visible = skus.filter(sku => quantities[sku.skuCode]
    || `${sku.productName} ${sku.specName} ${sku.skuCode}`.toLocaleLowerCase().includes(normalized));

  async function save() {
    const lines = skus.filter(sku => (quantities[sku.skuCode] ?? '').trim() !== '').map(sku => {
      const expectedQuantity = parseQuantity(quantities[sku.skuCode]!);
      if (!expectedQuantity) throw new Error(`「${sku.productName}・${sku.specName}」的件數請填大於 0 的整數。`);
      return { skuCode: sku.skuCode, expectedQuantity };
    });
    if (lines.length === 0) throw new Error('請至少填一個商品的件數。');
    try {
      return await createInboundOrder({
        inboundOrderId, ownerId, facilityId, externalOrderNo: externalOrderNo.trim(), expectedArrivalDate,
        note: note.trim() || null, duplicateOrderNoConfirmed: duplicates !== null, lines,
      });
    } catch (cause) {
      if (!(cause instanceof ApiError) || errorCode(cause.message) !== 'INBOUND_EXTERNAL_ORDER_NO_EXISTS') throw cause;
      const found = await listInboundOrders({ filter: 'UNFINISHED', externalOrderNo: externalOrderNo.trim(), ownerId }).catch(() => []);
      setDuplicates(found.filter(order => order.externalOrderNo === externalOrderNo.trim()));
      throw new Error(`這個貨主已經有單號 ${externalOrderNo.trim()} 的入庫單。確定要另外開一張，再按一次。`);
    }
  }

  return <SaveDialog title="建立入庫單" submitLabel={duplicates === null ? '建立入庫單' : '仍要另外建立'}
    blocked={facilityId === '' || loading} save={save} onSaved={onCreated} onClose={onClose}>
    <Field label="貨主">
      <Select aria-label="貨主" value={ownerId} onValueChange={next => {
        if (next === ownerId) return;
        setOwnerId(next); setFacilityId(''); setQuantities({}); setDuplicates(null);
      }}>
        {owners.map(owner => <SelectOption key={owner.ownerId} value={owner.ownerId}>{owner.name}（{owner.code}）</SelectOption>)}
      </Select>
    </Field>
    <Field label="送到哪個倉庫">
      <Select aria-label="送到哪個倉庫" value={facilityId} onValueChange={setFacilityId} autoSelectSingle>
        {catalog.facilitiesOf(ownerId).map(facility => <SelectOption key={facility.facilityId} value={facility.facilityId}>{facility.name}（{facility.code}）</SelectOption>)}
      </Select>
    </Field>
    <TextField label="貨主單號" value={externalOrderNo} maxLength={128}
      onChange={next => { setExternalOrderNo(next); setDuplicates(null); }} />
    <Field label="預定到倉日"><input type="date" required value={expectedArrivalDate} onChange={event => setExpectedArrivalDate(event.target.value)} /></Field>
    <TextField label="備註（可不填）" value={note} onChange={setNote} required={false} pattern=".*" maxLength={1000} wide />
    <fieldset className={styles.products}>
      <legend>商品與預告件數</legend>
      <div className={styles.rowActions}>
        <input type="search" aria-label="找商品" placeholder="輸入品名、規格或編碼" value={keyword} onChange={event => setKeyword(event.target.value)} />
        <span>找不到商品？<Link to="/products" state={{ selectedOwnerId: ownerId }}>先去新增商品</Link></span>
      </div>
      {error ? <p role="alert">商品載入失敗：{error}</p> : loading ? <p role="status">載入商品中…</p>
        : <ul className={styles.skuList}>{visible.map(sku => <li key={sku.skuCode}><label>
          <span>{sku.productName}・{sku.specName}<small>　{sku.skuCode}</small></span>
          <input className={styles.quantity} inputMode="numeric" aria-label={`${sku.productName}・${sku.specName} 預告件數`}
            value={quantities[sku.skuCode] ?? ''} onChange={event => setQuantities({ ...quantities, [sku.skuCode]: event.target.value })} />
        </label></li>)}</ul>}
      {!loading && !error && visible.length === 0 ? <p className={styles.muted}>沒有符合的商品。</p> : null}
    </fieldset>
    {duplicates?.length ? <ul className={styles.review}>{duplicates.map(order => <li key={order.inboundOrderId}>
      {order.externalOrderNo}　預定 {order.expectedArrivalDate}　{inboundOrderStatusLabel(order.status)}
    </li>)}</ul> : null}
  </SaveDialog>;
}
