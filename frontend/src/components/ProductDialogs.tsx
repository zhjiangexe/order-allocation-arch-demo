import { useState } from 'react';

import { addSku, createProduct, updateProduct, updateSku } from '../api/client';
import type { ProductDetails, ProductView, SkuView, TemperatureZone } from '../api/types';
import { temperatureZoneLabel } from '../i18n/labels';
import { Field, ReasonField, TextField } from './Field';
import styles from './ProductDialogs.module.css';
import { SaveDialog } from './SaveDialog';
import { Select, SelectOption } from './Select';

const TEMPERATURE_ZONES: readonly TemperatureZone[] = ['AMBIENT', 'CHILLED', 'FROZEN'];
const CODE_PATTERN = '[A-Za-z0-9][A-Za-z0-9._\\-]{0,63}';
const CODE_HINT = '英文字母、數字與 . _ -，建立後不能改';
const BARCODE_PATTERN = '[!-~]([ -~]{0,62}[!-~])?';
const BARCODE_HINT = '可不填；沒有條碼時，現場改掃規格編碼';

export type ProductDialogTarget =
  | { kind: 'create-product' }
  | { kind: 'edit-product'; product: ProductView }
  | { kind: 'add-sku'; product: ProductView }
  | { kind: 'edit-sku'; product: ProductView; sku: SkuView };

/** 新增或修改商品與規格；修改必須填原因，因為每次修改都會留下紀錄。 */
export function ProductDialog({ target, ownerId, onSaved, onClose }: {
  target: ProductDialogTarget; ownerId: string; onSaved: () => void; onClose: () => void;
}) {
  const props = { ownerId, onSaved, onClose };
  switch (target.kind) {
    case 'create-product': return <CreateProductDialog {...props} />;
    case 'edit-product': return <EditProductDialog {...props} product={target.product} />;
    case 'add-sku': return <SkuDialog {...props} product={target.product} />;
    case 'edit-sku': return <SkuDialog {...props} product={target.product} sku={target.sku} />;
  }
}

interface DialogProps { ownerId: string; onSaved: () => void; onClose: () => void }
interface ProductFields { name: string; temperatureZone: TemperatureZone | ''; hasExpiryDate: boolean | null; recountDifferenceLimit: string; minRemainingDays: string }
interface SkuFields { skuCode: string; specName: string; weightGram: string; barcode: string }

const EMPTY_SKU: SkuFields = { skuCode: '', specName: '', weightGram: '', barcode: '' };

function CreateProductDialog({ ownerId, onSaved, onClose }: DialogProps) {
  const [productCode, setProductCode] = useState('');
  const [fields, setFields] = useState<ProductFields>({ name: '', temperatureZone: '', hasExpiryDate: null, recountDifferenceLimit: '', minRemainingDays: '0' });
  const [skus, setSkus] = useState<SkuFields[]>([EMPTY_SKU]);
  const details = productDetails(fields);

  return <SaveDialog title="新增商品" blocked={details === null} onSaved={onSaved} onClose={onClose}
    save={() => createProduct(ownerId, {
      productCode: productCode.trim(), ...details!, skus: skus.map(sku => ({ skuCode: sku.skuCode.trim(), ...skuDetails(sku) })),
    })}>
    <TextField label="商品編碼" value={productCode} onChange={setProductCode} pattern={CODE_PATTERN} hint={CODE_HINT} />
    <ProductFieldInputs fields={fields} onChange={setFields} />
    <fieldset className={styles.skus}>
      <legend>規格（至少一個）</legend>
      {skus.map((sku, index) => <div key={index} className={styles.sku}>
        <SkuFieldInputs fields={sku} onChange={next => setSkus(skus.map((existing, i) => (i === index ? next : existing)))} />
        {skus.length > 1 ? <button type="button" aria-label={`移除第 ${index + 1} 個規格`}
          onClick={() => setSkus(skus.filter((_, i) => i !== index))}>移除</button> : null}
      </div>)}
      <button type="button" onClick={() => setSkus([...skus, EMPTY_SKU])}>再加一個規格</button>
    </fieldset>
  </SaveDialog>;
}

function EditProductDialog({ ownerId, product, onSaved, onClose }: DialogProps & { product: ProductView }) {
  const [fields, setFields] = useState<ProductFields>({ ...product, recountDifferenceLimit: String(product.recountDifferenceLimit ?? ''), minRemainingDays: String(product.minRemainingDays) });
  const [reason, setReason] = useState('');
  const details = productDetails(fields);

  return <SaveDialog title={`修改商品 ${product.productCode}`} blocked={details === null} onSaved={onSaved} onClose={onClose}
    save={() => updateProduct(ownerId, product.productCode, { ...details!, reason: reason.trim() })}>
    <ProductFieldInputs fields={fields} onChange={setFields} />
    <ReasonField label="修改原因" value={reason} onChange={setReason} />
  </SaveDialog>;
}

