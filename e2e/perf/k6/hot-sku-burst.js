// Demo-01 的真實壓測版本：VUS 個虛擬使用者各下一張同一個熱門 SKU 的訂單，輪詢
// GET /orders/{id} 直到配到貨，延遲用持久化的 receivedAt -> allocatedAt 時間戳計算
// （比輪詢 wall time 精準）。沒配到貨的訂單沒有決策時間，只計張數，不算延遲。
//
// 前置：HOT_SKU 要先用 `run.sh seed` 種好——它會一併建立壓測貨主的主檔與倉庫指派。
// order_lines 有 FK 指向 skus，orders 另有複合 FK 指向 owner_facilities，兩邊缺一都下不了單。庫存要用寬視窗（例如 500）
// 不要太窄，太窄大部分訂單會直接缺貨等待、撞不出自然衝突。
//
// 這個 script 只回報 k6 端到端量得到的吞吐量與延遲；衝突率／重試率、DLT 壓測方式
// 見 ../README.md。
//
// 執行方式：
//   k6 run e2e/perf/k6/hot-sku-burst.js
//   k6 run -e VUS=1000 -e HOT_SKU=HOT-SKU -e BASE_URL=http://localhost:28290 e2e/perf/k6/hot-sku-burst.js

import http from 'k6/http';
import { check, sleep } from 'k6';
import { Trend, Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:28290';
const HOT_SKU = __ENV.HOT_SKU || 'HOT-SKU';
const VUS = parseInt(__ENV.VUS || '1000', 10);
const POLL_INTERVAL_MS = parseInt(__ENV.POLL_INTERVAL_MS || '100', 10);
const POLL_TIMEOUT_MS = parseInt(__ENV.POLL_TIMEOUT_MS || '60000', 10);
// 確認「貨已配完、這張單在等補貨」要多查兩支 API，間隔拉長，避免干擾正在量的配貨
const WAITING_CHECK_INTERVAL_MS = 2000;
// 要跟種庫存時實際下的數量一致（見 ../README.md），不然下面兩條張數的 threshold 會誤判
const EXPECTED_STOCK = parseInt(__ENV.EXPECTED_STOCK || '500', 10);
// 每張單只訂 1 件
const EXPECTED_ALLOCATED = Math.min(EXPECTED_STOCK, VUS);
const EXPECTED_WAITING = VUS - EXPECTED_ALLOCATED;
// 貨主以**代碼**指定、ownerId 在 setup 反查，這樣 UUID 只存在於 run.sh 一處
const OWNER_CODE = __ENV.OWNER_CODE || 'PERF-OWNER';
const FACILITY_CODE = __ENV.FACILITY_CODE || 'WH-PERF';

export const options = {
  scenarios: {
    hot_sku_burst: {
      // 每個 VU 只下一張訂單，VUS 條 VU 幾乎同時起跑，才是「1,000 張訂單搶同一批庫存」
      executor: 'per-vu-iterations',
      vus: VUS,
      iterations: 1,
      maxDuration: '2m',
    },
  },
  thresholds: {
    checks: ['rate==1.0'], // 每一次下單 HTTP 呼叫都要成功
    // 用「剛好等於」而不是上限：多一張是超賣，少一張是漏配，一張都沒下成功也不會誤判通過
    order_allocated_total: [`count==${EXPECTED_ALLOCATED}`],
    order_waiting_total: [`count==${EXPECTED_WAITING}`],
    // 這兩條只適用乾淨跑法：DLT 壓測（見 ../README.md）本來就會刻意撐爆退避、
    // 讓部分訂單卡在 PENDING 逾時，跑那個情境時這兩條會、也應該失敗
    order_decision_timeout_total: ['count==0'],
    order_decision_latency_ms: ['p(99)<10000'],
  },
};

// 承諾到貨日沒有 CHECK 約束，但填一個過去的日期會讓 DB 裡的壓測資料看起來像壞資料
const PROMISED_DELIVERY_DATE = new Date(Date.now() + 7 * 24 * 3600 * 1000)
  .toISOString()
  .slice(0, 10);
const DISPATCH_BY = new Date(Date.now() + 24 * 3600 * 1000).toISOString();

const decisionLatencyMs = new Trend('order_decision_latency_ms', true);
const allocatedTotal = new Counter('order_allocated_total');
const waitingTotal = new Counter('order_waiting_total');
const decisionTimeoutTotal = new Counter('order_decision_timeout_total');

// 反查壓測貨主，順便產生一個本次執行專用的識別碼。
//
// 訂單有 UNIQUE (owner_id, external_order_no)，而 __VU 每次執行都從 1 開始——單號若只用
// VU 編號，第二次跑就會整批撞唯一鍵，看起來像下單失敗，其實是資料殘留。
export function setup() {
  // dev profile 的示範帳號。
  const loginRes = http.post(`${BASE_URL}/auth/login`,
    JSON.stringify({ username: 'warehouse', password: 'archone-demo' }),
    { headers: { 'Content-Type': 'application/json' } });
  if (loginRes.status !== 200) {
    throw new Error(`登入失敗（HTTP ${loginRes.status}）——app 是用 dev profile 啟動的嗎？`);
  }
  const authorization = `Bearer ${JSON.parse(loginRes.body).accessToken}`;
  const res = http.get(`${BASE_URL}/owners`, { headers: { Authorization: authorization } });
  if (res.status !== 200) {
    throw new Error(`查不到貨主清單（HTTP ${res.status}）——app 起來了嗎？`);
  }
  const owner = JSON.parse(res.body).find((o) => o.code === OWNER_CODE);
  if (owner === undefined) {
    throw new Error(`找不到貨主 ${OWNER_CODE}——先跑 ./e2e/perf/run.sh seed ${HOT_SKU} <數量>`);
  }

  // 倉庫同樣以代碼反查，而且要走「該貨主已指派的倉」這支端點——訂單有複合外鍵
  // (owner_id, facility_id)，指定一個該貨主沒掛的倉會被資料庫擋下。
  const facilitiesRes = http.get(`${BASE_URL}/owners/${owner.ownerId}/facilities`,
    { headers: { Authorization: authorization } });
  if (facilitiesRes.status !== 200) {
    throw new Error(`查不到設施清單（HTTP ${facilitiesRes.status}）`);
  }
  const facility = JSON.parse(facilitiesRes.body).find((candidate) =>
    candidate.code === FACILITY_CODE);
  if (facility === undefined) {
    throw new Error(`貨主 ${OWNER_CODE} 沒有掛倉庫 ${FACILITY_CODE}——先跑 run.sh seed`);
  }

  return { authorization, ownerId: owner.ownerId, facilityId: facility.facilityId, runId: Date.now().toString(36) };
}

export default function (data) {
  const placeRes = http.post(
    `${BASE_URL}/orders`,
    JSON.stringify({
      ownerId: data.ownerId,
      facilityId: data.facilityId,
      // 壓測量的是配貨，不需要物流商主檔。
      deliveryMethod: 'OWN_FLEET',
      externalOrderNo: `PERF-${data.runId}-${__VU}`,
      shipToZone: '100',
      shipToAddress: '台北市中正區重慶南路一段 122 號',
      promisedDeliveryDate: PROMISED_DELIVERY_DATE,
      dispatchBy: DISPATCH_BY,
      releasePriority: 50,
      lines: [{ skuCode: HOT_SKU, quantity: 1 }],
    }),
    { headers: { 'Content-Type': 'application/json', Authorization: data.authorization } },
  );
  const placed = check(placeRes, { 'order placed (200)': (r) => r.status === 200 });
  if (!placed) {
    return;
  }
  // 回傳的是完整訂單表示（跟 GET /orders/{id} 同型別），不是裸的 UUID 字串
  const orderId = JSON.parse(placeRes.body).orderId;

  const decision = pollUntilDecided(orderId, data);
  if (decision === null) {
    // 逾時：可能單純還沒決策完，也可能是 DLT 壓測情境下故意留在 PENDING 的訂單，
    // 這裡無法分辨，要另外查 DB／DLT topic。
    decisionTimeoutTotal.add(1);
    return;
  }
  if (decision.waiting) {
    waitingTotal.add(1);
    return;
  }

  // 用持久化時間戳算延遲，不是輪詢發現的時間點，避免被 POLL_INTERVAL_MS 的粒度污染。
  //
  // **起點是 receivedAt（我們收到這張單的時刻），不是 placedAt。** 後者現在是「上游說客戶
  // 下單的時刻」，壓測不送它，所以它是 null——Date.parse(null) 得到 NaN，延遲全部變成 NaN，
  // k6 會丟警告然後把門檻當成「零個樣本」通過。那是最糟的綠燈：數字看起來完美（p99=0s），
  // 實際上什麼都沒量到。
  decisionLatencyMs.add(Date.parse(decision.order.allocatedAt) - Date.parse(decision.order.receivedAt));
  allocatedTotal.add(1);
}

// 配到貨就回傳訂單。看 allocatedAt 而不是 status：模擬出貨很快，輪詢到時可能已經是 FULFILLED。
function pollUntilDecided(orderId, data) {
  const params = { headers: { Authorization: data.authorization } };
  const deadline = Date.now() + POLL_TIMEOUT_MS;
  let nextWaitingCheck = Date.now() + WAITING_CHECK_INTERVAL_MS;
  while (Date.now() < deadline) {
    const orderRes = http.get(`${BASE_URL}/orders/${orderId}`, params);
    if (orderRes.status === 200) {
      const order = JSON.parse(orderRes.body);
      if (order.allocatedAt) {
        return { order };
      }
    }
    if (Date.now() >= nextWaitingCheck) {
      if (isWaitingForStock(orderId, data, params)) {
        return { waiting: true };
      }
      nextWaitingCheck = Date.now() + WAITING_CHECK_INTERVAL_MS;
    }
    sleep(POLL_INTERVAL_MS / 1000);
  }
  return null;
}

// 訂單缺貨時仍是 PENDING，和「還沒處理」分不出來，所以要看庫存作業。CONFIRMED 也可能只是還在排隊，
// 必須同時確認已經沒有貨能答應，才算真的在等補貨。先查貨、再查作業：順序相反時，中間剛配到貨會誤判。
function isWaitingForStock(orderId, data, params) {
  const stockRes = http.get(
    `${BASE_URL}/committable-stock?ownerId=${data.ownerId}&facilityId=${data.facilityId}`, params);
  if (stockRes.status !== 200) {
    return false;
  }
  const stock = JSON.parse(stockRes.body).find((s) => s.sku === HOT_SKU);
  if (stock !== undefined && stock.committableQuantity > 0) {
    return false;
  }
  const fulfillmentRes = http.get(`${BASE_URL}/demo/orders/${orderId}/fulfillment`, params);
  if (fulfillmentRes.status !== 200) {
    return false;
  }
  const stockOperation = JSON.parse(fulfillmentRes.body).stockOperation;
  return stockOperation !== null && stockOperation.operation.state === 'CONFIRMED';
}
