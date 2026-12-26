# 業務規格：e2e/biz-bdd/features/inbound.feature
@inbound
Feature: 兩種模式的入庫流程
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def skuPrefix = orchestrationMode == 'temporal' ? 'E2E-TMP-INB-' : 'E2E-EVT-INB-'

  # case-id: INB-001
  Scenario: 每上架一批就增加庫存，全部入庫存後才是已入庫
    * def sku = skuPrefix + 'BATCH'
    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 98, damaged: 2, moreExpected: false }
    * def arrivalId = truck.arrivalId

    * call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 60, overageReason: null, expectedStatus: 200 }
    * call read('support/assert-stock-balance.feature') { onHand: 60, reserved: 0, available: 60 }
    * def partial = call read('support/await-inbound-order.feature') { expected: 'RECEIVING' }
    * match partial.response.lines[0] contains { acceptedQuantity: 98, damagedQuantity: 2, putawayQuantity: 60 }

    * call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 38, overageReason: null, expectedStatus: 200 }
    * def completed = call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * match each completed.response.arrivals[0].putaways contains { status: 'STOCKED' }
    * call read('support/assert-stock-balance.feature') { onHand: 98, reserved: 0, available: 98 }

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'records'
    When method get
    Then status 200
    # 第一批的庫存結果可能比第二批上架更晚回報，因此不比較先後。
    And match $[*].type contains only ['ORDER_CREATED', 'ARRIVAL_CONFIRMED', 'INSPECTED', 'RECEIVING_CLOSED', 'PUTAWAY_CONFIRMED', 'PUTAWAY_CONFIRMED', 'STOCK_UPDATED', 'STOCK_UPDATED']

  # case-id: INB-002
  Scenario: 上架超過良品時先擋下，填原因後才能調高；同一筆送出兩次庫存只增加一次
    * def sku = skuPrefix + 'OVERAGE'
    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 98, damaged: 0, moreExpected: false }
    * def arrivalId = truck.arrivalId

    * def rejected = call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 100, overageReason: null, expectedStatus: 422 }
    * match rejected.response.code == 'INBOUND_PUTAWAY_EXCEEDS_ACCEPTED'

    * def putawayId = newId()
    * call read('support/put-away.feature') { quantity: 100, overageReason: '重新點數為 100', expectedStatus: 200 }
    * call read('support/put-away.feature') { quantity: 100, overageReason: '重新點數為 100', expectedStatus: 200 }
    * def completed = call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * match completed.response.arrivals[0].putaways == '#[1]'
    * match completed.response.arrivals[0].quantityAdjustments[0] contains { quantityBefore: 98, quantityAfter: 100 }
    * call read('support/assert-stock-balance.feature') { onHand: 100, reserved: 0, available: 100 }

  # case-id: INB-003
  Scenario: 逾期仍可到倉；分兩車各自處理，提前結束後庫存只增加實際上架的數量
    * def sku = skuPrefix + 'TRUCKS'
    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2026-01-01' }
    * match created.response.overdue == true
    * def inboundOrderId = created.inboundOrderId
    * def first = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 60, damaged: 0, moreExpected: true }
    * call read('support/put-away.feature') { arrivalId: '#(first.arrivalId)', putawayId: '#(newId())', quantity: 20, overageReason: null, expectedStatus: 200 }

    # 第一車還在上架，第二車就能到倉與驗收。
    * def second = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 40, damaged: 0, moreExpected: null }
    * match second.response.arrivals[0].status == 'PUTTING_AWAY'
    * call read('support/put-away.feature') { arrivalId: '#(second.arrivalId)', putawayId: '#(newId())', quantity: 35, overageReason: null, expectedStatus: 200 }
    * call read('support/put-away.feature') { arrivalId: '#(first.arrivalId)', putawayId: '#(newId())', quantity: 40, overageReason: null, expectedStatus: 200 }

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals', second.arrivalId, 'putaway-closure'
    And request { reason: '' }
    When method post
    Then status 400

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals', second.arrivalId, 'putaway-closure'
    And request { reason: '搬運破損 5 件' }
    When method post
    Then status 200

    * def completed = call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * match each completed.response.arrivals contains { status: 'STOCKED' }
    * call read('support/assert-stock-balance.feature') { onHand: 95, reserved: 0, available: 95 }

  # case-id: INB-004
  Scenario: 無法增加庫存時仍可上架，超過期限標示需要處理；重試並恢復後補上庫存
    * def sku = skuPrefix + 'CONNECT'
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

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'records'
    When method get
    Then status 200
    And match $[*].type contains ['STOCK_UPDATE_OVERDUE', 'STOCK_UPDATE_RETRIED', 'STOCK_UPDATED']
    And match response == '#[8]'
