/**
 * 後端合約的型別對應。
 *
 * 這是整個前端唯一需要跟隨後端合約變動的地方——後端目前沒有 OpenAPI 文件，這些型別是
 * 手寫的，因此與後端不同步時錯誤會出現在執行期而不是編譯期。範圍限於九支端點，人工同步
 * 可行；端點數量若成長，就該回頭評估在後端引入文件產生器。
 *
 * 跟隨過的 change：`add-demo-console-api`（六支端點）、`add-owner-and-order-line-model`
 * （訂單改為行的集合、加入貨主與主檔查詢、收貨要指定貨主）、
 * `add-warehouse-and-owner-assignment`（訂單必須指定設施、加入倉庫查詢）、
 * `add-batch-stock-and-fefo`（庫存改為批次列表、查詢與收貨都要帶貨主、收貨要帶設施與
 * 入庫日與效期）。
 */

export type OrderStatus =
  | 'PENDING'
  | 'ALLOCATED'
  | 'FULFILLED'
  | 'CANCELLED';

export type TemperatureZone = 'AMBIENT' | 'CHILLED' | 'FROZEN';

/**
 * 貨主。3PL 的委託方——倉庫不擁有貨，貨屬於他們。
 *
 * 只有身分，沒有狀態或政策欄位。曾經有 `status` 與 `allowSplitShipment`，兩者都沒有讀者，
 * 已於 R2 砍除——沒有讀者的欄位會讓下一個人以為它有意義。
 */
export interface OwnerView {
  ownerId: string;
  code: string;
  name: string;
}

/** 倉庫。只有身分——系統不做選倉決策，所以沒有狀態、能力或產能可帶。 */
export interface FacilityView {
  facilityId: string;
  code: string;
  name: string;
}

/** Facility 內可保存庫存、可作為收貨目的地的實際儲位。 */
export interface StockLocationView {
  locationId: string;
  facilityId: string;
  code: string;
  name: string;
}

export interface CodeAndName {
  code: string;
  name: string;
}

export interface OwnerDetails extends CodeAndName {
  facilityIds: string[];
}

/** 貨怎麼離開倉庫：交給物流商、倉庫自己的車送，或貨主自己來取。 */
export type DeliveryMethod = 'CARRIER' | 'OWN_FLEET' | 'OWNER_PICKUP';

export interface CarrierDetails extends CodeAndName {
  /** 包裝時每一箱都要填重量。 */
  weightRequired: boolean;
  /** 同一張出貨單的多個箱子可以共用一個物流單號。 */
  sharedTrackingNoAllowed: boolean;
  /** 停用後新訂單不能再指定；已經收下的訂單不受影響。 */
  disabled: boolean;
}

export interface CarrierView extends CarrierDetails {
  carrierId: string;
}

export interface DockDoorDetails extends CodeAndName {
  /** 停用後新的班車不能再使用。 */
  disabled: boolean;
}

export interface DockDoorView extends DockDoorDetails {
  dockDoorId: string;
  facilityId: string;
}

/** 一座倉庫的出貨設定；修改只影響之後放行的出貨單。 */
export interface OutboundSettings {
  /** 包裝完成後要先把箱子集中到門口；關閉時包裝完成就直接算已集貨。 */
  stagingRequired: boolean;
}

export interface OutboundSettingsRecordView {
  at: string;
  userId: string | null;
  before: OutboundSettings;
  after: OutboundSettings;
  reason: string;
}

/** 倉庫、儲位、門口、貨主或物流商的一筆新增或修改紀錄；新增時 `before` 是 `null`。 */
export interface SetupRecordView<T extends CodeAndName = CodeAndName> {
  at: string;
  userId: string | null;
  before: T | null;
  after: T;
  reason: string | null;
}

/** 商品的「款」。溫層與是否有效期屬這一層——同一款的所有規格必然相同。 */
export interface ProductView {
  productId: string;
  ownerId: string;
  productCode: string;
  name: string;
  temperatureZone: TemperatureZone;
  /** 沒有效期的商品，收貨時不填效期。上架過之後不能再改。 */
  hasExpiryDate: boolean;
  /** 複查時差幾件以內，數的人可以自己確認；`null` 表示用系統預設。 */
  recountDifferenceLimit: number | null;
  /** 出貨時至少還要剩幾天才到期；沒有效期的商品是 0。 */
  minRemainingDays: number;
}

