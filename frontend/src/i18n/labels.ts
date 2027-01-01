const orderStatusLabels: Record<string, string> = {
  PENDING: '待分配',
  ALLOCATED: '已分配',
  FULFILLED: '履約完成',
  CANCELLED: '已取消',
};

const operationStateLabels: Record<string, string> = {
  CONFIRMED: '已確認，待分配',
  RESERVED: '已保留，待指定儲位',
  ASSIGNED: '已指定儲位',
  DONE: '已完成',
  CANCELLED: '已取消',
};

const shipmentStatusLabels: Record<string, string> = {
  CREATED: '待放行',
  WAITING_FOR_STOCK: '等待補貨',
  RELEASED: '已放行',
  PICKING: '揀貨中',
  PICKED: '已揀貨，待包裝',
  PACKING: '包裝中',
  PACKED: '已包裝',
  STAGED: '已集貨',
  HANDED_OVER_TO_CARRIER: '已交接承運商',
  CANCELLING: '取消中',
  CANCELLED: '已取消',
};

const workflowQueryStatusLabels: Record<string, string> = {
  AVAILABLE: '可用',
  UNAVAILABLE: '暫時不可用',
  NOT_FOUND: '查無工作流程',
  NOT_APPLICABLE: '不適用',
};

const workflowPhaseLabels: Record<string, string> = {
  FINISHED: '已完成',
};

const workflowAllocationLabels: Record<string, string> = {
  COMMITTED: '已完成分配承諾',
};

const workflowCancellationLabels: Record<string, string> = {
  NONE: '無',
};

const workflowOutcomeLabels: Record<string, string> = {
  FULFILLMENT_COMPLETED: '履約完成',
};

const workflowShipmentTerminalLabels: Record<string, string> = {
  HANDED_OVER: '已交接',
};

const temperatureZoneLabels: Record<string, string> = {
  AMBIENT: '常溫',
  CHILLED: '冷藏',
  FROZEN: '冷凍',
};

const sourceTypeLabels: Record<string, string> = {
  ORDER: '訂單',
};

const operationUnitLabels: Record<string, string> = {
  PRIMARY: '主要作業單位',
};

const directionLabels: Record<string, string> = {
  OUTBOUND: '出庫',
};

function labelOf(labels: Record<string, string>, value: string | null | undefined, fallback = '未知狀態') {
  if (!value) return fallback;
  return labels[value] ?? `未知狀態（${value}）`;
}

export const orderStatusLabel = (value: string | null | undefined) => labelOf(orderStatusLabels, value);
export const operationStateLabel = (value: string | null | undefined) => labelOf(operationStateLabels, value);
export const shipmentStatusLabel = (value: string | null | undefined) => labelOf(shipmentStatusLabels, value);
export const workflowQueryStatusLabel = (value: string | null | undefined) => labelOf(workflowQueryStatusLabels, value);
export const workflowPhaseLabel = (value: string | null | undefined) => labelOf(workflowPhaseLabels, value);
export const workflowAllocationLabel = (value: string | null | undefined) => labelOf(workflowAllocationLabels, value);
export const workflowCancellationLabel = (value: string | null | undefined) => labelOf(workflowCancellationLabels, value);
export const workflowOutcomeLabel = (value: string | null | undefined) => labelOf(workflowOutcomeLabels, value, '尚無最終結果');
export const workflowShipmentTerminalLabel = (value: string | null | undefined) => labelOf(workflowShipmentTerminalLabels, value, '尚無終態');
const deliveryMethodLabels: Record<string, string> = { CARRIER: '物流商', OWN_FLEET: '自己的車', OWNER_PICKUP: '貨主自取' };
export const deliveryMethodLabel = (value: string | null | undefined) => labelOf(deliveryMethodLabels, value);
export const temperatureZoneLabel = (value: string | null | undefined) => labelOf(temperatureZoneLabels, value);
export const sourceTypeLabel = (value: string | null | undefined) => labelOf(sourceTypeLabels, value);
export const operationUnitLabel = (value: string | null | undefined) => labelOf(operationUnitLabels, value);
export const directionLabel = (value: string | null | undefined) => labelOf(directionLabels, value);