function SkuDialog({ ownerId, product, sku, onSaved, onClose }: DialogProps & { product: ProductView; sku?: SkuView }) {
  const [fields, setFields] = useState<SkuFields>(
    sku ? { skuCode: sku.skuCode, specName: sku.specName, weightGram: String(sku.weightGram), barcode: sku.barcode ?? '' } : EMPTY_SKU);
  const [reason, setReason] = useState('');

  return <SaveDialog title={sku ? `修改規格 ${sku.skuCode}` : `新增「${product.name}」的規格`} onSaved={onSaved} onClose={onClose}
    save={() => (sku
      ? updateSku(ownerId, product.productCode, sku.skuCode, { ...skuDetails(fields), reason: reason.trim() })
      : addSku(ownerId, product.productCode, { skuCode: fields.skuCode.trim(), ...skuDetails(fields) }))}>
    <SkuFieldInputs fields={fields} onChange={setFields} codeFixed={sku !== undefined} />
    {sku ? <ReasonField label="修改原因" value={reason} onChange={setReason} /> : null}
  </SaveDialog>;
}

function ProductFieldInputs({ fields, onChange }: { fields: ProductFields; onChange: (fields: ProductFields) => void }) {
  return <>
    <TextField label="品名" value={fields.name} onChange={name => onChange({ ...fields, name })} />
    <Field label="溫層">
      <Select aria-label="溫層" value={fields.temperatureZone}
        onValueChange={value => onChange({ ...fields, temperatureZone: value as TemperatureZone })}>
        {TEMPERATURE_ZONES.map(zone => <SelectOption key={zone} value={zone}>{temperatureZoneLabel(zone)}</SelectOption>)}
      </Select>
    </Field>
    <Field label="是否有效期" hint="商品上架過之後不能再改">
      <Select aria-label="是否有效期" value={fields.hasExpiryDate === null ? '' : String(fields.hasExpiryDate)}
        onValueChange={value => onChange({ ...fields, hasExpiryDate: value === 'true' })}>
        <SelectOption value="true">有，上架時要填日期</SelectOption>
        <SelectOption value="false">沒有，不用填日期</SelectOption>
      </Select>
    </Field>
    {fields.hasExpiryDate ? <Field label="出貨時至少剩幾天" hint="填 30：出貨那天還要剩 30 天才到期的貨才會配給訂單。填 0 只要沒過期。只影響之後的新訂單">
      <input type="number" required min={0} max={3650} step={1} value={fields.minRemainingDays}
        onChange={event => onChange({ ...fields, minRemainingDays: event.target.value })} />
    </Field> : null}
    <Field label="複查時可以自己確認的差額（件）" hint="可不填，用系統預設。貴重品可以填 0：差一件就要由別人確認">
      <input type="number" min={0} max={2147483647} step={1} value={fields.recountDifferenceLimit}
        onChange={event => onChange({ ...fields, recountDifferenceLimit: event.target.value })} />
    </Field>
  </>;
}

function SkuFieldInputs({ fields, onChange, codeFixed = false }: {
  fields: SkuFields; onChange: (fields: SkuFields) => void; codeFixed?: boolean;
}) {
  return <>
    {codeFixed ? null : <TextField label="規格編碼" value={fields.skuCode} pattern={CODE_PATTERN} hint={CODE_HINT}
      onChange={skuCode => onChange({ ...fields, skuCode })} />}
    <TextField label="規格名稱" value={fields.specName} onChange={specName => onChange({ ...fields, specName })} />
    <Field label="重量（公克）">
      <input type="number" required min={1} max={2147483647} step={1} value={fields.weightGram}
        onChange={event => onChange({ ...fields, weightGram: event.target.value })} />
    </Field>
    <TextField label="條碼" value={fields.barcode} required={false} pattern={BARCODE_PATTERN} maxLength={64} hint={BARCODE_HINT}
      onChange={barcode => onChange({ ...fields, barcode })} />
  </>;
}

/** 溫層與是否有效期還沒選時為 `null`；不替使用者預選，因為上架後就不能改。 */
function productDetails({ name, temperatureZone, hasExpiryDate, recountDifferenceLimit, minRemainingDays }: ProductFields): ProductDetails | null {
  return temperatureZone === '' || hasExpiryDate === null ? null
    : {
      name: name.trim(), temperatureZone, hasExpiryDate,
      recountDifferenceLimit: recountDifferenceLimit === '' ? null : Number(recountDifferenceLimit),
      minRemainingDays: hasExpiryDate ? Number(minRemainingDays) : 0,
    };
}

function skuDetails({ specName, weightGram, barcode }: SkuFields) {
  return { specName: specName.trim(), weightGram: Number(weightGram), barcode: barcode.trim() || null };
}
