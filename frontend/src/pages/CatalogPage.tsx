import { useOwnerSession } from '../owner/OwnerSession';
import { useMemo, useState } from 'react';

import type { Catalog, CatalogSku } from '../api/catalog';
import type { ProductView } from '../api/types';
import { usePermissions } from '../auth/AuthGate';
import { ProductDialog, type ProductDialogTarget } from '../components/ProductDialogs';
import { ProductRecords } from '../components/ProductRecords';
import { useCatalogState } from '../hooks/useCatalog';
import { expiryDateLabel, temperatureZoneLabel } from '../i18n/labels';
import styles from './CatalogPage.module.css';

interface VisibleProduct {
  product: ProductView;
  skus: readonly CatalogSku[];
}

/** 查看貨主、倉庫與商品；倉庫人員與貨主人員可以新增與修改商品，每次都留下紀錄。 */
export function CatalogPage() {
  const selectedOwnerId = useOwnerSession()?.owner?.ownerId;
  const { catalog, error, reload } = useCatalogState();
  const { maintainProducts } = usePermissions();
  const [target, setTarget] = useState<ProductDialogTarget | null>(null);
  const [recordsOf, setRecordsOf] = useState<string | null>(null);
  const [savedCount, setSavedCount] = useState(0);
  const [keyword, setKeyword] = useState('');

  const owners = catalog.owners;
  const ownerId = selectedOwnerId ?? owners[0]?.ownerId ?? '';
  const owner = owners.find((candidate) => candidate.ownerId === ownerId);
  const facilities = catalog.facilitiesOf(ownerId);
  const visibleProducts = useMemo(
    () => filterProducts(catalog.productsOf(ownerId), catalog, ownerId, keyword),
    [catalog, ownerId, keyword],
  );

  function saved() {
    setTarget(null);
    setSavedCount((count) => count + 1);
    reload();
  }

  return (
    <div className={styles.page}>
      <header className={styles.intro}>
        <div>
          <p className={styles.eyebrow}>基本資料</p>
          <h2 className={styles.title}>商品與倉庫</h2>
          <p className={styles.description}>
            商品要先建立，才能開入庫單。新增與修改都會留下紀錄。
          </p>
        </div>
        {maintainProducts && owner !== undefined ? (
          <button type="button" onClick={() => setTarget({ kind: 'create-product' })}>新增商品</button>
        ) : null}
      </header>

      <section className={styles.filters} aria-label="主檔篩選">
        <label>
          篩選商品 / SKU
          <input
            type="search"
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
            placeholder="輸入名稱、代碼或規格"
          />
        </label>
      </section>

      {error ? <p role="alert">資料載入失敗：{error}</p> : null}
      {target !== null ? (
        <ProductDialog target={target} ownerId={ownerId} onSaved={saved} onClose={() => setTarget(null)} />
      ) : null}

      {owner === undefined ? (
        <p className={styles.empty}>主檔載入中，或目前沒有任何貨主。</p>
      ) : (
        <>
          <section className={styles.ownerCard} aria-labelledby="selected-owner">
            <div>
              <p className={styles.eyebrow}>目前貨主</p>
              <h3 id="selected-owner" className={styles.ownerName}>{owner.name}</h3>
            </div>
            <Definition label="代碼" value={owner.code} />
            <Definition label="貨主識別碼" value={owner.ownerId} mono />
            <Definition label="可出貨倉" value={`${facilities.length} 座`} />
            <Definition label="商品" value={`${catalog.productsOf(ownerId).length} 款`} />
          </section>

          <div className={styles.columns}>
            <section className={styles.panel} aria-labelledby="facilities-heading">
              <div className={styles.panelHeading}>
                <div>
                  <p className={styles.eyebrow}>履約設施</p>
                  <h3 id="facilities-heading">可出貨倉庫</h3>
                </div>
                <span>{facilities.length}</span>
              </div>
              {facilities.length === 0 ? (
                <p className={styles.empty}>此貨主尚未指派出貨倉。</p>
              ) : (
                <div className={styles.facilityList}>
                  {facilities.map((facility) => (
                    <article key={facility.facilityId} className={styles.facilityCard}>
                      <div className={styles.cardTitle}>
                        <strong>{facility.name}</strong>
                        <code>{facility.code}</code>
                      </div>
                      <p className={styles.identifier}>{facility.facilityId}</p>
                      <ul className={styles.locationList}>
                        {catalog.locationsOf(facility.facilityId).map((location) => (
                          <li key={location.locationId}>
                            <span>{location.name}</span>
                            <code>{location.code}</code>
                            <small>{location.locationId}</small>
                          </li>
                        ))}
                      </ul>
                    </article>
                  ))}
                </div>
              )}
            </section>

            <section className={styles.panel} aria-labelledby="products-heading">
              <div className={styles.panelHeading}>
                <div>
                  <p className={styles.eyebrow}>商品主檔</p>
                  <h3 id="products-heading">商品與 SKU</h3>
                </div>
                <span>{visibleProducts.length}</span>
              </div>
              {visibleProducts.length === 0 ? (
                <p className={styles.empty}>沒有符合篩選條件的商品或 SKU。</p>
              ) : (
                <div className={styles.productList}>
                  {visibleProducts.map(({ product, skus }) => (
                    <article key={product.productId} className={styles.productCard}>
                      <div className={styles.productHeader}>
                        <div>
                          <strong>{product.name}</strong>
                          <code>{product.productCode}</code>
                        </div>
                        <div className={styles.tags}>
                          <span className={styles.tag}>{temperatureLabel(product.temperatureZone)}</span>
                          <span className={styles.tag}>{expiryDateLabel(product.hasExpiryDate)}</span>
                        </div>
                      </div>
                      <p className={styles.identifier}>{product.productId}</p>
                      <table>
                        <thead>
                          <tr>
                            <th>SKU</th>
                            <th>規格</th>
                            <th>重量</th>
                            <th>SKU 識別碼</th>
                            {maintainProducts ? <th>操作</th> : null}
                          </tr>
                        </thead>
                        <tbody>
                          {skus.map((sku) => (
                            <tr key={sku.skuId}>
                              <td><code>{sku.skuCode}</code></td>
                              <td>{sku.specName}</td>
                              <td>{sku.weightGram.toLocaleString()} g</td>
                              <td className={styles.identifier}>{sku.skuId}</td>
                              {maintainProducts ? (
                                <td>
                                  <button type="button" aria-label={`修改規格 ${sku.skuCode}`}
                                    onClick={() => setTarget({ kind: 'edit-sku', product, sku })}>修改</button>
                                </td>
                              ) : null}
                            </tr>
                          ))}
                        </tbody>
                      </table>
                      <div className={styles.actions}>
                        {maintainProducts ? (
                          <>
                            <button type="button" aria-label={`修改商品 ${product.productCode}`}
                              onClick={() => setTarget({ kind: 'edit-product', product })}>修改商品</button>
                            <button type="button" aria-label={`新增 ${product.productCode} 的規格`}
                              onClick={() => setTarget({ kind: 'add-sku', product })}>新增規格</button>
                          </>
                        ) : null}
                        <button type="button" aria-label={`${product.productCode} 的異動紀錄`}
                          aria-expanded={recordsOf === product.productId}
                          onClick={() => setRecordsOf(recordsOf === product.productId ? null : product.productId)}>
                          異動紀錄
                        </button>
                      </div>
                      {recordsOf === product.productId ? (
                        <ProductRecords ownerId={ownerId} productCode={product.productCode} version={savedCount} />
                      ) : null}
                    </article>
                  ))}
                </div>
              )}
            </section>
          </div>
        </>
      )}
    </div>
  );
}