export interface SkuDetails {
  specName: string;
  weightGram: number;
  /** 貼在貨上、現場掃描用的條碼；沒有時為 `null`，現場改掃規格編碼。 */
  barcode: string | null;
}

export interface NewSkuRequest extends SkuDetails {
  skuCode: string;
}

export interface ProductDetails {
  name: string;
  temperatureZone: TemperatureZone;
  hasExpiryDate: boolean;
  recountDifferenceLimit: number | null;
  /** 出貨時至少還要剩幾天才到期；沒有效期的商品是 0。 */
  minRemainingDays: number;
}

export interface CreateProductRequest extends ProductDetails {
  productCode: string;
  skus: NewSkuRequest[];
}

/** 商品的一次新增或修改；原本沒有內容時 `before` 為 `null`，改成沒有內容時 `after` 為 `null`。 */
export interface ProductRecordView {
  type: 'PRODUCT_CREATED' | 'PRODUCT_UPDATED' | 'SKU_ADDED' | 'SKU_UPDATED';
  at: string;
  userId: string | null;
  skuCode: string | null;
  changes: Array<{ field: string; before: string | null; after: string | null }>;
  reason: string | null;
}

/** 款之下的規格。刻意沒有溫層——那在款層級，重複一份會讓「同款兩種溫層」變成可表達的。 */
export interface SkuView {
  skuId: string;
  ownerId: string;
  skuCode: string;
  productCode: string;
  specName: string;
  weightGram: number;
  /** 沒有條碼時為 `null`，現場改掃規格編碼。 */
  barcode: string | null;
}

/** 訂單的一行。`status` 隨整張單走（ship-complete），所有行一起配到或一起缺貨。 */
export interface OrderLineView {
  lineNo: number;
  skuCode: string;
  quantity: number;
  /** 出貨時至少還要剩幾天才到期，收單時固定；沒有效期的商品是 `null`。 */
  minRemainingDays: number | null;
  status: OrderStatus;
}

/**
 * 下單、最近訂單列表、單筆查詢三處共用同一個訂單表示。
 *
 * 只帶 `ownerId`，不帶貨主名稱——本頁為了下單表單的下拉選單已經載過 `/owners`，名稱從那份
 * 資料解析即可。那是「整個畫面查一次」，不是每一列各查一次。
 */
export interface OrderView {
  orderId: string;
  ownerId: string;
  externalOrderNo: string;
  /** 這張單從哪個倉出。由上游指定，不是系統選的。 */
  facilityId: string;
  /** `DeliveryMethod` 的其中一個值；保留原始字串，遇到這一版不認得的值時照樣顯示得出來。 */
  deliveryMethod: string;
  /** 交給物流商時是哪一家；其他方式是 null。 */
  carrierId: string | null;
  shipToZone: string;
  shipToAddress: string;
  promisedDeliveryDate: string;
  lines: OrderLineView[];
  status: OrderStatus;
  /** 我們收到這張單的時刻。永遠有值，訂單列表就是依它排序的。 */
  receivedAt: string;
  /**
   * 上游說客戶下單的時刻。上游沒送時為 null——**不會**被補成 receivedAt，因為補了就與
   * 「上游真的送了同一個時間」看起來一樣。
   */
  placedAt: string | null;
  allocatedAt: string | null;
  cancelledAt: string | null;
  fulfilledAt: string | null;
}

export interface PlaceOrderCommand {
  dispatchBy: string;
  releasePriority: number;
  ownerId: string;
  externalOrderNo: string;
  facilityId: string;
  deliveryMethod: DeliveryMethod;
  /** 只有交給物流商時才帶。 */
  carrierId?: string;
  shipToZone: string;
  shipToAddress: string;
  promisedDeliveryDate: string;
  /** `minRemainingDays` 不帶就用商品的設定；沒有效期的商品不能帶。 */
  lines: Array<{ skuCode: string; quantity: number; minRemainingDays?: number }>;
}

