# 業務規格：e2e/biz-bdd/features/temporal-fulfillment.feature
@temporal @business-flow
Feature: Temporal 模式的配貨與履約流程

  Background:
    * configure retry = { count: 90, interval: 1000 }
    * def buildOrderRequest = read('support/build-order-request.js')
    * def buildStockReceiptRequest = read('support/build-stock-receipt-request.js')

  # case-id: TMP-FUL-001
  Scenario: Temporal workflow 會完成訂單履約並保留終態
    # 與 Events 成功路徑使用不同 SKU；除了業務結果，還檢查 durable workflow 自己的狀態。
    * def sku = 'E2E-TMP-HAPPY'
    * def initialStock = call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 20, reserved: 0, available: 20 }
    * def externalOrderNo = 'KARATE-TMP-HAPPY-' + newId()
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: externalOrderNo, lines: [{ skuCode: sku, quantity: 4 }] })
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 200
    And match response.orderId == '#uuid'
    * def orderId = response.orderId

    # POST 只接受訂單；retry 會持續輪詢，直到業務結果與 durable workflow 一起收斂。
    * def shipped = call read('support/ship-order.feature') { orderId: '#(orderId)' }
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED' && response.temporalWorkflow != null && response.temporalWorkflow.outcome == 'FULFILLMENT_COMPLETED'
    When method get
    Then status 200
    # 終態快照證明各 Context 都留下結果，但不假裝驗證每一個 workflow activity 的執行順序。
    And match response.temporalWorkflow != null
    And match response.order.status == 'FULFILLED'
    And match response.stockOperation.source == { type: 'ORDER', sourceId: '#(orderId)', operationUnitKey: 'PRIMARY' }
    And match response.stockOperation.operation.state == 'DONE'
    And match response.stockOperation.moves == '#[1]'
    And match response.stockOperation.moves[0] contains { skuCode: '#(sku)', quantity: 4, state: 'DONE' }
    And match response.stockOperation.moves[0].batches == '#[1]'
    And match response.stockOperation.moves[0].batches[0].quantity == 4
    And match response.shipments == '#[1]'
    And match response.shipments[0].status == 'HANDED_OVER_TO_CARRIER'
    And match response.shipments[0].waveId == '#uuid'
    And match response.shipments[0].lines == '#[1]'
    And match response.shipments[0].lines[0].quantity == 4
    And match response.orchestrationMode == '#notpresent'
    And match response.workflowQueryStatus == 'AVAILABLE'
    And match response.temporalWorkflow.phase == 'FINISHED'
    And match response.temporalWorkflow.allocationState == 'COMMITTED'
    And match response.temporalWorkflow.outcome == 'FULFILLMENT_COMPLETED'
    And match response.temporalWorkflow.shipmentId == response.shipments[0].shipmentId

    # Workflow 成功也必須對上實際庫存：只扣出貨的 4 件，預留歸零，剩餘 16 件可再配置。
    * def completedStock = call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 16, reserved: 0, available: 16 }

    # 每一步都留下一筆紀錄，由新到舊；時間由資料庫填入，順序就是實際發生的先後。有登入的部署記得到每一個人員步驟是誰做的；保留庫存、建立出貨單、指定儲位與履約完成由系統執行。
    Given url fulfillmentUrl
    And path 'orders', orderId, 'records'
    When method get
    Then status 200
    * def steps = response.map(x => x.source + '/' + x.type)
    And match steps == ['ORDER/FULFILLED', 'SHIPMENT/HANDED_OVER', 'SHIPMENT/STAGED', 'SHIPMENT/PACKED', 'SHIPMENT/PACKING_STARTED', 'SHIPMENT/PICKED', 'SHIPMENT/PICKING_STARTED', 'STOCK/LOCATIONS_ASSIGNED', 'SHIPMENT/RELEASED', 'SHIPMENT/EXPEDITED', 'SHIPMENT/CREATED', 'STOCK/RESERVED', 'ORDER/PLACED']
    * def doneByPeople = response.filter(x => x.userId != null).map(x => x.type)
    * def expectedByPeople = signedIn ? ['PLACED', 'EXPEDITED', 'RELEASED', 'PICKING_STARTED', 'PICKED', 'PACKING_STARTED', 'PACKED', 'STAGED', 'HANDED_OVER'] : []
    And match doneByPeople contains only expectedByPeople
    And match response[7].lines == [{ locationId: '#uuid', skuCode: '#(sku)', quantity: 4 }]

  # case-id: TMP-FUL-002
  Scenario: Temporal workflow 在缺貨期間保持等待，補貨後從原 workflow 繼續完成
    # 不建立第二個 workflow，也不重送下單命令；availability event 會把 stock operation assignment signal 回原流程。
    * def sku = 'E2E-TMP-WAKE'
    * def externalOrderNo = 'KARATE-TMP-WAKE-' + newId()
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: externalOrderNo, lines: [{ skuCode: sku, quantity: 3 }] })
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 200
    * def orderId = response.orderId

    # 先確認原 workflow 停在 assignment 等待點，且 stock operation 尚未保留 batch、也未建立 Shipment。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.stockOperation != null && response.stockOperation.operation.state == 'CONFIRMED' && response.stockOperation.moves[0].batches.length == 0 && response.temporalWorkflow != null
    When method get
    Then status 200
    And match response.orchestrationMode == '#notpresent'
    And match response.workflowQueryStatus == 'AVAILABLE'
    And match response.temporalWorkflow.phase == 'ALLOCATION'
    And match response.temporalWorkflow.allocationState == 'REQUESTED'
    And match response.temporalWorkflow.outcome == null
    And match response.shipments == '#[0]'

    # 收貨只改變 availability；它應 signal 原 workflow 繼續，而不是重新下單。
    * def receiptId = newId()
    * def receipt = buildStockReceiptRequest({ receiptId: receiptId, ownerId: ownerId, facilityId: facilityId, locationId: locationId, sku: sku, quantity: 3 })
    Given url inventoryUrl
    And path 'stock-receipts'
    And request receipt
    When method post
    Then status 200

    # 等待同一條 workflow 從等待點恢復並留下完成終態。
    * def shipped = call read('support/ship-order.feature') { orderId: '#(orderId)' }
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED' && response.temporalWorkflow.outcome == 'FULFILLMENT_COMPLETED'
    When method get
    Then status 200
    And match response.stockOperation.operation.state == 'DONE'
    And match response.stockOperation.moves[0].state == 'DONE'
    And match response.stockOperation.moves[0].batches == '#[1]'
    And match response.orchestrationMode == '#notpresent'
    And match response.workflowQueryStatus == 'AVAILABLE'
    And match response.temporalWorkflow.phase == 'FINISHED'

  # case-id: TMP-FUL-003
  Scenario: Temporal 已完成交運時同樣拒絕取消
    # orchestration 技術不同，不可逆的 handover 業務規則必須相同。
    * def externalOrderNo = 'KARATE-TMP-CANCEL-DONE-' + newId()
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: externalOrderNo, lines: [{ skuCode: 'E2E-TMP-CANCEL-DONE', quantity: 2 }] })
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 200
    * def orderId = response.orderId

    # 先跨過 handover 不可逆邊界，再驗證 Temporal 模式套用相同取消規則。
    * def shipped = call read('support/ship-order.feature') { orderId: '#(orderId)' }
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED' && response.temporalWorkflow.outcome == 'FULFILLMENT_COMPLETED'
    When method get
    Then status 200

    * def cancellation = { requestId: '#(newId())', requestedAt: '#(now())', reason: 'Temporal 交運後要求取消' }
    Given url fulfillmentUrl
    And path 'orders', orderId, 'cancellation-requests'
    And request cancellation
    When method post
    Then status 409
    # 已結束的 Workflow 不再接受 Update，回傳 ProblemDetail conflict。
    And match response.status == 409
    And match response.code == 'FULFILLMENT_CANCELLATION_WORKFLOW_UNAVAILABLE'

    # 拒絕取消不能改寫已完成的業務結果或 workflow 終態。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    When method get
    Then status 200
    And match response.order.status == 'FULFILLED'
    And match response.temporalWorkflow.outcome == 'FULFILLMENT_COMPLETED'

  # case-id: TMP-FUL-004
  Scenario: 相同 SKU 在同一倉庫的其他貨主有貨或補貨，不得供應目標貨主
    * def isolation = call read('support/verify-stock-isolation.feature') { sku: 'E2E-TMP-OWNER-ISOLATION', supplyOwnerId: '#(isolationOwnerId)', supplyFacilityId: '#(facilityId)', supplyLocationId: '#(locationId)', isTemporal: true }

  # case-id: TMP-FUL-005
  Scenario: 相同貨主與 SKU 在其他倉庫有貨或補貨，不得供應目標倉庫
    * def isolation = call read('support/verify-stock-isolation.feature') { sku: 'E2E-TMP-WAREHOUSE-ISOLATION', supplyOwnerId: '#(ownerId)', supplyFacilityId: '#(isolationFacilityId)', supplyLocationId: '#(isolationLocationId)', isTemporal: true }
