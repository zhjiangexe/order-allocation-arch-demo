import { useCallback, useEffect, useRef, useState } from 'react';

import { useOwnerSession } from '../owner/OwnerSession';
import { Catalog, type CatalogEntry } from '../api/catalog';
import type { OwnerView } from '../api/types';
import {
  listFacilities,
  listOwners,
  listProducts,
  listSkus,
  listStockLocations,
} from '../api/client';

/**
 * 載入一個貨主（沒有指定時是頁首選的貨主）的倉別、儲位、商品與 SKU；貨主清單由頁首 session 共用。
 * 同一層查詢並行，切換貨主或離頁後不採用舊回應。
 * 元件獨立使用、沒有 session 時，仍可載入完整 Catalog。
 */
export function useCatalogState(owner?: OwnerView) {
  const session = useOwnerSession();
  const selectedOwner = owner ?? session?.owner;
  const [catalog, setCatalog] = useState(() => new Catalog([]));
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [version, setVersion] = useState(0);
  const loadedOwner = useRef(selectedOwner);
  const reload = useCallback(() => setVersion(current => current + 1), []);

  useEffect(() => {
    let cancelled = false;
    setLoading(true);
    setError(null);
    // 換貨主時清空；同一個貨主重新載入時保留原本的內容，畫面不閃動。
    if (loadedOwner.current !== selectedOwner) setCatalog(new Catalog([]));
    loadedOwner.current = selectedOwner;

    async function load() {
      const owners = selectedOwner ? [selectedOwner] : await listOwners();
      const entries: CatalogEntry[] = await Promise.all(
        owners.map(async (owner) => {
          const [facilities, products] = await Promise.all([
            listFacilities(owner.ownerId),
            listProducts(owner.ownerId),
          ]);
          const locations = (await Promise.all(
            facilities.map((facility) => listStockLocations(facility.facilityId)),
          )).flat();
          const perProduct = await Promise.all(
            products.map(async (product) => {
              const skus = await listSkus(owner.ownerId, product.productCode);
              return skus.map((sku) => ({ ...sku, productName: product.name, hasExpiryDate: product.hasExpiryDate }));
            }),
          );
          return { owner, facilities, locations, products, skus: perProduct.flat() };
        }),
      );

      if (!cancelled) {
        setCatalog(new Catalog(entries));
      }
    }

    void load().catch((cause: unknown) => {
      if (!cancelled) setError(cause instanceof Error ? cause.message : String(cause));
    }).finally(() => {
      if (!cancelled) setLoading(false);
    });
    return () => {
      cancelled = true;
    };
  }, [selectedOwner, version]);

  return { catalog, loading, error, reload };
}

export function useCatalog(): Catalog {
  return useCatalogState().catalog;
}
