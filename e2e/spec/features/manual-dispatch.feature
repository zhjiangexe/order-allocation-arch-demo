# 業務規格：e2e/biz-bdd/features/manual-dispatch.feature
@dispatch
Feature: 兩種模式的人員派工
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  runner 以關閉倉庫模擬的設定啟動，出貨單停在待放行，由情境呼叫派工的入口。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-DISPATCH' : 'E2E-EVT-DISPATCH'

  # case-id: DSP-001
  Scenario: 人員放行、調到最前面、收回再放行，每一步都留下是誰做的與原因
    * def placed = call read('support/place-order-awaiting-release.feature') [{ sku: '#(sku)', quantity: 2 }, { sku: '#(sku)', quantity: 3 }, { sku: '#(sku)', quantity: 4 }]
    * def orderIds = placed.map(x => x.orderId)
    * def shipmentIds = placed.map(x => x.shipmentId)
    # 三張都只答應了數量，還沒有決定從哪個儲位拿。
    * call read('support/assert-committable-stock.feature') { sku: '#(sku)', reservedWithoutLocation: 9, committable: 21 }

    # 沒有人放行，出貨單就停在待放行；清單依建立順序排列。
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And param ownerId = ownerId
    When method get
    Then status 200
    * def mine = response.filter(x => shipmentIds.indexOf(x.shipmentId) >= 0)
    And match mine.map(x => x.shipmentId) == shipmentIds
    # 出貨單自己記著貨主單號，畫面不必再向訂單查。
    And match mine.map(x => x.externalOrderNo) == placed.map(x => x.externalOrderNo)
    # 怎麼送也是建立時從訂單記下的；兩種模式走同一條路。
    And match each mine contains { deliveryMethod: 'CARRIER', carrierId: '#(carrierId)' }
    And match each mine contains { status: 'CREATED', waveId: null, expeditedAt: null, pickingWorkReady: false }
    And match mine[2] contains { lineCount: 1, unitCount: 4 }

    # 調到最前面要填原因。
    Given url outboundUrl
    And path 'shipments', shipmentIds[2], 'expedite'
    And request { reason: ' ' }
    When method post
    Then status 400

    Given url outboundUrl
    And path 'shipments', shipmentIds[2], 'expedite'
    And request { reason: '客戶催貨' }
    When method post
    Then status 200
    And match response == { shipmentId: '#(shipmentIds[2])', changed: true }

    # 重送不會再調一次，也不會多一筆紀錄。
    Given url outboundUrl
    And path 'shipments', shipmentIds[2], 'expedite'
    And request { reason: '客戶催貨' }
    When method post
    Then status 200
    And match response.changed == false

    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    * def mine = response.filter(x => shipmentIds.indexOf(x.shipmentId) >= 0)
    And match mine.map(x => x.shipmentId) == [ '#(shipmentIds[2])', '#(shipmentIds[0])', '#(shipmentIds[1])' ]
    And match mine[0].expeditedAt == '#string'

    # 條件與實際的單不符時不能放行：波次記下的條件必須是真的。
    * def wrongSelection = { waveId: '#(newId())', facilityId: '#(facilityId)', dispatchByCutoff: '2000-01-01T00:00:00Z', shipmentIds: '#(shipmentIds)' }
    Given url outboundUrl
    And path 'waves'
    And request wrongSelection
    When method post
    Then status 400

    # 一次放行三張，三張屬於同一個波次。
    * def waveId = newId()
    * def wave = { waveId: '#(waveId)', facilityId: '#(facilityId)', ownerId: '#(ownerId)', dispatchByCutoff: '2099-01-01T23:59:59Z', shipmentIds: '#(shipmentIds)' }
    Given url outboundUrl
    And path 'waves'
    And request wave
    When method post
    Then status 200
    And match response.waveId == waveId
    And match response.releasedShipmentIds contains only shipmentIds
    And match response.skippedShipmentIds == []

    # 同一個波次重送，回傳第一次的結果，不會再放行一次。
    Given url outboundUrl
    And path 'waves'
    And request wave
    When method post
    Then status 200
    And match response.releasedShipmentIds contains only shipmentIds
    And match response.skippedShipmentIds == []

    # 放行後系統決定儲位，倉庫可以開始揀。
    * call read('support/await-shipment.feature') [{ orderId: '#(orderIds[0])', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }, { orderId: '#(orderIds[1])', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }, { orderId: '#(orderIds[2])', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }]
    * call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 30, reserved: 9, available: 21 }
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.filter(x => shipmentIds.indexOf(x.shipmentId) >= 0 && x.status == 'RELEASED' && x.pickingWorkReady).length == 3
    When method get
    Then status 200

    # 已經放行的單不能再放行一次。
    * def again = { waveId: '#(newId())', facilityId: '#(facilityId)', shipmentIds: '#(shipmentIds)' }
    Given url outboundUrl
    And path 'waves'
    And request again
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_WAVE_NO_RELEASABLE_SHIPMENT'

    # 收回要填原因。
    Given url outboundUrl
    And path 'shipments', shipmentIds[0], 'unrelease'
    And request { reason: '' }
    When method post
    Then status 400

    Given url outboundUrl
    And path 'shipments', shipmentIds[0], 'unrelease'
    And request { reason: '客戶要改地址' }
    When method post
    Then status 200
    And match response == { shipmentId: '#(shipmentIds[0])', changed: true }

    # 收回的那一張回到待放行：儲位取消，數量仍然保留給這張訂單。另外兩張不受影響。
    * def unreleased = call read('support/await-shipment.feature') { orderId: '#(orderIds[0])', shipmentStatus: 'CREATED', waveId: null, operationState: 'RESERVED' }
    And match unreleased.response.order.status == 'ALLOCATED'
    And match unreleased.response.stockOperation.moves[0] contains { state: 'RESERVED', batches: '#[0]' }
    * call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 30, reserved: 7, available: 23 }
    * call read('support/assert-committable-stock.feature') { sku: '#(sku)', reservedWithoutLocation: 2, committable: 21 }
    * call read('support/await-shipment.feature') [{ orderId: '#(orderIds[1])', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }, { orderId: '#(orderIds[2])', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }]

    # 已經不是已放行，重送不會再收回一次。
    Given url outboundUrl
    And path 'shipments', shipmentIds[0], 'unrelease'
    And request { reason: '客戶要改地址' }
    When method post
    Then status 200
    And match response.changed == false

    # 收回的單可以再放行，屬於新的波次。
    * def secondWaveId = newId()
    * def secondWave = { waveId: '#(secondWaveId)', facilityId: '#(facilityId)', shipmentIds: ['#(shipmentIds[0])'] }
    Given url outboundUrl
    And path 'waves'
    And request secondWave
    When method post
    Then status 200
    And match response == { waveId: '#(secondWaveId)', releasedShipmentIds: ['#(shipmentIds[0])'], skippedShipmentIds: [] }
    * call read('support/await-shipment.feature') { orderId: '#(orderIds[0])', shipmentStatus: 'RELEASED', waveId: '#(secondWaveId)', operationState: 'ASSIGNED' }
    * call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 30, reserved: 9, available: 21 }

    # 每一步都留下一筆紀錄，由新到舊。人做的有操作的人；收回與調到最前面有原因。
    Given url fulfillmentUrl
    And path 'orders', orderIds[0], 'records'
    And retry until response.length == 9
    When method get
    Then status 200
    * def steps = response.map(x => x.source + '/' + x.type)
    And match steps == ['STOCK/LOCATIONS_ASSIGNED', 'SHIPMENT/RELEASED', 'STOCK/LOCATIONS_UNASSIGNED', 'SHIPMENT/UNRELEASED', 'STOCK/LOCATIONS_ASSIGNED', 'SHIPMENT/RELEASED', 'SHIPMENT/CREATED', 'STOCK/RESERVED', 'ORDER/PLACED']
    And match response[3].reason == '客戶要改地址'
    * assert (response[1].userId != null) == signedIn
    * assert (response[3].userId != null) == signedIn
    * assert (response[5].userId != null) == signedIn
    * assert response[2].userId == null

    Given url fulfillmentUrl
    And path 'orders', orderIds[2], 'records'
    When method get
    Then status 200
    * def expedited = response.filter(x => x.source == 'SHIPMENT' && x.type == 'EXPEDITED')
    And match expedited == '#[1]'
    And match expedited[0].reason == '客戶催貨'
    * assert (expedited[0].userId != null) == signedIn

    # 已放行、還沒開始揀的單可以直接取消，庫存全部還回來。
    * call read('support/cancel-order.feature') [{ orderId: '#(orderIds[0])' }, { orderId: '#(orderIds[1])' }, { orderId: '#(orderIds[2])' }]
    * call read('support/assert-stock-balance.feature') { sku: '#(sku)', onHand: 30, reserved: 0, available: 30 }