/**
 * 一批貨。
 *
 * 沒有「為什麼不能配」的欄位——`expired`、`awaitingRecount` 與 `availableToPromise` 各講一件事，
 * 讀的人合起來就分得出是「過期了」「等複查」還是「被預留光了」，而它們在畫面上要引導出不同的動作（報廢 vs
 * 等出貨）。後端曾經有一個 `unsellableReason`，但它永遠只會是 `null` 或 `"EXPIRED"`。
 */
export interface StockBatchView {
  stockQuantId: string;
  locationId: string;
  /** ISO 日期（`2026-01-05`）。同效期時它決定 FEFO 的先後。 */
  inDate: string;
  expiryDate: string | null;
  onHandQuantity: number;
  reservedQuantity: number;
  availableToPromise: number;
  expired: boolean;
  /** 有人發現數量不對，複查完以前不能配給訂單。 */
  awaitingRecount: boolean;
}

/** 一個規格在這個倉的所有批，**依配貨會取用的順序**（效期、入庫日）。 */
export interface SkuStockView {
  sku: string;
  batches: StockBatchView[];
}

/**
 * 某貨主在某倉手上的全部批，依 SKU 分組。
 *
 * 過期的批會在清單裡並標記，不是被濾掉——濾掉會讓「有 100 件但一件都出不了」與「什麼都
 * 沒有」在畫面上長得一樣。
 *
 * 分組是**陣列**不是物件：JSON 物件的鍵順序沒有保證，而後端刻意把同一個 SKU 的批排在一起、
 * 組內依效期。用物件表達等於把那個順序交給序列化決定。
 *
 * 這個倉一批都沒有時 `skus` 是空陣列，不是 404——「什麼都沒放」是正常答案。
 */
export interface StockQuantView {
  skus: SkuStockView[];
}

/** 履約端點的訂單行沒有列表端點的 status，另有 orderLineId。 */
export interface FulfillmentOrderView extends Omit<OrderView, 'lines' | 'status'> {
  status: string | null;
  dispatchBy: string;
  releasePriority: number;
  cancellationRequestId: string | null;
  cancellationReason: string | null;
  fulfilledByShipmentId: string | null;
  lines: Array<{ orderLineId: string; lineNo: number; skuCode: string; quantity: number; minRemainingDays: number | null }>;
}

/** 狀態保留原始字串，以便遇到新版／未知值時安全停止追蹤。 */
export interface StockOperationView {
  source: { type: string; sourceId: string; operationUnitKey: string };
  operation: {
    stockOperationId: string;
    stockOperationTypeId: string;
    direction: string;
    ownerId: string;
    fromLocationId: string | null;
    toLocationId: string | null;
    assignmentPolicy: string;
    enqueuedAt: string;
    dispatchBy: string | null;
    releasePriority: number | null;
    state: string | null;
  };
  moves: Array<{
    moveId: string;
    sourceLineId: string | null;
    lineSequence: number | null;
    skuCode: string;
    quantity: number;
    minRemainingDays: number | null;
    state: string | null;
    createdAt: string;
    assignedAt: string | null;
    batches: Array<{
      stockQuantId: string;
      locationId: string;
      skuCode: string;
      inDate: string;
      expiryDate: string | null;
      quantity: number;
    }>;
  }>;
}

/** 一個商品在一座倉庫裡，已答應給訂單與還能答應的數量。 */
export interface CommittableStockView {
  sku: string;
  /** 已保留給訂單、還沒決定從哪個儲位拿。 */
  reservedWithoutLocation: number;
  /** 保留的貨過期而不夠時是負數，表示還缺多少。 */
  committableQuantity: number;
}