function Definition({ label, value, mono = false }: { label: string; value: string; mono?: boolean }) {
  return (
    <dl className={styles.definition}>
      <dt>{label}</dt>
      <dd className={mono ? styles.identifier : undefined}>{value}</dd>
    </dl>
  );
}

function filterProducts(
  products: readonly ProductView[],
  catalog: Catalog,
  ownerId: string,
  keyword: string,
): VisibleProduct[] {
  const normalized = keyword.trim().toLocaleLowerCase('zh-TW');
  return products.flatMap((product) => {
    const skus = catalog.skusOf(ownerId, product.productCode);
    if (normalized === '') {
      return [{ product, skus }];
    }
    const productMatches = includesKeyword(
      [product.name, product.productCode, product.temperatureZone],
      normalized,
    );
    const matchingSkus = skus.filter((sku) =>
      includesKeyword([sku.skuCode, sku.specName, String(sku.weightGram)], normalized),
    );
    if (!productMatches && matchingSkus.length === 0) {
      return [];
    }
    return [{ product, skus: productMatches ? skus : matchingSkus }];
  });
}

function includesKeyword(values: readonly string[], keyword: string) {
  return values.some((value) => value.toLocaleLowerCase('zh-TW').includes(keyword));
}

function temperatureLabel(zone: ProductView['temperatureZone']) {
  return temperatureZoneLabel(zone);
}