const recordedFieldLabels: Record<string, string> = {
  NAME: '品名',
  TEMPERATURE_ZONE: '溫層',
  HAS_EXPIRY_DATE: '是否有效期',
  RECOUNT_DIFFERENCE_LIMIT: '複查時可以自己確認的差額',
  MIN_REMAINING_DAYS: '出貨時至少剩幾天',
  SPEC_NAME: '規格名稱',
  WEIGHT_GRAM: '重量',
  BARCODE: '條碼',
};

const productRecordTypeLabels: Record<string, string> = {
  PRODUCT_CREATED: '新增商品',
  PRODUCT_UPDATED: '修改商品',
  SKU_ADDED: '新增規格',
  SKU_UPDATED: '修改規格',
};

export const expiryDateLabel = (hasExpiryDate: boolean) => (hasExpiryDate ? '要填效期' : '不用填效期');
export const recordedFieldLabel = (value: string) => labelOf(recordedFieldLabels, value);
export const productRecordTypeLabel = (value: string) => labelOf(productRecordTypeLabels, value);

/** `null` 代表沒有內容，例如還沒有條碼。 */
export function recordedValueLabel(field: string, value: string | null): string {
  if (value === null) return '無';
  if (field === 'TEMPERATURE_ZONE') return temperatureZoneLabel(value);
  if (field === 'HAS_EXPIRY_DATE') return value === 'true' ? '有' : '沒有';
  if (field === 'RECOUNT_DIFFERENCE_LIMIT') return `${value} 件`;
  if (field === 'MIN_REMAINING_DAYS') return `${value} 天`;
  if (field === 'WEIGHT_GRAM') return `${Number(value).toLocaleString()} g`;
  return value;
}

const inboundOrderStatusLabels: Record<string, string> = {
  AWAITING_ARRIVAL: '待到倉',
  RECEIVING: '收貨中',
  PARTIALLY_ARRIVED: '部分到倉',
  COMPLETED: '已入庫',
  CLOSED_WITHOUT_STOCK: '已結束，未入庫',
  CANCELLED: '已取消',
};

const arrivalStatusLabels: Record<string, string> = {
  AWAITING_INSPECTION: '待驗收',
  AWAITING_PUTAWAY: '待上架',
  PUTTING_AWAY: '上架中',
  STOCK_UPDATING: '入庫處理中',
  STOCKED: '已入庫',
  CLOSED_WITHOUT_STOCK: '已結束，未入庫',
  WITHDRAWN: '已撤回',
};

const putawayStatusLabels: Record<string, string> = {
  STOCK_UPDATING: '庫存更新中…',
  NEEDS_ATTENTION: '需要處理',
  STOCKED: '已入庫存',
};

const inboundRecordTypeLabels: Record<string, string> = {
  ORDER_CREATED: '建立入庫單',
  NOTE_CHANGED: '修改備註',
  ORDER_CANCELLED: '取消入庫單',
  ARRIVAL_CONFIRMED: '到倉',
  ARRIVAL_WITHDRAWN: '撤回到倉',
  INSPECTED: '完成驗收',
  REINSPECTED: '重新驗收',
  ACCEPTED_QUANTITY_ADJUSTED: '更正良品數量',
  PUTAWAY_CONFIRMED: '上架',
  PUTAWAY_CLOSED: '剩下的不上架',
  RECEIVING_CLOSED: '不再等下一車',
  RECEIVING_REOPENED: '繼續等下一車',
  STOCK_UPDATED: '庫存已增加',
  STOCK_UPDATE_OVERDUE: '標示需要處理',
  STOCK_UPDATE_RETRIED: '再試一次',
};

const receivingClosureLabels: Record<string, string> = {
  ALL_RECEIVED: '全部到齊',
  CONFIRMED_NO_MORE: '就這些了',
  CLOSED_WITH_REASON: '不會再送',
};

