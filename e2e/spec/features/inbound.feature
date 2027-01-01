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

  # case-id: INB-005
  Scenario: 上架後才發現數量與效期記錯，重新數過才更正數量，並留下完整紀錄；重送只更正一次
    * def sku = skuPrefix + 'CORRECT'
    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 100, damaged: 0, moreExpected: null }
    * def arrivalId = truck.arrivalId
    * def putawayId = newId()
    * call read('support/put-away.feature') { quantity: 100, overageReason: null, expectedStatus: 200 }
    * call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * def stock = call read('support/assert-stock-balance.feature') { onHand: 100, reserved: 0, available: 100 }
    * def stockQuantId = stock.skuStocks[0].batches[0].stockQuantId

    # 數量不對時不直接改：先停用那一格，重新數過才更正。
    Given url inventoryUrl
    And path 'stock-quants', stockQuantId, 'recount-requests'
    And request { requestId: '#(newId())', reason: '看起來少了' }
    When method post
    Then status 200
    * def found = call read('support/find-open-recount.feature') { sku: '#(sku)' }
    And match found.recount contains { expiryDates: ['2099-12-31'], counts: [] }
    And match found.recount.reports[*].cause == ['REQUESTED']
    * def counted = { countId: '#(newId())', shelfVersion: '#(found.recount.shelfVersion)', lines: [{ expiryDate: '2099-12-31', goodQuantity: 98, damagedQuantity: 0 }], note: '重新點數' }
    Given url inventoryUrl
    And path 'recounts', found.recount.recountId, 'counts'
    And request counted
    When method post
    Then status 200
    And match response.status == 'APPLIED'
    And match response.lines[0] contains { shelfQuantity: 100, difference: -2 }

    Given url inventoryUrl
    And path 'recounts', found.recount.recountId, 'counts'
    And request counted
    When method post
    Then status 200
    * call read('support/assert-stock-balance.feature') { onHand: 98, reserved: 0, available: 98 }

    # 已經複查完，不能再送一次不同的結果。
    * set counted.countId = newId()
    Given url inventoryUrl
    And path 'recounts', found.recount.recountId, 'counts'
    And request counted
    When method post
    Then status 404

    * def expiryCorrectionId = newId()
    Given url inventoryUrl
    And path 'stock-quants', stockQuantId, 'expiry-correction'
    And request { correctionId: '#(expiryCorrectionId)', quantity: 8, actualExpiryDate: '2098-12-31', reason: '效期看錯' }
    When method post
    Then status 200

    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    * def batches = karate.filter(response.skus, x => x.sku == sku)[0].batches
    And match batches == '#[2]'
    And match batches[0] contains { expiryDate: '2098-12-31', onHandQuantity: 8 }
    And match batches[1] contains { expiryDate: '2099-12-31', onHandQuantity: 90 }

    Given url inventoryUrl
    And path 'stock-records'
    And param facilityId = facilityId
    And param limit = 200
    When method get
    Then status 200
    * def stockRecords = karate.filter(response, x => x.changes[0].sku == sku)
    And match stockRecords[*].type == ['EXPIRY_CORRECTED', 'RECOUNTED', 'RECEIVED']
    And match stockRecords[0] contains { referenceId: '#(expiryCorrectionId)', reason: '效期看錯' }
    And match stockRecords[0].changes[*].onHandAfter == [90, 8]
    And match stockRecords[2] contains { referenceId: '#(putawayId)', inboundOrderId: '#(inboundOrderId)' }

  # case-id: INB-006
  Scenario: 先建立沒有效期的商品才能開入庫單；上架不用填效期，庫存合併成一批
    # 編碼每次不同，重跑時不會和上次建立的商品重複。
    * def sku = skuPrefix + newId().substring(0, 8)
    * def productCode = 'P-' + sku

    Given url inboundUrl
    And path 'inbound-orders'
    And request { inboundOrderId: '#(newId())', ownerId: '#(ownerId)', facilityId: '#(facilityId)', externalOrderNo: '#("KARATE-" + sku)', expectedArrivalDate: '2099-01-01', lines: [{ skuCode: '#(sku)', expectedQuantity: 100 }] }
    When method post
    Then assert responseStatus >= 400 && responseStatus < 500

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products'
    And request { productCode: '#(productCode)', name: '馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: false, skus: [{ skuCode: '#(sku)', specName: '紅色', weightGram: 350 }] }
    When method post
    Then status 200
    And match response contains { productCode: '#(productCode)', hasExpiryDate: false }

    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 100, damaged: 0, moreExpected: null }
    * def arrivalId = truck.arrivalId

    * def rejected = call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 60, overageReason: null, expectedStatus: 422 }
    * match rejected.response.code == 'INBOUND_EXPIRY_DATE_MISMATCH'
    * call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 60, overageReason: null, expectedStatus: 200, noExpiryDate: true }
    * call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 40, overageReason: null, expectedStatus: 200, noExpiryDate: true }
    * call read('support/await-inbound-order.feature') { expected: 'COMPLETED' }
    * def stock = call read('support/assert-stock-balance.feature') { onHand: 100, reserved: 0, available: 100 }
    * match stock.skuStocks[0].batches[0].expiryDate == null

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', productCode
    And request { name: '馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: true, reason: '選錯' }
    When method put
    Then status 422
    And match response.code == 'CATALOG_EXPIRY_SETTING_IN_USE'

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', productCode
    And request { name: '陶瓷馬克杯', temperatureZone: 'AMBIENT', hasExpiryDate: false, reason: '補上材質' }
    When method put
    Then status 200

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', productCode, 'records'
    When method get
    Then status 200
    And match response[*].type == ['PRODUCT_UPDATED', 'SKU_ADDED', 'PRODUCT_CREATED']
    And match response[0] contains { reason: '補上材質', changes: [{ field: 'NAME', before: '馬克杯', after: '陶瓷馬克杯' }] }

  # case-id: INB-007
  Scenario: 新倉庫有儲位後才能分配給貨主；上架到第二個儲位後，等待中的訂單不必重新下單就能出貨
    * def suffix = newId()
    * def sku = skuPrefix + 'NEW-WAREHOUSE'
    * def buildOrderRequest = read('support/build-order-request.js')

    Given url logisticsDataUrl
    And path 'facilities'
    And request { code: '#("WH-" + suffix)', name: '新倉庫' }
    When method post
    Then status 200
    * def facilityId = response.facilityId
    * def newOwner = { code: '#("OWNER-" + suffix)', name: '新貨主', facilityIds: ['#(facilityId)'] }

    Given url logisticsDataUrl
    And path 'owners'
    And request newOwner
    When method post
    Then status 422
    And match response.code == 'CATALOG_FACILITY_HAS_NO_LOCATION'

    Given url inventoryUrl
    And path 'facilities', facilityId, 'locations'
    And request { code: 'A-01', name: '第一個儲位' }
    When method post
    Then status 200

    # 第一個儲位是收貨與出貨的預設儲位；貨放在第二個儲位時一樣要配得到。
    Given url inventoryUrl
    And path 'facilities', facilityId, 'locations'
    And request { code: 'A-02', name: '第二個儲位' }
    When method post
    Then status 200
    * def locationId = response.locationId

    Given url logisticsDataUrl
    And path 'owners'
    And request newOwner
    When method post
    Then status 200
    * def ownerId = response.ownerId

    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products'
    And request { productCode: 'P-NEW', name: '新商品', temperatureZone: 'AMBIENT', hasExpiryDate: true, skus: [{ skuCode: '#(sku)', specName: '單一規格', weightGram: 100 }] }
    When method post
    Then status 200

    Given url orderingUrl
    And path 'orders'
    And request buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: 'KARATE-NEW-' + suffix, lines: [{ skuCode: sku, quantity: 4 }] })
    When method post
    Then status 200
    * def orderId = response.orderId

    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.stockOperation != null && response.stockOperation.operation.state == 'CONFIRMED'
    When method get
    Then status 200
    And match response.order.status == 'PENDING'

    * def created = call read('support/create-inbound-order.feature') { sku: '#(sku)', expectedArrivalDate: '2099-01-01' }
    * def inboundOrderId = created.inboundOrderId
    * def truck = call read('support/receive-truck.feature') { inboundOrderId: '#(inboundOrderId)', sku: '#(sku)', accepted: 100, damaged: 0, moreExpected: null }
    * def arrivalId = truck.arrivalId
    * call read('support/put-away.feature') { putawayId: '#(newId())', quantity: 100, overageReason: null, expectedStatus: 200 }

    * def shipped = call read('support/ship-order.feature') { orderId: '#(orderId)' }
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED'
    When method get
    Then status 200
    And match response.shipments[0].status == 'HANDED_OVER_TO_CARRIER'
    * call read('support/assert-stock-balance.feature') { onHand: 96, reserved: 0, available: 96 }
