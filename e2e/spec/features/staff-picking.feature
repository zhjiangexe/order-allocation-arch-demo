# 業務規格：e2e/biz-bdd/features/staff-picking.feature
@picking
Feature: 兩種模式的人員揀貨
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  倉庫模擬預設關閉，放行後由情境呼叫揀貨的入口。
  沒有登入功能的部署分不出是誰在揀；兩個人不會領到同一張由整合測試驗證。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-PICK' : 'E2E-EVT-PICK'

  # case-id: PCK-001
  Scenario: 人員領單後掃描確認每一筆，揀完留下是誰揀的；訂單取消後不能再揀，貨全部放回
    # 這一格同一個商品有兩種效期：2098-12-31 的 3 件與 2099-12-31 的 5 件。
    * def placed = call read('support/place-order-awaiting-release.feature') [{ sku: '#(sku)', quantity: 5 }, { sku: '#(sku)', quantity: 1 }]
    * def orderIds = placed.map(x => x.orderId)
    * def shipmentIds = placed.map(x => x.shipmentId)

    # 兩張都調到最前面：先調的先領，也不受其他情境留下的單影響。
    Given url outboundUrl
    And path 'shipments', shipmentIds[0], 'expedite'
    And request { reason: '揀貨情境第一張' }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments', shipmentIds[1], 'expedite'
    And request { reason: '揀貨情境第二張' }
    When method post
    Then status 200

    # 依序放行，第一張先決定儲位：先到期的 3 件加上 2 件；第二張拿 1 件。
    * def firstWaveId = newId()
    Given url outboundUrl
    And path 'waves'
    And request { waveId: '#(firstWaveId)', facilityId: '#(facilityId)', shipmentIds: ['#(shipmentIds[0])'] }
    When method post
    Then status 200
    * call read('support/await-shipment.feature') { orderId: '#(orderIds[0])', shipmentStatus: 'RELEASED', waveId: '#(firstWaveId)', operationState: 'ASSIGNED' }
    * def secondWaveId = newId()
    Given url outboundUrl
    And path 'waves'
    And request { waveId: '#(secondWaveId)', facilityId: '#(facilityId)', shipmentIds: ['#(shipmentIds[1])'] }
    When method post
    Then status 200
    * call read('support/await-shipment.feature') { orderId: '#(orderIds[1])', shipmentStatus: 'RELEASED', waveId: '#(secondWaveId)', operationState: 'ASSIGNED' }
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.filter(x => shipmentIds.indexOf(x.shipmentId) >= 0 && x.status == 'RELEASED' && x.pickingWorkReady).length == 2
    When method get
    Then status 200

    # 還沒領單時手上沒有工作。
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response == { work: null }

    # 按開始，領到排最前面的第一張。
    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    * def work = response.work
    And match work contains { shipmentId: '#(shipmentIds[0])', orderId: '#(orderIds[0])', externalOrderNo: '#(placed[0].externalOrderNo)', status: 'IN_PROGRESS', stoppedByCancellation: false }
    And match work.startedAt == '#string'
    * assert (work.pickerId != null) == signedIn
    And match work.pickTasks == '#[2]'
    And match each work.pickTasks contains { skuCode: '#(sku)', sourceLocationId: '#(locationId)', mixedExpiry: true, status: 'PENDING', pickedBy: null }
    * def early = work.pickTasks.filter(x => x.expiryDate == '2098-12-31')[0]
    * def late = work.pickTasks.filter(x => x.expiryDate == '2099-12-31')[0]
    And match early.requestedQuantity == 3
    And match late.requestedQuantity == 2

    # 再按一次或重新整理，拿到的是同一張，不會多領。
    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    And match response.work.pickingWorkId == work.pickingWorkId
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response.work.pickingWorkId == work.pickingWorkId

    # 出貨清單看得到這張單正在揀與進度；開始揀以後不能收回。
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    * def mine = response.filter(x => shipmentIds.indexOf(x.shipmentId) >= 0)
    And match mine[0] contains { shipmentId: '#(shipmentIds[0])', status: 'PICKING', pickingWorkId: '#(work.pickingWorkId)', pickTaskCount: 2, confirmedPickTaskCount: 0 }
    And match mine[1] contains { shipmentId: '#(shipmentIds[1])', status: 'RELEASED', pickerId: null }
    Given url outboundUrl
    And path 'shipments', shipmentIds[0], 'unrelease'
    And request { reason: '客戶要改地址' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_SHIPMENT_NOT_AWAITING_PICKING'

    # 沒有掃描、掃錯儲位、掃錯商品、數量不符、沒有確認效期或效期不對，都當場擋下。
    * def scan = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 3, expiryConfirmed: true, confirmedExpiryDate: '2098-12-31' }
    * def rejected =
      """
      [
        { change: { scannedLocationId: null, scannedSkuCode: null }, status: 422, code: 'OUTBOUND_PICKING_SCAN_REQUIRED' },
        { change: { scannedLocationId: '#(isolationLocationId)' }, status: 422, code: 'OUTBOUND_PICKING_WRONG_LOCATION' },
        { change: { scannedSkuCode: 'E2E-NOT-THIS-ONE' }, status: 422, code: 'OUTBOUND_PICKING_WRONG_SKU' },
        { change: { quantity: 2 }, status: 422, code: 'OUTBOUND_PICKING_QUANTITY_MISMATCH' },
        { change: { expiryConfirmed: false }, status: 422, code: 'OUTBOUND_PICKING_EXPIRY_NOT_CONFIRMED' },
        { change: { confirmedExpiryDate: '2099-12-31' }, status: 422, code: 'OUTBOUND_PICKING_EXPIRY_NOT_CONFIRMED' }
      ]
      """
    * def attempts = rejected.map(x => ({ pickTaskId: early.pickTaskId, body: karate.merge(scan, x.change), status: x.status, code: x.code }))
    * call read('support/confirm-pick-rejected.feature') attempts

    # 掃對了才確認；重送同一筆不會再算一次。
    Given url outboundUrl
    And path 'pick-tasks', early.pickTaskId, 'confirm'
    And request scan
    When method post
    Then status 200
    And match response.status == 'IN_PROGRESS'
    * def confirmed = response.pickTasks.filter(x => x.pickTaskId == early.pickTaskId)[0]
    And match confirmed contains { status: 'PICKED', pickedQuantity: 3, unscannableReason: null }
    * assert (confirmed.pickedBy != null) == signedIn
    Given url outboundUrl
    And path 'pick-tasks', early.pickTaskId, 'confirm'
    And request scan
    When method post
    Then status 200
    And match response.pickTasks.filter(x => x.status == 'PICKED') == '#[1]'
    And match response.pickTasks.filter(x => x.pickTaskId == early.pickTaskId)[0].confirmedAt == confirmed.confirmedAt

    # 掃不了要寫原因；寫了原因就不必掃，但效期仍然要確認。
    * def manual = { quantity: 2, expiryConfirmed: true, confirmedExpiryDate: '2099-12-31' }
    * call read('support/confirm-pick-rejected.feature') { pickTaskId: '#(late.pickTaskId)', body: '#(karate.merge(manual, { unscannableReason: " " }))', status: 400, code: null }
    Given url outboundUrl
    And path 'pick-tasks', late.pickTaskId, 'confirm'
    And request karate.merge(manual, { unscannableReason: '標籤破損' })
    When method post
    Then status 200
    And match response.status == 'COMPLETED'
    And match response.pickTasks.filter(x => x.pickTaskId == late.pickTaskId)[0] contains { status: 'PICKED', pickedQuantity: 2, unscannableReason: '標籤破損' }

    # 整張揀完，出貨單變成已揀貨；紀錄上開始揀貨與揀貨完成各一筆，都有操作的人。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderIds[0], 'fulfillment'
    And retry until response.shipments[0].status == 'PICKED'
    When method get
    Then status 200
    Given url fulfillmentUrl
    And path 'orders', orderIds[0], 'records'
    And retry until response.filter(x => x.source == 'SHIPMENT' && x.type == 'PICKED').length == 1
    When method get
    Then status 200
    * def started = response.filter(x => x.source == 'SHIPMENT' && x.type == 'PICKING_STARTED')
    * def finished = response.filter(x => x.source == 'SHIPMENT' && x.type == 'PICKED')
    And match started == '#[1]'
    * assert (started[0].userId != null) == signedIn
    * assert (finished[0].userId != null) == signedIn

    # 手上沒有工作了；再按開始，領到第二張。
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response == { work: null }
    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    * def second = response.work
    And match second contains { shipmentId: '#(shipmentIds[1])', status: 'IN_PROGRESS' }
    And match second.pickTasks == '#[1]'
    And match second.pickTasks[0] contains { requestedQuantity: 1, expiryDate: '2099-12-31' }

    # 接手要填原因；本來就在自己手上時沒有改變。找不到的工作回 404。
    Given url outboundUrl
    And path 'picking-works', second.pickingWorkId, 'takeover'
    And request { reason: ' ' }
    When method post
    Then status 400
    Given url outboundUrl
    And path 'picking-works', second.pickingWorkId, 'takeover'
    And request { reason: '原本的人下班了' }
    When method post
    Then status 200
    And match response == { pickingWorkId: '#(second.pickingWorkId)', changed: false }
    Given url outboundUrl
    And path 'picking-works', newId(), 'takeover'
    And request { reason: '原本的人下班了' }
    When method post
    Then status 404

    # 揀到一半訂單取消：不能再確認，手上也不再有這張單。
    * call read('support/cancel-order.feature') { orderId: '#(orderIds[1])' }
    * call read('support/confirm-pick-rejected.feature') { pickTaskId: '#(second.pickTasks[0].pickTaskId)', body: { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 1, expiryConfirmed: true, confirmedExpiryDate: '2099-12-31' }, status: 409, code: 'OUTBOUND_PICKING_STOPPED_BY_CANCELLATION' }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response == { work: null }

    # 已經揀好的單取消後，訂單停在取消中，等人找到貨；還沒找到不能放回。
    Given url fulfillmentUrl
    And path 'orders', orderIds[0], 'cancellation-requests'
    And request { requestId: '#(newId())', requestedAt: '#(now())', reason: '客戶買錯了' }
    When method post
    Then status 202
    Given url outboundUrl
    And path 'facilities', facilityId, 'putback-works'
    And retry until response.filter(x => x.orderId == orderIds[0]).length == 1
    When method get
    Then status 200
    # 第二張一件都沒拿，不會出現在這裡。
    And match response[*].orderId !contains orderIds[1]
    * def putback = response.filter(x => x.orderId == orderIds[0])[0]
    And match putback contains { shipmentId: '#(shipmentIds[0])', status: 'FINDING', cancellationReason: '客戶買錯了', cartons: [] }
    And match putback.lines == '#[2]'
    And match each putback.lines contains { skuCode: '#(sku)', sourceLocationId: '#(locationId)', foundQuantity: null, putBackQuantity: 0 }
    * assert (putback.lines[0].pickedBy != null) == signedIn
    * def firstPutback = { putbackId: '#(newId())', pickTaskId: '#(early.pickTaskId)', locationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 3 }
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request firstPutback
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_PUTBACK_GOODS_NOT_FOUND_YET'
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'found'
    And request { lines: [{ pickTaskId: '#(early.pickTaskId)', quantity: 2 }, { pickTaskId: '#(late.pickTaskId)', quantity: 2 }] }
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PUTBACK_REASON_REQUIRED'
    * call read('support/find-picked-goods.feature') { orderId: '#(orderIds[0])' }

    # 找到貨後訂單取消完成，但貨還沒回到儲位，5 件繼續占住。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderIds[0], 'fulfillment'
    And retry until response.order.status == 'CANCELLED' && response.stockOperation.operation.state == 'CANCELLED' && response.shipments[0].status == 'CANCELLED'
    When method get
    Then status 200
    * def total = function(batches, field) { return batches.reduce((sum, x) => sum + x[field], 0) }
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    * def held = response.skus.filter(x => x.sku == sku)[0]
    * assert total(held.batches, 'onHandQuantity') == 8
    * assert total(held.batches, 'reservedQuantity') == 5

    # 別座倉庫的儲位、別的商品都擋下；放回後重送同一筆不會再算一次。
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request karate.merge(firstPutback, { locationId: isolationLocationId })
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PUTBACK_LOCATION_NOT_IN_FACILITY'
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request karate.merge(firstPutback, { scannedSkuCode: 'E2E-NOT-THIS-ONE' })
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PUTBACK_WRONG_SKU'
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request firstPutback
    When method post
    Then status 200
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request firstPutback
    When method post
    Then status 200
    And match response.status == 'PUTTING_BACK'
    And match response.lines.filter(x => x.pickTaskId == early.pickTaskId)[0].putBackQuantity == 3
    Given url outboundUrl
    And path 'putback-works', putback.putbackWorkId, 'putbacks'
    And request { putbackId: '#(newId())', pickTaskId: '#(late.pickTaskId)', locationId: '#(locationId)', quantity: 2, unscannableReason: '標籤破損' }
    When method post
    Then status 200
    And match response.status == 'COMPLETED'

    # 全部放回後不再列出，兩種效期的庫存都沒有任何保留。
    Given url outboundUrl
    And path 'facilities', facilityId, 'putback-works'
    When method get
    Then status 200
    And match response[*].orderId !contains orderIds[0]
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    And retry until responseStatus == 200 && response.skus.some(x => x.sku == sku && total(x.batches, 'onHandQuantity') == 8 && total(x.batches, 'reservedQuantity') == 0)
    When method get
    Then status 200
    Given url fulfillmentUrl
    And path 'orders', orderIds[0], 'records'
    And retry until response.filter(x => x.source == 'STOCK' && x.type == 'PUT_BACK').length == 2
    When method get
    Then status 200
    * assert response.filter(x => x.source == 'STOCK' && x.type == 'PUT_BACK').every(x => (x.userId != null) == signedIn)
    * def putbackRecords = response.filter(x => x.type == 'CANCELLATION_STARTED' || x.type == 'GOODS_FOUND' || x.type == 'GOODS_PUT_BACK' || x.type == 'HELD_FOR_PUTBACK')
    And match putbackRecords == '#[4]'
    * assert (putbackRecords.filter(x => x.type == 'GOODS_FOUND')[0].userId != null) == signedIn
