import type { InboundOrderView } from '../api/types';
import styles from './Inbound.module.css';

/** 大字顯示貨主與單號，避免按到別張單。 */
export function OrderHeading({ order, ownerName }: { order: InboundOrderView; ownerName: string }) {
  return <p className={styles.big}>{ownerName}　{order.externalOrderNo}</p>;
}
