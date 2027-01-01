# 業務規格：e2e/biz-bdd/features/staff-packing.feature
@packing
Feature: 兩種模式的人員包裝
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  倉庫模擬預設關閉，揀完後由情境呼叫包裝的入口。
  同一張出貨單可以共用物流單號的物流商、同時建箱與同時搶同一個單號，由整合測試驗證。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-PACK' : 'E2E-EVT-PACK'

  # case-id: PAK-001
  Scenario: 揀完的出貨單一次建好 80 箱，數量、重量與物流單號都對了才能完成；移除與修改都留下紀錄
    # 兩張訂單都交給迅捷貨運：每一箱都要填重量，每一箱要有自己的物流單號。
    * def big = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 960 }
    * def small = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 2 }
    * def bigTrackingNo = 'KARATE-' + newId()

    # 出貨清單看得到兩張都在等包裝，還沒有箱子。
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    * def waiting = response.filter(x => x.shipmentId == big.shipmentId || x.shipmentId == small.shipmentId)
    And match waiting == '#[2]'
    And match each waiting contains { status: 'PICKED', cartonCount: 0, carrierId: '#(carrierId)' }

    # 還沒開始：看得到要裝的貨、收件資料與物流商的要求，但不能建箱。
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing'
    When method get
    Then status 200
    And match response contains { shipmentId: '#(big.shipmentId)', orderId: '#(big.orderId)', externalOrderNo: '#(big.externalOrderNo)', status: 'NOT_STARTED', shipmentStatus: 'PICKED', stoppedByCancellation: false }
    And match response contains { deliveryMethod: 'CARRIER', carrierId: '#(carrierId)', weightRequired: true, sharedTrackingNoAllowed: false, shipToZone: '100', shipToAddress: '台北市中正區 Karate 測試路 1 號' }
    And match response.lines == [{ skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 0 }]
    And match response.cartons == []
    * call read('support/pack-cartons-rejected.feature') { shipmentId: '#(big.shipmentId)', body: { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: 12 }] }, status: 409, code: 'OUTBOUND_PACKING_NOT_STARTED' }

    # 開始包裝；再按一次沒有變化。
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'start'
    When method post
    Then status 200
    And match response contains { status: 'IN_PROGRESS', shipmentStatus: 'PACKING' }
    * def startedAt = response.startedAt
    * assert (response.startedBy != null) == signedIn
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'start'
    When method post
    Then status 200
    And match response.startedAt == startedAt

    # 每箱 12 件，一次建 80 箱：箱號各不相同；同一個請求重送不會多建。
    * def eighty = { requestId: '#(newId())', cartonCount: 80, lines: [{ skuCode: '#(sku)', quantity: 12 }] }
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons'
    And request eighty
    When method post
    Then status 200
    And match response.cartons == '#[80]'
    And match karate.distinct(response.cartons.map(x => x.cartonNo)) == '#[80]'
    And match each response.cartons contains { status: 'PACKED', cartonCount: 80, trackingNo: null, weightGrams: null, lines: [{ skuCode: '#(sku)', quantity: 12 }] }
    And match response.cartons.map(x => x.sequenceNo) == response.cartons.map((x, i) => i + 1)
    And match response.lines == [{ skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 960 }]
    * def firstCartons = response.cartons
    * assert (firstCartons[0].packedBy != null) == signedIn
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons'
    And request eighty
    When method post
    Then status 200
    And match response.cartons == '#[80]'

    # 物流商要求每一箱都填重量：80 箱都沒填，一次全部列出來，不能完成。
    And match response.problems == '#[80]'
    And match each response.problems contains { type: 'WEIGHT_MISSING' }
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'complete'
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PACKING_HAS_PROBLEMS'
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response.filter(x => x.shipmentId == big.shipmentId)[0] contains { status: 'PACKING', cartonCount: 80 }

    # 移除要寫原因；移除的箱子留著，數量回到還沒裝。
    * def allCartonIds = firstCartons.map(x => x.cartonId)
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'carton-removals'
    And request { cartonIds: '#(allCartonIds)', reason: ' ' }
    When method post
    Then status 400
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'carton-removals'
    And request { cartonIds: '#(allCartonIds)', reason: '忘了秤重，全部重包' }
    When method post
    Then status 200
    And match response.cartons == '#[80]'
    And match each response.cartons contains { status: 'REMOVED', sequenceNo: null, cartonCount: 0 }
    And match response.lines == [{ skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 0 }]
    And match response.problems == [{ type: 'QUANTITY_MISMATCH', skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 0, cartonNo: null, trackingNo: null }]

    # 重新建 79 箱並填重量：裝箱數量和揀到的不同，不能完成；再建就超過揀到的數量。
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: 79, lines: [{ skuCode: '#(sku)', quantity: 12 }], weightGrams: 6000 }
    When method post
    Then status 200
    And match response.problems == [{ type: 'QUANTITY_MISMATCH', skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 948, cartonNo: null, trackingNo: null }]
    * def repacked = response.cartons.filter(x => x.status == 'PACKED')
    And match repacked == '#[79]'
    And match karate.distinct(response.cartons.map(x => x.cartonNo)) == '#[159]'
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'complete'
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PACKING_HAS_PROBLEMS'
    * call read('support/pack-cartons-rejected.feature') { shipmentId: '#(big.shipmentId)', body: { requestId: '#(newId())', cartonCount: 2, lines: [{ skuCode: '#(sku)', quantity: 12 }] }, status: 422, code: 'OUTBOUND_PACKING_QUANTITY_EXCEEDS_PICKED' }
    * call read('support/pack-cartons-rejected.feature') { shipmentId: '#(big.shipmentId)', body: { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: 'E2E-NOT-THIS-ONE', quantity: 1 }] }, status: 422, code: 'OUTBOUND_PACKING_SKU_NOT_PICKED' }

    # 最後一箱連物流單號一起填，數量就對了。
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: 12 }], weightGrams: 6000, trackingNo: '#(bigTrackingNo)' }
    When method post
    Then status 200
    And match response.problems == []
    And match response.lines == [{ skuCode: '#(sku)', pickedQuantity: 960, packedQuantity: 960 }]

    # 這家物流商每一箱要有自己的單號：另一箱不能填一樣的。改成別的單號與重量，紀錄留下改之前的值。
    * def other = repacked[0]
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons', other.cartonId, 'shipping-details'
    And request { trackingNo: '#(bigTrackingNo)', weightGrams: 6000 }
    When method put
    Then status 422
    And match response.code == 'OUTBOUND_PACKING_TRACKING_NO_NOT_SHAREABLE'
    * def otherTrackingNo = 'KARATE-' + newId()
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'cartons', other.cartonId, 'shipping-details'
    And request { trackingNo: '#(otherTrackingNo)', weightGrams: 6500 }
    When method put
    Then status 200
    And match response.cartons.filter(x => x.cartonId == other.cartonId)[0] contains { trackingNo: '#(otherTrackingNo)', weightGrams: 6500 }
    Given url outboundUrl
    And path 'cartons', other.cartonId, 'records'
    When method get
    Then status 200
    And match response == '#[2]'
    And match response[0] contains { type: 'PACKED', trackingNo: null, weightGrams: 6000, reason: null }
    And match response[1] contains { type: 'SHIPPING_DETAILS_CHANGED', trackingNoBefore: null, weightGramsBefore: 6000, trackingNo: '#(otherTrackingNo)', weightGrams: 6500 }
    * assert (response[1].userId != null) == signedIn
    Given url outboundUrl
    And path 'cartons', allCartonIds[0], 'records'
    When method get
    Then status 200
    And match response.map(x => x.type) == ['PACKED', 'REMOVED']
    And match response[1].reason == '忘了秤重，全部重包'

    # 另一張出貨單不能用同一個物流單號；用自己的單號就可以完成。
    Given url outboundUrl
    And path 'shipments', small.shipmentId, 'packing', 'start'
    When method post
    Then status 200
    * call read('support/pack-cartons-rejected.feature') { shipmentId: '#(small.shipmentId)', body: { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: 2 }], weightGrams: 800, trackingNo: '#(bigTrackingNo)' }, status: 409, code: 'OUTBOUND_PACKING_TRACKING_NO_USED_BY_ANOTHER_SHIPMENT' }
    Given url outboundUrl
    And path 'shipments', small.shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: 2 }], weightGrams: 800, trackingNo: '#("KARATE-" + newId())' }
    When method post
    Then status 200
    And match response.problems == []
    * def smallCartonId = response.cartons[0].cartonId
    Given url outboundUrl
    And path 'shipments', small.shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response contains { status: 'COMPLETED', shipmentStatus: 'PACKED' }

    # 完成第一張：重送沒有變化，完成後不能再改箱子。
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response contains { status: 'COMPLETED', shipmentStatus: 'PACKED' }
    * def completedAt = response.completedAt
    * assert (response.completedBy != null) == signedIn
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response.completedAt == completedAt
    * call read('support/pack-cartons-rejected.feature') { shipmentId: '#(big.shipmentId)', body: { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: 12 }] }, status: 409, code: 'OUTBOUND_PACKING_CLOSED' }
    Given url outboundUrl
    And path 'shipments', big.shipmentId, 'packing', 'carton-removals'
    And request { cartonIds: ['#(other.cartonId)'], reason: '想重包' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_PACKING_CLOSED'

    # 訂單看得到還在的 80 箱；紀錄上開始包裝與包裝完成各一筆，都有操作的人。包完的單不再出現在出貨清單。
    Given url fulfillmentUrl
    And path 'demo', 'orders', big.orderId, 'fulfillment'
    And retry until response.shipments[0].status == 'PACKED'
    When method get
    Then status 200
    And match response.shipments[0].cartons == '#[80]'
    And match each response.shipments[0].cartons contains { status: 'PACKED', lines: [{ skuCode: '#(sku)', quantity: 12 }] }
    And match response.shipments[0].cartons.filter(x => x.trackingNo == bigTrackingNo) == '#[1]'
    Given url fulfillmentUrl
    And path 'orders', big.orderId, 'records'
    And retry until response.filter(x => x.source == 'SHIPMENT' && x.type == 'PACKED').length == 1
    When method get
    Then status 200
    * def packingStarted = response.filter(x => x.source == 'SHIPMENT' && x.type == 'PACKING_STARTED')
    * def packed = response.filter(x => x.source == 'SHIPMENT' && x.type == 'PACKED')
    And match packingStarted == '#[1]'
    * assert (packingStarted[0].userId != null) == signedIn
    * assert (packed[0].userId != null) == signedIn
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    # 包好的單留在清單上等著排進班車。
    * def waitingForLoad = response.filter(x => x.shipmentId == big.shipmentId || x.shipmentId == small.shipmentId)
    And match waitingForLoad == '#[2]'
    And match each waitingForLoad contains { status: 'PACKED', loadId: null }

    # 包好的單取消：箱子跟著作廢並留下紀錄，倉庫人員把貨放回儲位。
    * call read('support/cancel-picked-order.feature') { orderId: '#(small.orderId)' }
    Given url outboundUrl
    And path 'shipments', small.shipmentId, 'packing'
    When method get
    Then status 200
    And match response contains { status: 'CANCELLED', stoppedByCancellation: true }
    And match response.cartons == '#[1]'
    And match response.cartons[0].status == 'CANCELLED'
    Given url outboundUrl
    And path 'cartons', smallCartonId, 'records'
    When method get
    Then status 200
    And match response.map(x => x.type) == ['PACKED', 'CANCELLED']
    And match response[1].userId == null
    Given url fulfillmentUrl
    And path 'demo', 'orders', small.orderId, 'fulfillment'
    When method get
    Then status 200
    And match response.shipments[0].cartons == '#[1]'
    And match response.shipments[0].cartons[0].status == 'CANCELLED'
    * call read('support/cancel-picked-order.feature') { orderId: '#(big.orderId)' }
    * def total = function(batches, field) { return batches.reduce((sum, x) => sum + x[field], 0) }
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    And retry until responseStatus == 200 && response.skus.some(x => x.sku == sku && total(x.batches, 'onHandQuantity') == 970 && total(x.batches, 'reservedQuantity') == 0)
    When method get
    Then status 200
