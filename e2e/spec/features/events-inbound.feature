# 業務規格：e2e/biz-bdd/features/events-inbound.feature
@events @inbound
Feature: Events 模式的入庫流程

  Background:
    * configure retry = { count: 90, interval: 1000 }

  # case-id: EVT-INB-001
  Scenario: 每上架一批就增加庫存，全部入庫存後才是已入庫
    * def sku = 'E2E-EVT-INB-BATCH'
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

  # case-id: EVT-INB-002
  Scenario: 上架超過良品時先擋下，填原因後才能調高；同一筆送出兩次庫存只增加一次
    * def sku = 'E2E-EVT-INB-OVERAGE'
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

  # case-id: EVT-INB-003
  Scenario: 逾期仍可到倉；分兩車各自處理，提前結束後庫存只增加實際上架的數量
    * def sku = 'E2E-EVT-INB-TRUCKS'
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