export interface ShipmentView {
  shipmentId: string;
  stockOperationId: string;
  orderId: string;
  ownerId: string;
  facilityId: string;
  status: string | null;
  waveId: string | null;
  createdAt: string;
  dispatchBy: string;
  releasePriority: number;
  cancellationRequestId: string | null;
  cancellationRequestedAt: string | null;
  cancellationReason: string | null;
  cancelledAt: string | null;
  cancellationState: string | null;
  lines: Array<{
    orderLineId: string;
    moveId: string;
    skuCode: string;
    quantity: number;
  }>;
  pickTasks: Array<{
    pickTaskId: string;
    orderLineId: string;
    moveId: string;
    skuCode: string;
    sourceLocationId: string;
    requestedQuantity: number;
    pickedQuantity: number;
    status: string;
    confirmedAt: string | null;
    /** 系統確認或還沒確認時是 null。 */
    pickedBy: string | null;
  }>;
  /** 還在的箱子，不含已移除的；還沒包裝時是空的。 */
  cartons: Array<{
    cartonNo: string;
    status: string;
    trackingNo: string | null;
    weightGrams: number | null;
    lines: Array<{ skuCode: string; quantity: number }>;
  }>;
  /** 排在哪班車上；還沒排，或訂單取消了，是 null。 */
  load: {
    loadId: string;
    status: string;
    dockDoorCode: string;
    plannedDepartureAt: string;
    handedOverAt: string | null;
    receiverName: string | null;
  } | null;
}

export interface TemporalWorkflowSnapshot {
  orderId: string;
  phase: string | null;
  allocationState: string | null;
  cancellationState: string | null;
  cancellationRequestId: string | null;
  cancellationRequestedAt: string | null;
  outcome: string | null;
  stockOperationId: string | null;
  shipmentId: string | null;
  /** Workflow 使用 HANDED_OVER；Shipment 使用 HANDED_OVER_TO_CARRIER。 */
  shipmentTerminalStatus: string | null;
  shipmentTerminalAt: string | null;
  cancelledAt: string | null;
  /** phase 進入時間，並非 HTTP 快照取得時間。 */
  updatedAt: string | null;
}

export interface OrderFulfillmentView {
  order: FulfillmentOrderView;
  stockOperation: StockOperationView | null;
  shipments: ShipmentView[];
  temporalWorkflow: TemporalWorkflowSnapshot | null;
  orchestrationMode: string;
  workflowQueryStatus: string;
}

export interface UserNameView {
  userId: string;
  displayName: string;
}

/** 誰在何時做的；`reason` 只有必須說明原因的動作才有值，沒有登入功能的部署 `userId` 為 `null`。 */
export interface ActionView {
  at: string;
  userId: string | null;
  reason: string | null;
}

export type InboundOrderStatus =
  | 'AWAITING_ARRIVAL' | 'RECEIVING' | 'PARTIALLY_ARRIVED' | 'COMPLETED' | 'CLOSED_WITHOUT_STOCK' | 'CANCELLED';
export type ArrivalStatus =
  | 'AWAITING_INSPECTION' | 'AWAITING_PUTAWAY' | 'PUTTING_AWAY' | 'STOCK_UPDATING' | 'STOCKED' | 'CLOSED_WITHOUT_STOCK' | 'WITHDRAWN';
export type PutawayStatus = 'STOCK_UPDATING' | 'NEEDS_ATTENTION' | 'STOCKED';
export type InboundOrderFilter =
  | 'UNFINISHED' | 'DUE' | 'AWAITING_INSPECTION' | 'AWAITING_PUTAWAY' | 'NEEDS_ATTENTION' | 'FINISHED';

/** 每個商品的累計進度；尚欠與超出只看良品。 */
export interface InboundOrderLineView {
  skuCode: string;
  expectedQuantity: number;
  acceptedQuantity: number;
  damagedQuantity: number;
  putawayQuantity: number;
  outstandingQuantity: number;
  excessQuantity: number;
}

export interface PutawayView {
  putawayId: string;
  skuCode: string;
  locationId: string;
  inDate: string;
  expiryDate: string | null;
  quantity: number;
  status: PutawayStatus;
  putAway: ActionView;
}

/** 一車的到倉紀錄。 */
export interface ArrivalView {
  arrivalId: string;
  sequence: number;
  status: ArrivalStatus;
  arrived: ActionView;
  withdrawn: ActionView | null;
  inspected: ActionView | null;
  putawayClosed: ActionView | null;
  lines: Array<{ skuCode: string; acceptedQuantity: number; damagedQuantity: number; putawayQuantity: number }>;
  putaways: PutawayView[];
}

