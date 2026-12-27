import { useId, useState } from 'react';
import type { FormEvent, ReactNode } from 'react';

import { addSku, createProduct, updateProduct, updateSku } from '../api/client';
import type { ProductDetails, ProductView, SkuView, TemperatureZone } from '../api/types';
import { useAsyncAction } from '../hooks/useAsyncAction';
import { productErrorLabel, temperatureZoneLabel } from '../i18n/labels';
import { FormDialog } from './FormDialog';
import styles from './ProductDialogs.module.css';
import { Select, SelectOption } from './Select';

const TEMPERATURE_ZONES: readonly TemperatureZone[] = ['AMBIENT', 'CHILLED', 'FROZEN'];
const CODE_PATTERN = '[A-Za-z0-9][A-Za-z0-9._\\-]{0,63}';
const CODE_HINT = '英文字母、數字與 . _ -，建立後不能改';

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
interface ProductFields { name: string; temperatureZone: TemperatureZone | ''; hasExpiryDate: boolean | null }
interface SkuFields { skuCode: string; specName: string; weightGram: string }

const EMPTY_SKU: SkuFields = { skuCode: '', specName: '', weightGram: '' };

function CreateProductDialog({ ownerId, onSaved, onClose }: DialogProps) {
  const [productCode, setProductCode] = useState('');
  const [fields, setFields] = useState<ProductFields>({ name: '', temperatureZone: '', hasExpiryDate: null });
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
  const [fields, setFields] = useState<ProductFields>(product);
  const [reason, setReason] = useState('');
  const details = productDetails(fields);

  return <SaveDialog title={`修改商品 ${product.productCode}`} blocked={details === null} onSaved={onSaved} onClose={onClose}
    save={() => updateProduct(ownerId, product.productCode, { ...details!, reason: reason.trim() })}>
    <ProductFieldInputs fields={fields} onChange={setFields} />
    <TextField label="修改原因" value={reason} onChange={setReason} maxLength={512} wide />
  </SaveDialog>;
}

function SkuDialog({ ownerId, product, sku, onSaved, onClose }: DialogProps & { product: ProductView; sku?: SkuView }) {
  const [fields, setFields] = useState<SkuFields>(
    sku ? { skuCode: sku.skuCode, specName: sku.specName, weightGram: String(sku.weightGram) } : EMPTY_SKU);
  const [reason, setReason] = useState('');

  return <SaveDialog title={sku ? `修改規格 ${sku.skuCode}` : `新增「${product.name}」的規格`} onSaved={onSaved} onClose={onClose}
    save={() => (sku
      ? updateSku(ownerId, product.productCode, sku.skuCode, { ...skuDetails(fields), reason: reason.trim() })
      : addSku(ownerId, product.productCode, { skuCode: fields.skuCode.trim(), ...skuDetails(fields) }))}>
    <SkuFieldInputs fields={fields} onChange={setFields} codeFixed={sku !== undefined} />
    {sku ? <TextField label="修改原因" value={reason} onChange={setReason} maxLength={512} wide /> : null}
  </SaveDialog>;
}

function SaveDialog({ title, blocked = false, save, onSaved, onClose, children }: {
  title: string; blocked?: boolean; save: () => Promise<unknown>; onSaved: () => void; onClose: () => void; children: ReactNode;
}) {
  const formId = useId();
  // 包一層物件：成功時一定不是 null，才能和失敗區分。
  const { state, run } = useAsyncAction(async (action: () => Promise<unknown>) => ({ saved: await action() }));

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (state.status !== 'pending' && !blocked && await run(save)) onSaved();
  }

  return <FormDialog title={title} open pending={state.status === 'pending'} blocked={blocked} formId={formId} onClose={onClose}>
    <form id={formId} className={styles.form} onSubmit={event => void submit(event)}>
      {children}
      {state.status === 'failure' ? <p role="alert" className={styles.error}>{productErrorLabel(state.message)}</p> : null}
    </form>
  </FormDialog>;
}

function ProductFieldInputs({ fields, onChange }: { fields: ProductFields; onChange: (fields: ProductFields) => void }) {
  return <>
    <TextField label="品名" value={fields.name} onChange={name => onChange({ ...fields, name })} />
    <div className={styles.field}>
      <span>溫層</span>
      <Select aria-label="溫層" value={fields.temperatureZone}
        onValueChange={value => onChange({ ...fields, temperatureZone: value as TemperatureZone })}>
        {TEMPERATURE_ZONES.map(zone => <SelectOption key={zone} value={zone}>{temperatureZoneLabel(zone)}</SelectOption>)}
      </Select>
    </div>
    <div className={styles.field}>
      <span>是否有效期</span>
      <Select aria-label="是否有效期" value={fields.hasExpiryDate === null ? '' : String(fields.hasExpiryDate)}
        onValueChange={value => onChange({ ...fields, hasExpiryDate: value === 'true' })}>
        <SelectOption value="true">有，上架時要填日期</SelectOption>
        <SelectOption value="false">沒有，不用填日期</SelectOption>
      </Select>
      <small>商品上架過之後不能再改</small>
    </div>
  </>;
}

function SkuFieldInputs({ fields, onChange, codeFixed = false }: {
  fields: SkuFields; onChange: (fields: SkuFields) => void; codeFixed?: boolean;
}) {
  return <>
    {codeFixed ? null : <TextField label="規格編碼" value={fields.skuCode} pattern={CODE_PATTERN} hint={CODE_HINT}
      onChange={skuCode => onChange({ ...fields, skuCode })} />}
    <TextField label="規格名稱" value={fields.specName} onChange={specName => onChange({ ...fields, specName })} />
    <label className={styles.field}>
      <span>重量（公克）</span>
      <input type="number" required min={1} max={2147483647} step={1} value={fields.weightGram}
        onChange={event => onChange({ ...fields, weightGram: event.target.value })} />
    </label>
  </>;
}

function TextField({ label, value, onChange, pattern = '.*\\S.*', maxLength = 255, hint, wide = false }: {
  label: string; value: string; onChange: (value: string) => void;
  pattern?: string; maxLength?: number; hint?: string; wide?: boolean;
}) {
  return <label className={wide ? `${styles.field} ${styles.wide}` : styles.field}>
    <span>{label}</span>
    <input required pattern={pattern} maxLength={maxLength} title={hint} value={value}
      onChange={event => onChange(event.target.value)} />
    {hint ? <small>{hint}</small> : null}
  </label>;
}

/** 溫層與是否有效期還沒選時為 `null`；不替使用者預選，因為上架後就不能改。 */
function productDetails({ name, temperatureZone, hasExpiryDate }: ProductFields): ProductDetails | null {
  return temperatureZone === '' || hasExpiryDate === null ? null : { name: name.trim(), temperatureZone, hasExpiryDate };
}

function skuDetails({ specName, weightGram }: SkuFields) {
  return { specName: specName.trim(), weightGram: Number(weightGram) };
}