export const inboundOrderStatusLabel = (value: string) => labelOf(inboundOrderStatusLabels, value);
export const arrivalStatusLabel = (value: string) => labelOf(arrivalStatusLabels, value);
export const putawayStatusLabel = (value: string) => labelOf(putawayStatusLabels, value);
export const inboundRecordTypeLabel = (value: string) => labelOf(inboundRecordTypeLabels, value);
export const receivingClosureLabel = (value: string | null) => (value === null ? '還會再送' : labelOf(receivingClosureLabels, value));

const stockRecordTypeLabels: Record<string, string> = {
  RECEIVED: '入庫',
  SHIPPED: '出貨',
  RECOUNTED: '複查更正數量',
  LOCATION_CORRECTED: '更正儲位',
  EXPIRY_CORRECTED: '更正效期',
  PUT_BACK: '取消後放回別的儲位',
};

const recountCauseLabels: Record<string, string> = {
  NOT_FOUND: '揀貨時找不到',
  DAMAGED: '揀貨時發現壞了',
  UNRETURNED: '取消的訂單沒放回',
  REQUESTED: '回報數量不對',
};

export const recountCauseLabel = (value: string) => labelOf(recountCauseLabels, value);
export const stockRecordTypeLabel = (value: string) => labelOf(stockRecordTypeLabels, value);

const orderRecordLabels: Record<string, string> = {
  'ORDER/PLACED': '建立訂單',
  'ORDER/CANCELLED': '訂單已取消',
  'ORDER/CANCELLATION_REJECTED': '訂單無法取消',
  'ORDER/FULFILLED': '履約完成',
  'CANCELLATION/REQUESTED': '申請取消',
  'CANCELLATION/REJECTED': '取消申請被拒絕',
  'STOCK/RESERVED': '保留庫存',
  'STOCK/LOCATIONS_ASSIGNED': '指定儲位',
  'STOCK/LOCATIONS_UNASSIGNED': '取消指定的儲位',
  'STOCK/RESERVATION_LOST': '貨不夠，退回等待',
  'STOCK/UNRESERVED': '釋放庫存',
  'STOCK/HELD_FOR_PUTBACK': '已拿走的貨先不賣，等放回儲位',
  'STOCK/UNRETURNED': '有貨沒放回，原來的儲位列入複查',
  'STOCK/PICK_SHORTAGE': '揀貨時貨少了，那一格先停用',
  'STOCK/LOCATIONS_REASSIGNED': '缺的改從別的儲位拿',
  'STOCK/PUT_BACK': '放回儲位，可以再賣',
  'SHIPMENT/CREATED': '建立出貨單',
  'SHIPMENT/RELEASED': '放行',
  'SHIPMENT/UNRELEASED': '收回',
  'SHIPMENT/EXPEDITED': '調到最前面',
  'SHIPMENT/PICKING_STARTED': '開始揀貨',
  'SHIPMENT/PICKING_TAKEN_OVER': '接手揀貨',
  'SHIPMENT/PICK_NOT_FOUND': '揀貨時找不到貨',
  'SHIPMENT/PICK_DAMAGED': '揀貨時發現貨壞了',
  'SHIPMENT/PICKING_PAUSED': '缺貨，先停下來等補貨',
  'SHIPMENT/PICKING_RESUMED': '補到貨，接著揀',
  'SHIPMENT/PICKED': '揀貨完成',
  'SHIPMENT/PACKING_STARTED': '開始包裝',
  'SHIPMENT/PACKED': '包裝完成',
  'SHIPMENT/STAGED': '集貨完成',
  'SHIPMENT/HANDED_OVER': '交給物流商',
  'SHIPMENT/CANCELLATION_STARTED': '現場停止作業，等人找到已拿走的貨',
  'SHIPMENT/GOODS_FOUND': '找到已拿走的貨',
  'SHIPMENT/CANCELLED': '出貨單已取消',
  'SHIPMENT/GOODS_PUT_BACK': '已拿走的貨都處理好了',
  'SHIPMENT/SHORT_DATED_ACCEPTED': '貨主同意照出不夠新鮮的貨',
  'SHIPMENT/CANCELLATION_REJECTED': '出貨單無法取消',
};

