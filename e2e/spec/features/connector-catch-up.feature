# 業務規格：e2e/biz-bdd/features/connector-catch-up.feature
@events @messaging-resilience
Feature: Debezium connector 暫停後追趕

  Background:
    * configure retry = { count: 90, interval: 1000 }
    * def buildOrderRequest = read('support/build-order-request.js')

  # case-id: MSG-001
  Scenario: Connect 暫停期間已提交的訂單，恢復後仍會從 WAL 追上並完成
    # 先停 connector，證明 HTTP transaction 與事件傳遞解耦：訂單可提交，但暫時不會建立 stock operation。
    Given url connectUrl
    And path 'connectors', connectorName, 'pause'
    When method put
    Then status 202

    Given url connectUrl
    And path 'connectors', connectorName, 'status'
    And retry until response.connector.state == 'PAUSED'
    When method get
    Then status 200

    # connector 已停止傳遞事件，此時下單只應完成 Ordering transaction。
    Given url orderingUrl
    And path 'orders'
    * def externalOrderNo = 'KARATE-CONNECT-PAUSED-' + newId()
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: externalOrderNo, lines: [{ skuCode: 'E2E-EVT-CONNECT', quantity: 2 }] })
    And request order
    When method post
    Then status 200
    And match response.orderId == '#uuid'
    And match response.status == 'PENDING'
    * def orderId = response.orderId
    * karate.pause(2000)

    # 留出正常消費時間後仍是 PENDING，確認事件確實尚未送達 Inventory。
    Given url orderingUrl
    And path 'orders', orderId
    When method get
    Then status 200
    And match response.status == 'PENDING'

    # 恢復 connector 後，不重送 HTTP 命令；Debezium 應自行發布先前的 outbox record。
    Given url connectUrl
    And path 'connectors', connectorName, 'resume'
    When method put
    Then status 202

    Given url connectUrl
    And path 'connectors', connectorName, 'status'
    And retry until response.connector.state == 'RUNNING' && response.tasks[0].state == 'RUNNING'
    When method get
    Then status 200

    # 不重送訂單，等待先前的 outbox record 追上並讓各 Context 收斂。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED'
    When method get
    Then status 200
    And match response.temporalWorkflow == null
    And match response.order.status == 'FULFILLED'
    And match response.stockOperation.source == { type: 'ORDER', sourceId: '#(orderId)', operationUnitKey: 'PRIMARY' }
    And match response.stockOperation.operation.state == 'DONE'
    And match response.stockOperation.moves[0].state == 'DONE'
    And match response.shipments == '#[1]'
    And match response.shipments[0].status == 'HANDED_OVER_TO_CARRIER'

  # case-id: MSG-002
  Scenario: 無法增加庫存時仍可上架，超過期限標示需要處理；重試並恢復後補上庫存
    * def sku = 'E2E-EVT-INB-CONNECT'
    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 100, damaged: 0, moreExpected: null }
    * def arrivalId = truck.arrivalId

    Given url connectUrl
    And path 'connectors', connectorName, 'pause'
    When method put
    Then status 202

    Given url connectUrl
    And path 'connectors', connectorName, 'status'
    And retry until response.connector.state == 'PAUSED' && response.tasks[0].state == 'PAUSED'
    When method get
    Then status 200

    * def putawayId = newId()
    * call read('support/put-away.feature') { quantity: 100, overageReason: null, expectedStatus: 200 }

    # runner 把期限縮短為 20 秒；正式預設是 30 分鐘。
    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId
    And retry until response.arrivals[0].putaways[0].status == 'NEEDS_ATTENTION'
    When method get
    Then status 200
    And match response.status == 'RECEIVING'
    * call read('support/assert-stock-balance.feature') { onHand: 0, reserved: 0, available: 0 }

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals', arrivalId, 'putaways', putawayId, 'stock-update-retry'
    And request ''
    When method post
    Then status 200
    And match response.arrivals[0].putaways[0].status == 'STOCK_UPDATING'

    Given url connectUrl
    And path 'connectors', connectorName, 'resume'
    When method put
    Then status 202

    # 原本的發布與重試的發布都會送達，庫存仍只增加一次。
    * call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * call read('support/assert-stock-balance.feature') { onHand: 100, reserved: 0, available: 100 }
