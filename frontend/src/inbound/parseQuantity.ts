/** 0 以上的整數；空白或其他文字回 `null`。 */
export function parseQuantity(value: string): number | null {
  return /^\d{1,9}$/.test(value.trim()) ? Number(value) : null;
}