const cartonStatusLabels: Record<string, string> = {
  PACKED: '已裝箱',
  REMOVED: '已移除',
  CANCELLED: '已取消',
};

const cartonRecordTypeLabels: Record<string, string> = {
  PACKED: '建箱',
  SHIPPING_DETAILS_CHANGED: '修改物流單號或重量',
  STAGED: '放到門口',
  LOADED: '上車',
  UNLOADED: '搬下車',
  REMOVED: '移除箱子',
  CANCELLED: '訂單取消，箱子作廢',
};

const loadRecordTypeLabels: Record<string, string> = {
  OPENED: '開班車',
  CHANGED: '修改班車',
  SHIPMENT_ADDED: '加入出貨單',
  SHIPMENT_REMOVED: '移出出貨單',
  LOADING_CLOSED: '停止加箱',
  HANDED_OVER: '確認交接',
  CANCELLED: '取消班車',
};

export const loadRecordTypeLabel = (value: string) => labelOf(loadRecordTypeLabels, value);
export const cartonStatusLabel = (value: string) => labelOf(cartonStatusLabels, value);
export const cartonRecordTypeLabel = (value: string) => labelOf(cartonRecordTypeLabels, value);

/** 重量存的是公克，畫面用公斤。 */
export const weightLabel = (weightGrams: number | null) => (weightGrams === null ? '未填' : `${weightGrams / 1000} 公斤`);

export const orderRecordLabel = (source: string, type: string) => labelOf(orderRecordLabels, `${source}/${type}`);

