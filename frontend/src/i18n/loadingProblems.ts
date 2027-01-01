import type { LoadingProblem } from '../api/outbound';

/** 不能上車或交接的原因，說清楚差在哪裡。 */
export function loadingProblemMessage(problem: LoadingProblem): string {
  switch (problem.type) {
    case 'CANCELLED':
      return '訂單已經取消，箱子要拿走。';
    case 'NOT_PACKED':
      return '還沒包裝完成。';
    case 'QUANTITY_MISMATCH':
      return `${problem.skuCode}：揀到 ${problem.expected} 件，箱子裡 ${problem.actual} 件，數量不一樣。`;
    case 'EXPIRED':
      return `${problem.skuCode}：效期 ${problem.expiryDate}，已經過期。`;
    case 'SHORT_DATED':
      return `${problem.skuCode}：效期 ${problem.expiryDate}，不夠新鮮，今天出貨至少要到 ${problem.requiredExpiryDate}。等貨主到「快到期」決定要不要照出。`;
    case 'TRACKING_NO_DUPLICATED':
      return `物流單號 ${problem.trackingNo} 也用在另一張出貨單。`;
    case 'CARTONS_NOT_AT_DOOR':
      return `共 ${problem.expected} 箱，只到了 ${problem.actual} 箱。整張到齊才能上車。`;
    case 'CARTONS_NOT_LOADED':
      return `共 ${problem.expected} 箱，只有 ${problem.actual} 箱在車上。`;
  }
}