export interface InboundOrderView {
  inboundOrderId: string;
  ownerId: string;
  facilityId: string;
  externalOrderNo: string;
  expectedArrivalDate: string;
  note: string | null;
  status: InboundOrderStatus;
  overdue: boolean;
  created: ActionView;
  cancelled: ActionView | null;
  /** 有值代表不再等下一車。 */
  receivingClosed: { type: 'ALL_RECEIVED' | 'CONFIRMED_NO_MORE' | 'CLOSED_WITH_REASON'; reason: string | null; at: string; userId: string | null } | null;
  lines: InboundOrderLineView[];
  arrivals: ArrivalView[];
}

export interface InboundOrderCounts {
  unfinished: number;
  due: number;
  awaitingInspection: number;
  awaitingPutaway: number;
  needsAttention: number;
  finished: number;
}

export interface InboundOrderRecordView {
  type: string;
  at: string;
  /** 由系統記錄的為 `null`。 */
  userId: string | null;
  arrivalId: string | null;
  putawayId: string | null;
  changes: Array<{ field: string; skuCode: string | null; before: string | null; after: string | null }>;
  reason: string | null;
}

export interface CreateInboundOrderRequest {
  inboundOrderId: string;
  ownerId: string;
  facilityId: string;
  externalOrderNo: string;
  expectedArrivalDate: string;
  note: string | null;
  duplicateOrderNoConfirmed: boolean;
  lines: Array<{ skuCode: string; expectedQuantity: number }>;
}

export interface InspectionLine {
  skuCode: string;
  acceptedQuantity: number;
  damagedQuantity: number;
}

export interface ConfirmPutawayRequest {
  putawayId: string;
  skuCode: string;
  locationId: string;
  inDate: string;
  expiryDate: string | null;
  quantity: number;
  /** 只有超過剩餘良品時才填。 */
  overageReason: string | null;
}

/** 訂單從建立到交運的一步。四個模組各記自己的事，後端合併後由新到舊回傳。 */
export interface OrderRecordView {
  source: 'ORDER' | 'CANCELLATION' | 'STOCK' | 'SHIPMENT';
  type: string;
  /** 寫入紀錄的時間，由資料庫填入。 */
  at: string;
  /** 由系統記錄的為 `null`。 */
  userId: string | null;
  /** 申請取消、收回出貨單、調到最前面時才有。 */
  reason: string | null;
  /** 指定儲位時才有：從哪個儲位拿多少。 */
  lines: Array<{ locationId: string; skuCode: string; quantity: number }>;
}

export interface StockRecordView {
  type: string;
  referenceId: string;
  at: string;
  /** 由系統記錄的為 `null`。 */
  userId: string | null;
  ownerId: string;
  /** 上架而來的才有值。 */
  inboundOrderId: string | null;
  changes: Array<{
    stockQuantId: string;
    locationId: string;
    sku: string;
    inDate: string;
    expiryDate: string | null;
    onHandBefore: number;
    onHandAfter: number;
  }>;
  reason: string | null;
}

/** 架上數到的一次結果；`difference` 是庫存要加或減幾件。 */
export interface StockCount {
  countId: string;
  recountId: string;
  status: 'AWAITING_CONFIRMATION' | 'APPLIED' | 'REJECTED';
  confirmationRequired: boolean;
  lines: Array<{ expiryDate: string | null; shelfQuantity: number; goodQuantity: number; damagedQuantity: number; difference: number }>;
  note: string | null;
  countedAt: string;
  countedBy: string | null;
  decidedAt: string | null;
  decidedBy: string | null;
  rejectionReason: string | null;
}

/** 等複查的一格。還沒數之前不含帳上數量，免得照著帳填。 */
export interface StockRecount {
  recountId: string;
  ownerId: string;
  locationId: string;
  sku: string;
  openedAt: string;
  closedAt: string | null;
  /** 帳上這一格有哪幾種效期要分開數；沒有效期的商品是一個 `null`。 */
  expiryDates: Array<string | null>;
  shelfVersion: string;
  reports: Array<{ cause: string; quantity: number | null; reason: string | null; reportedAt: string; reportedBy: string | null }>;
  /** 由新到舊。 */
  counts: StockCount[];
}
