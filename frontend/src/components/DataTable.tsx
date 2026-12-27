import type { ReactNode } from 'react';

import styles from './DataTable.module.css';

/** 窄螢幕時每一列改成直向排列，並在每格前面顯示欄名。 */
export function DataTable({ headers, rows, empty = '沒有資料', label }: {
  headers: readonly string[]; rows: ReadonlyArray<{ key: string; cells: readonly ReactNode[] }>; empty?: string; label?: string;
}) {
  if (rows.length === 0) return <p className={styles.empty}>{empty}</p>;
  return <div className={styles.scroll}>
    <table className={styles.table} aria-label={label}>
      <thead><tr>{headers.map(header => <th key={header} scope="col">{header}</th>)}</tr></thead>
      <tbody>{rows.map(row => <tr key={row.key}>
        {row.cells.map((cell, index) => <td key={headers[index]} data-label={headers[index]}>{cell}</td>)}
      </tr>)}</tbody>
    </table>
  </div>;
}