const errorLabels: Record<string, string> = {
  CATALOG_PRODUCT_CODE_EXISTS: '這個商品編碼已經有人用了，請換一個，或在原商品下新增規格。',
  CATALOG_SKU_CODE_EXISTS: '這個規格編碼已經有人用了，請換一個。',
  CATALOG_SKU_BARCODE_EXISTS: '這個條碼或編碼已經是另一個規格的條碼或編碼，現場掃到時會分不出是哪一個，請換一個。',
  CATALOG_EXPIRY_SETTING_IN_USE: '這個商品已經上架過，不能再改是否有效期。',
  CATALOG_OWNER_CODE_EXISTS: '這個貨主代碼已經有人用了，請換一個。',
  CATALOG_FACILITY_CODE_EXISTS: '這個倉庫代碼已經有人用了，請換一個。',
  CATALOG_CARRIER_CODE_EXISTS: '這個物流商代碼已經有人用了，請換一個。',
  CATALOG_CARRIER_NOT_FOUND: '找不到這家物流商，可能已經被移除。請關閉視窗後重新整理。',
  ORDER_PRODUCT_HAS_NO_EXPIRY_DATE: '這個商品沒有效期，不能指定出貨時至少剩幾天。',
  ORDER_CARRIER_NOT_AVAILABLE: '選的物流商已經停用或不存在，請重新選擇怎麼送。',
  CATALOG_FACILITY_HAS_NO_LOCATION: '勾選的倉庫還沒有儲位，請先到「倉庫與儲位」新增儲位。',
  CATALOG_FACILITY_IN_USE: '貨主在取消勾選的倉庫已經有訂單或入庫單，不能取消使用。',
  OUTBOUND_DOCK_DOOR_CODE_EXISTS: '這座倉庫已經有相同代碼的門口，請換一個。',
  OUTBOUND_DOCK_DOOR_NOT_FOUND: '找不到這個門口。請關閉視窗後重新整理。',
  INVENTORY_STOCK_LOCATION_CODE_EXISTS: '這座倉庫已經有相同代碼的儲位，請換一個。',
  INBOUND_ORDER_NOT_CANCELLABLE: '已經有車到倉，不能取消。請關閉視窗後查看最新狀態。',
  INBOUND_RECEIVING_CLOSED: '這張單已不再收貨，請另外開一張入庫單。',
  INBOUND_RECEIVING_NOT_CLOSABLE: '這張單現在不能結束，可能還有車等待驗收。請關閉視窗後查看最新狀態。',
  INBOUND_ARRIVAL_STATE_INVALID: '這一車的狀態已經改變，可能有人剛處理過。請關閉視窗後查看最新狀態。',
  INBOUND_REMAINING_DECISION_REQUIRED: '數量還沒到齊，請選擇會不會再送。請關閉視窗後重新填寫。',
  INBOUND_PUTAWAY_EXCEEDS_ACCEPTED: '上架數量超過剩下的良品，可能有人剛上架過。請關閉視窗後查看最新數量。',
  INBOUND_ACCEPTED_BELOW_PUTAWAY: '良品數量不能少於已經上架的數量。',
  INBOUND_EXPIRY_DATE_MISMATCH: '效期和商品的設定不符：有效期的商品必填，沒有效期的不能填。',
  INBOUND_REQUEST_CONFLICT: '這筆操作已經送出過，但內容不同。請關閉視窗後查看最新狀態，再重新操作。',
  INVENTORY_STOCK_RESERVED: '一部分數量已經保留給訂單，不能更正。請關閉視窗後查看最新數量。',
  INVENTORY_STOCK_CHANGED: '庫存數量剛改變，請關閉視窗或重新整理，看過最新內容再做一次。',
  INVENTORY_STOCK_RECOUNT_NOT_FOUND: '這一格已經複查完了，請重新整理。',
  INVENTORY_STOCK_RECOUNT_AWAITING_CONFIRMATION: '這一格已經數完，正在等別人確認。請到「複查」頁處理。',
  INVENTORY_STOCK_COUNT_NOT_AWAITING: '這次的結果已經有人確認或退回，請重新整理。',
  INVENTORY_STOCK_COUNT_NEEDS_ANOTHER_PERSON: '超過可以自己確認的件數，要由另一個人確認。',
  INVENTORY_STOCK_RECOUNT_STILL_ASSIGNED: '還有訂單要從這一格拿貨，剩下的不夠。請等那些單揀過，或揀貨時回報找不到，再來複查。',
  INVENTORY_STOCK_CORRECTION_CONFLICT: '這筆已經送出過，但內容不同。請關閉視窗或重新整理，看過最新數量再重新操作。',
  OUTBOUND_WAVE_NO_RELEASABLE_SHIPMENT: '勾選的出貨單都已經被別人放行或取消。請關閉視窗後查看最新清單。',
  OUTBOUND_SHIPMENT_NOT_AWAITING_PICKING: '這張單已經開始揀貨，不能再收回或調到最前面。請關閉視窗後查看最新清單。',
  OUTBOUND_PICKING_WORK_NOT_FOUND: '找不到這張揀貨工作，可能已經被收回。請重新整理。',
  OUTBOUND_PICK_TASK_NOT_FOUND: '找不到這一筆揀貨，可能已經被收回。請重新整理。',
  OUTBOUND_PICKING_NOT_STARTED: '這張單還沒有人開始揀，請先按「開始揀貨」領單。',
  OUTBOUND_PICKING_CLOSED: '這張單的揀貨已經結束，不能再操作。請重新整理。',
  OUTBOUND_PICKING_HELD_BY_ANOTHER_PICKER: '這張單現在由別人在揀。要換人請到「出貨」頁按「接手」。',
  OUTBOUND_PICKING_SCAN_REQUIRED: '請掃儲位和商品；真的掃不了，請按「無法掃描」並寫下原因。',
  OUTBOUND_PICKING_WRONG_LOCATION: '掃到的不是這一筆要去的儲位，請確認走到正確的儲位。',
  OUTBOUND_PICKING_WRONG_SKU: '掃到的不是這一筆要拿的商品，請放回去，拿正確的商品。',
  OUTBOUND_PICKING_EXPIRY_NOT_CONFIRMED: '這個儲位同一個商品有不同效期，請確認拿的是指定效期的貨。',
  OUTBOUND_PICKING_QUANTITY_MISMATCH: '數量不能超過要拿的數量，多拿的請放回去。',
  OUTBOUND_PICKING_SHORTAGE_REASON_REQUIRED: '拿到的比較少時，請選是找不到還是壞了。',
  OUTBOUND_PICKING_NOTHING_SHORT: '數量足夠，不用回報找不到或壞了。',
  OUTBOUND_PICKING_PAUSED: '這張單缺貨，正在等補貨，現在不能揀。',
  OUTBOUND_PICKING_PICKS_REMAINING: '還有別的貨可以揀，請重新整理後先揀完。',
  OUTBOUND_PICKING_HOLDING_PLACE_REQUIRED: '請填已揀的貨放在哪裡，補到貨後才找得到。',
  OUTBOUND_PICKING_STOPPED_BY_CANCELLATION: '這張訂單已經取消，請停止揀貨。已經拿的貨請到「放回」頁處理。',
  OUTBOUND_PACKING_NOT_AWAITING_PACKING: '這張出貨單還沒揀完，或已經包裝完成，不能開始包裝。請重新整理。',
  OUTBOUND_PACKING_NOT_STARTED: '這張出貨單還沒開始包裝，請先按「開始包裝」。',
  OUTBOUND_PACKING_CLOSED: '這張出貨單的包裝已經結束，不能再修改。請重新整理。',
  OUTBOUND_PACKING_STOPPED_BY_CANCELLATION: '這張訂單已經取消，請停止包裝，貨請到「放回」頁處理。',
  OUTBOUND_PACKING_SKU_NOT_PICKED: '這張出貨單沒有揀這個商品，不能裝箱。',
  OUTBOUND_PACKING_QUANTITY_EXCEEDS_PICKED: '裝箱的數量超過揀到的數量。請確認每箱數量和箱數；別人可能剛建了箱，請重新整理。',
  OUTBOUND_PACKING_TRACKING_NO_NOT_APPLICABLE: '這張出貨單不是交給物流商，不用填物流單號。',
  OUTBOUND_PACKING_TRACKING_NO_NOT_SHAREABLE: '這家物流商每一箱要有自己的物流單號，不能和別箱一樣。',
  OUTBOUND_PACKING_TRACKING_NO_USED_BY_ANOTHER_SHIPMENT: '這個物流單號已經用在另一張出貨單，請確認有沒有拿錯單號。',
  OUTBOUND_PACKING_HAS_PROBLEMS: '還有沒處理的項目，不能完成包裝。請看畫面上列出的原因。',
  OUTBOUND_PACKING_CARTON_NOT_FOUND: '找不到這個箱子，請重新整理。',
  OUTBOUND_PACKING_CARTON_NOT_PACKED: '這個箱子已經移除或取消，不能再修改。請重新整理。',
  OUTBOUND_LOAD_NOT_FOUND: '找不到這班車。請關閉視窗後重新整理。',
  OUTBOUND_LOAD_DOCK_DOOR_DISABLED: '這個門口已經停用，請選另一個。',
  OUTBOUND_LOAD_DELIVERY_MISMATCH: '選到的出貨單和這班車的送法不同，不能一起載。請重新勾選。',
  OUTBOUND_LOAD_NO_ADDABLE_SHIPMENT: '勾選的出貨單都已經排到別班車、取消或交運了。請關閉視窗後查看最新清單。',
  OUTBOUND_LOAD_SHIPMENT_NOT_ON_LOAD: '這張單已經不在這班車上。請關閉視窗後查看最新清單。',
  OUTBOUND_LOAD_LOADING_CLOSED: '這班車已經停止加箱，不能再改。請重新整理查看最新狀態。',
  OUTBOUND_LOAD_LOADING_NOT_CLOSED: '這班車還沒停止加箱，請先按「停止加箱」。',
  OUTBOUND_LOAD_FINISHED: '這班車已經交接或取消了。請重新整理查看最新狀態。',
  OUTBOUND_LOAD_RECEIVER_REQUIRED: '請填寫司機或取貨人的姓名。',
  OUTBOUND_LOADING_CARTON_NOT_FOUND: '這座倉庫沒有這個箱號，請確認掃的是箱號標籤，再掃一次。',
  OUTBOUND_LOADING_CARTON_REMOVED: '這個箱子在包裝時已經移除，標籤請丟掉。',
  OUTBOUND_LOADING_CARTON_NOT_ON_LOAD: '這一箱不是這班車的，請不要搬上車。',
  OUTBOUND_LOADING_NOTHING_LOADED: '車上一箱都沒有。不出車的話，請取消這班車。',
  OUTBOUND_LOADING_CARTONS_ON_LOAD: '車上還有箱子，不能取消班車。請先把車上的出貨單移出。',
  OUTBOUND_LOADING_MANIFEST_NOT_READY: '停止加箱之後才有交接清單。',
  OUTBOUND_STAGING_CARTON_NOT_FOUND: '這座倉庫沒有這個箱號，請確認掃的是箱號標籤，再掃一次。',
  OUTBOUND_STAGING_CARTON_REMOVED: '這個箱子在包裝時已經移除，標籤請丟掉。',
  OUTBOUND_STAGING_STOPPED_BY_CANCELLATION: '這張訂單已經取消，箱子不要送到門口，貨請到「放回」頁處理。',
  OUTBOUND_STAGING_PACKING_NOT_COMPLETED: '這張單還沒包裝完成，請先到「包裝」頁完成。',
  OUTBOUND_STAGING_ALREADY_LOADED: '這一箱已經上車了，不用再放到門口。',
  OUTBOUND_STAGING_CLOSED: '這張單已經交運了。',
  OUTBOUND_STAGING_SHIPMENT_NOT_ON_LOAD: '這張單還沒排進班車，不知道要放哪個門口。請主管到「出貨」頁把它加入班車。',
  OUTBOUND_STAGING_WRONG_DOCK_DOOR: '掃到的不是這班車的門口，班車可能剛換門。請重新掃箱號，看現在要放哪裡。',
  OUTBOUND_PICKING_PICKER_HAS_UNFINISHED_WORK: '你手上還有一張沒揀完的單，揀完才能接手別張。',
  OUTBOUND_PUTBACK_WORK_NOT_FOUND: '找不到這張單，請重新整理。',
  OUTBOUND_PUTBACK_ALREADY_FOUND: '已經有人回報找到貨，而且數量不同。請重新整理。',
  OUTBOUND_PUTBACK_GOODS_NOT_FOUND_YET: '要先確認找到貨，才能放回儲位。請重新整理。',
  OUTBOUND_PUTBACK_REASON_REQUIRED: '請寫原因。',
  OUTBOUND_PUTBACK_SCAN_REQUIRED: '請掃商品；真的掃不了，請勾「商品無法掃描」並寫下原因。',
  OUTBOUND_PUTBACK_WRONG_SKU: '掃到的不是這一筆要放回的商品，請確認拿對商品。',
  OUTBOUND_PUTBACK_QUANTITY_EXCEEDED: '數量超過還沒放回的件數，別人可能剛放過。請重新整理。',
  OUTBOUND_PUTBACK_LOCATION_NOT_IN_FACILITY: '這個儲位不在這座倉庫，請再掃一次。',
  OUTBOUND_PUTBACK_REQUEST_CONFLICT: '這筆操作已經送出過，但內容不同。請重新整理後查看最新數量。',
  DATA_CONFLICT: '資料剛被別人改過，請再試一次；仍然失敗時，關閉視窗後查看最新狀態。',
};

/** 後端的錯誤內容帶有代碼；不認得時顯示原文。 */
export function errorLabel(message: string): string {
  const code = errorCode(message);
  return (code === null ? undefined : errorLabels[code]) ?? message;
}

export function errorCode(message: string): string | null {
  try {
    const problem: unknown = JSON.parse(message);
    return typeof problem === 'object' && problem !== null && 'code' in problem && typeof problem.code === 'string'
      ? problem.code : null;
  } catch {
    return null;
  }
}

/** 訂單要求的貨要多新鮮；只要沒過期就可以時不特別說。 */
export function remainingDaysLabel(minRemainingDays: number | null): string {
  return minRemainingDays ? `・出貨時至少剩 ${minRemainingDays} 天` : '';
}
