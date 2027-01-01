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
    # 這一格同一個商品有兩種效期：2099-06-30 的 3 件與 2099-12-31 的 5 件。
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
    * def early = work.pickTasks.filter(x => x.expiryDate == '2099-06-30')[0]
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

    # 沒有掃描、掃錯儲位、掃錯商品、數量太多、少了沒說原因、沒少卻說少了、沒有確認效期或效期不對，都當場擋下。
    * def scan = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 3, expiryConfirmed: true, confirmedExpiryDate: '2099-06-30' }
    * def rejected =
      """
      [
        { change: { scannedLocationId: null, scannedSkuCode: null }, status: 422, code: 'OUTBOUND_PICKING_SCAN_REQUIRED' },
        { change: { scannedLocationId: '#(isolationLocationId)' }, status: 422, code: 'OUTBOUND_PICKING_WRONG_LOCATION' },
        { change: { scannedSkuCode: 'E2E-NOT-THIS-ONE' }, status: 422, code: 'OUTBOUND_PICKING_WRONG_SKU' },
        { change: { quantity: 4 }, status: 422, code: 'OUTBOUND_PICKING_QUANTITY_MISMATCH' },
        { change: { quantity: 2 }, status: 422, code: 'OUTBOUND_PICKING_SHORTAGE_REASON_REQUIRED' },
        { change: { shortageReason: 'NOT_FOUND' }, status: 422, code: 'OUTBOUND_PICKING_NOTHING_SHORT' },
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

  # case-id: PCK-002
  Scenario: 揀貨時貨少了，先改從別格拿；別格也沒有就停下，補貨後同一張單只揀缺的數量
    # 第一格 5 件、第二格 2 件、第三格沒有貨；先拿第一格的。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-SHORT' : 'E2E-EVT-SHORT'
    * def placed = call read('support/place-order-awaiting-release.feature') { sku: '#(sku)', quantity: 4 }
    * def started = call read('support/start-picking.feature') { shipmentId: '#(placed.shipmentId)' }
    * def work = started.work
    And match work.pickTasks == '#[1]'
    And match work.pickTasks[0] contains { sourceLocationId: '#(locationId)', requestedQuantity: 4, shortageReason: null, shortageStatus: null }

    # 壞了 1 件：照實記下拿到 3 件，系統改派第二格的 1 件，單子不停。
    * def damaged = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 3, shortageReason: 'DAMAGED' }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(work.pickTasks[0].pickTaskId)', body: '#(damaged)' }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    And retry until response.work.pickTasks.length == 2
    When method get
    Then status 200
    And match response.work.status == 'IN_PROGRESS'
    And match response.work.pickTasks contains deep { pickedQuantity: 3, status: 'SHORT_PICKED', shortageReason: 'DAMAGED', shortageStatus: 'REASSIGNED' }
    * def elsewhere = response.work.pickTasks.filter(x => x.status == 'PENDING')[0]
    And match elsewhere contains { sourceLocationId: '#(secondLocationId)', requestedQuantity: 1 }

    # 第一格停用等複查，帳上的數量不變。
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 5, reservedQuantity: 3, awaitingRecount: true }

    # 還有貨可以揀時不能先停下。
    Given url outboundUrl
    And path 'picking-works', work.pickingWorkId, 'pause'
    And request { holdingPlace: '暫放架 3' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_PICKING_PICKS_REMAINING'

    # 第二格一件都找不到，不用掃商品；別格也沒有貨了，等補貨。重送不會再回報一次。
    * def notFound = { scannedLocationId: '#(secondLocationId)', quantity: 0, shortageReason: 'NOT_FOUND' }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(elsewhere.pickTaskId)', body: '#(notFound)' }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(elsewhere.pickTaskId)', body: '#(notFound)' }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    And retry until response.work.pickTasks.some(x => x.shortageStatus == 'WAITING_FOR_STOCK')
    When method get
    Then status 200
    And match response.work.pickTasks == '#[2]'

    # 停下來要說已揀的貨放在哪裡；停下後手上沒有工作。
    Given url outboundUrl
    And path 'picking-works', work.pickingWorkId, 'pause'
    And request {}
    When method post
    Then status 422
    And match response.code == 'OUTBOUND_PICKING_HOLDING_PLACE_REQUIRED'
    Given url outboundUrl
    And path 'picking-works', work.pickingWorkId, 'pause'
    And request { holdingPlace: '暫放架 3' }
    When method post
    Then status 200
    And match response == { pickingWorkId: '#(work.pickingWorkId)', changed: true }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response == { work: null }

    # 出貨清單標出缺幾件與貨放在哪裡；還不能包裝。
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response.filter(x => x.shipmentId == placed.shipmentId)[0] contains { status: 'PICKING', pickerId: null, shortUnitCount: 1, waitingForStock: true, holdingPlace: '暫放架 3' }
    Given url outboundUrl
    And path 'shipments', placed.shipmentId, 'packing', 'start'
    When method post
    Then status 409

    # 補貨放到第三格；同一張單回到待揀清單，只揀缺的 1 件。
    * def buildStockReceiptRequest = read('support/build-stock-receipt-request.js')
    Given url inventoryUrl
    And path 'stock-receipts'
    And request buildStockReceiptRequest({ receiptId: newId(), ownerId: ownerId, facilityId: facilityId, locationId: thirdLocationId, sku: sku, quantity: 1 })
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.some(x => x.shipmentId == placed.shipmentId && x.waitingForStock && x.shortUnitCount == 0)
    When method get
    Then status 200
    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    And match response.work contains { pickingWorkId: '#(work.pickingWorkId)', status: 'IN_PROGRESS', holdingPlace: '暫放架 3' }
    * def missing = response.work.pickTasks.filter(x => x.status == 'PENDING')
    And match missing == '#[1]'
    And match missing[0] contains { sourceLocationId: '#(thirdLocationId)', requestedQuantity: 1 }
    * def replenished = { scannedLocationId: '#(thirdLocationId)', scannedSkuCode: '#(sku)', quantity: 1 }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(missing[0].pickTaskId)', body: '#(replenished)' }

    # 揀齊後可以包裝；紀錄上看得出壞了、找不到、停下、接著揀。
    Given url fulfillmentUrl
    And path 'demo', 'orders', placed.orderId, 'fulfillment'
    And retry until response.shipments[0].status == 'PICKED'
    When method get
    Then status 200
    Given url fulfillmentUrl
    And path 'orders', placed.orderId, 'records'
    And retry until response.some(x => x.type == 'PICKED')
    When method get
    Then status 200
    * def steps = response.filter(x => ['PICK_DAMAGED', 'PICK_NOT_FOUND', 'PICKING_PAUSED', 'PICKING_RESUMED'].indexOf(x.type) >= 0)
    And match steps[*].type contains only ['PICK_DAMAGED', 'PICK_NOT_FOUND', 'PICKING_PAUSED', 'PICKING_RESUMED']
    And match steps.filter(x => x.type == 'PICKING_PAUSED')[0].reason == '暫放架 3'
    * assert steps.every(x => (x.userId != null) == signedIn)
    And match response.filter(x => x.type == 'PICK_SHORTAGE') == '#[2]'
    And match response.filter(x => x.type == 'LOCATIONS_REASSIGNED') == '#[2]'

  # case-id: PCK-003
  Scenario: 缺貨停下來的單仍然可以取消，放回的人看得到已揀的貨放在哪裡
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-SHORT-CANCEL' : 'E2E-EVT-SHORT-CANCEL'
    * def placed = call read('support/place-order-awaiting-release.feature') { sku: '#(sku)', quantity: 3 }
    * def started = call read('support/start-picking.feature') { shipmentId: '#(placed.shipmentId)' }
    * def short = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 2, shortageReason: 'NOT_FOUND' }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(started.work.pickTasks[0].pickTaskId)', body: '#(short)' }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    And retry until response.work.pickTasks[0].shortageStatus == 'WAITING_FOR_STOCK'
    When method get
    Then status 200
    Given url outboundUrl
    And path 'picking-works', started.work.pickingWorkId, 'pause'
    And request { holdingPlace: '暫放架 5' }
    When method post
    Then status 200

    Given url fulfillmentUrl
    And path 'orders', placed.orderId, 'cancellation-requests'
    And request { requestId: '#(newId())', requestedAt: '#(now())', reason: '客戶不想等' }
    When method post
    Then status 202
    Given url outboundUrl
    And path 'facilities', facilityId, 'putback-works'
    And retry until response.some(x => x.orderId == placed.orderId)
    When method get
    Then status 200
    * def putback = response.filter(x => x.orderId == placed.orderId)[0]
    And match putback contains { status: 'FINDING', holdingPlace: '暫放架 5' }
    And match putback.lines == '#[1]'
    And match putback.lines[0].pickedQuantity == 2
    * def found = call read('support/find-picked-goods.feature') { orderId: '#(placed.orderId)' }
    * call read('support/put-back-line.feature') found.lines

    # 放回後沒有任何保留，但那一格還在等複查，系統不自己扣掉找不到的 1 件。
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    And retry until response.skus.filter(x => x.sku == sku)[0].batches[0].reservedQuantity == 0
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 5, awaitingRecount: true }
    Given url fulfillmentUrl
    And path 'demo', 'orders', placed.orderId, 'fulfillment'
    And retry until response.order.status == 'CANCELLED' && response.stockOperation.operation.state == 'CANCELLED' && response.shipments[0].status == 'CANCELLED'
    When method get
    Then status 200

  # case-id: PCK-004
  Scenario: 複查差太多時要由另一個人確認；更正並解開後，等貨的單回到原本那一格接著揀
    # 那一格帳上 12 件；拿到 1 件後找不到其他的，停下來等。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-RECOUNT' : 'E2E-EVT-RECOUNT'
    * def placed = call read('support/place-order-awaiting-release.feature') { sku: '#(sku)', quantity: 4 }
    * def started = call read('support/start-picking.feature') { shipmentId: '#(placed.shipmentId)' }
    * def short = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 1, shortageReason: 'NOT_FOUND' }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(started.work.pickTasks[0].pickTaskId)', body: '#(short)' }
    Given url outboundUrl
    And path 'picking-works', 'current'
    And param facilityId = facilityId
    And retry until response.work.pickTasks[0].shortageStatus == 'WAITING_FOR_STOCK'
    When method get
    Then status 200
    Given url outboundUrl
    And path 'picking-works', started.work.pickingWorkId, 'pause'
    And request { holdingPlace: '暫放架 7' }
    When method post
    Then status 200

    # 清單寫明為什麼要複查，但不顯示帳上數量。
    * def found = call read('support/find-open-recount.feature') { sku: '#(sku)' }
    And match found.recount contains { locationId: '#(locationId)', expiryDates: ['2099-12-31'], counts: [] }
    And match found.recount.reports == '#[1]'
    And match found.recount.reports[0] contains { cause: 'NOT_FOUND', quantity: 3 }
    * assert (found.recount.reports[0].reportedBy != null) == signedIn

    # 漏填一種效期就拒絕。
    * def recountId = found.recount.recountId
    Given url inventoryUrl
    And path 'recounts', recountId, 'counts'
    And request { countId: '#(newId())', shelfVersion: '#(found.recount.shelfVersion)', lines: [] }
    When method post
    Then status 400

    # 已經揀走的 1 件不算在架上，所以是和 11 件比；差 7 件，先不更正。
    * def countId = newId()
    Given url inventoryUrl
    And path 'recounts', recountId, 'counts'
    And request { countId: '#(countId)', shelfVersion: '#(found.recount.shelfVersion)', lines: [{ expiryDate: '2099-12-31', goodQuantity: 4, damagedQuantity: 0 }], note: '翻遍整格只有 4 件' }
    When method post
    Then status 200
    And match response contains { status: 'AWAITING_CONFIRMATION', confirmationRequired: true }
    And match response.lines[0] contains { shelfQuantity: 11, difference: -7 }
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 12, awaitingRecount: true }

    # 沒有登入的部署分不出是誰，只能要求多確認一次。
    * if (signedIn) karate.call('support/confirm-count.feature', { recountId: recountId, countId: countId, confirmedBy: null, expectedStatus: 422 })
    * call read('support/confirm-count.feature') { recountId: '#(recountId)', countId: '#(countId)', confirmedBy: '#(anotherAccessToken)', expectedStatus: 200 }

    # 更正並解開後，缺的 3 件直接改從這一格拿，同一張單回到待揀清單。
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.some(x => x.shipmentId == placed.shipmentId && x.waitingForStock && x.shortUnitCount == 0)
    When method get
    Then status 200
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 5, reservedQuantity: 4, awaitingRecount: false }
    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    And match response.work contains { pickingWorkId: '#(started.work.pickingWorkId)', holdingPlace: '暫放架 7' }
    * def missing = response.work.pickTasks.filter(x => x.status == 'PENDING')
    And match missing == '#[1]'
    And match missing[0] contains { sourceLocationId: '#(locationId)', requestedQuantity: 3 }
    * def rest = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 3 }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(missing[0].pickTaskId)', body: '#(rest)' }
    Given url fulfillmentUrl
    And path 'demo', 'orders', placed.orderId, 'fulfillment'
    And retry until response.shipments[0].status == 'PICKED'
    When method get
    Then status 200

    Given url inventoryUrl
    And path 'stock-records'
    And param facilityId = facilityId
    And param limit = 200
    When method get
    Then status 200
    * def corrected = karate.filter(response, x => x.changes[0].sku == sku)
    And match corrected[*].type == ['RECOUNTED']
    And match corrected[0] contains { referenceId: '#(countId)', reason: '翻遍整格只有 4 件' }
    And match corrected[0].changes[0] contains { onHandBefore: 12, onHandAfter: 5 }

  # case-id: PCK-005
  Scenario: 取消的訂單有貨找不到或放不回去時，原來的儲位列入複查並寫明原因，數過才更正庫存
    # 帳上 10 件；已經揀走 4 件才取消。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-UNRETURNED' : 'E2E-EVT-UNRETURNED'
    * def placed = call read('support/place-order-awaiting-release.feature') { sku: '#(sku)', quantity: 4 }
    * def started = call read('support/start-picking.feature') { shipmentId: '#(placed.shipmentId)' }
    * def task = started.work.pickTasks[0]
    * def all = { scannedLocationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 4 }
    * call read('support/confirm-pick.feature') { pickTaskId: '#(task.pickTaskId)', body: '#(all)' }
    Given url fulfillmentUrl
    And path 'orders', placed.orderId, 'cancellation-requests'
    And request { requestId: '#(newId())', requestedAt: '#(now())', reason: '客戶不要了' }
    When method post
    Then status 202

    # 只找到 3 件，寫明原因。
    Given url outboundUrl
    And path 'facilities', facilityId, 'putback-works'
    And retry until response.some(x => x.orderId == placed.orderId)
    When method get
    Then status 200
    * def putbackWork = response.filter(x => x.orderId == placed.orderId)[0]
    Given url outboundUrl
    And path 'putback-works', putbackWork.putbackWorkId, 'found'
    And request { lines: [{ pickTaskId: '#(task.pickTaskId)', quantity: 3, reason: '找遍了少一件' }] }
    When method post
    Then status 200

    # 原來的儲位停用等複查；少的那 1 件不再占住，帳上也還沒扣。
    * def found = call read('support/find-open-recount.feature') { sku: '#(sku)' }
    And match found.recount.locationId == locationId
    And match found.recount.reports == '#[1]'
    And match found.recount.reports[0] contains { cause: 'UNRETURNED', quantity: 1, reason: '找遍了少一件' }
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 10, reservedQuantity: 3, awaitingRecount: true }

    # 放回 2 件，最後 1 件壞了放不回去；重送只算一次，加在同一筆複查。
    Given url outboundUrl
    And path 'putback-works', putbackWork.putbackWorkId, 'putbacks'
    And request { putbackId: '#(newId())', pickTaskId: '#(task.pickTaskId)', locationId: '#(locationId)', scannedSkuCode: '#(sku)', quantity: 2 }
    When method post
    Then status 200
    * def damaged = { reportId: '#(newId())', pickTaskId: '#(task.pickTaskId)', quantity: 1, reason: '外盒破了' }
    Given url outboundUrl
    And path 'putback-works', putbackWork.putbackWorkId, 'unreturned-goods'
    And request damaged
    When method post
    Then status 200
    And match response.status == 'COMPLETED'
    Given url outboundUrl
    And path 'putback-works', putbackWork.putbackWorkId, 'unreturned-goods'
    And request damaged
    When method post
    Then status 200
    Given url inventoryUrl
    And path 'recounts'
    And param facilityId = facilityId
    And retry until response.some(x => x.recountId == found.recount.recountId && x.reports.length == 2)
    When method get
    Then status 200
    * def recount = response.filter(x => x.recountId == found.recount.recountId)[0]
    And match recount.reports[*].reason contains only ['找遍了少一件', '外盒破了']

    # 架上數到 8 件：只差沒放回的 2 件，數的人自己確認，庫存才更正。
    Given url inventoryUrl
    And path 'recounts', recount.recountId, 'counts'
    And request { countId: '#(newId())', shelfVersion: '#(recount.shelfVersion)', lines: [{ expiryDate: '2099-12-31', goodQuantity: 8, damagedQuantity: 0 }] }
    When method post
    Then status 200
    And match response.status == 'APPLIED'
    And match response.lines[0] contains { shelfQuantity: 10, difference: -2 }
    Given url inventoryUrl
    And path 'stock-quants'
    And param ownerId = ownerId
    And param locationId = locationId
    When method get
    Then status 200
    And match response.skus.filter(x => x.sku == sku)[0].batches[0] contains { onHandQuantity: 8, reservedQuantity: 0, awaitingRecount: false }
    Given url fulfillmentUrl
    And path 'orders', placed.orderId, 'records'
    When method get
    Then status 200
    And match response.filter(x => x.type == 'UNRETURNED') == '#[2]'

  # case-id: PCK-006
  Scenario: 要求比較新鮮的訂單只拿夠新鮮的貨，不擋後面收得下舊貨的訂單；要求在收單時固定
    # 編碼每次不同，重跑時不會和上次建立的商品重複。訂單的出貨期限是 2099-01-01。
    * def sku = 'FRESH-' + orchestrationMode + '-' + newId().substring(0, 8)
    * def productCode = 'P-' + sku
    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products'
    And request { productCode: '#(productCode)', name: '鮮奶', temperatureZone: 'AMBIENT', hasExpiryDate: true, minRemainingDays: 30, skus: [{ skuCode: '#(sku)', specName: '一瓶', weightGram: 1000 }] }
    When method post
    Then status 200
    And match response contains { hasExpiryDate: true, minRemainingDays: 30 }

    # 出貨那天只剩 19 天的貨 10 件。
    * call read('support/receive-stock-expiring.feature') { expiryDate: '2099-01-20', quantity: 10 }

    # 今天只剩 10 天的貨 2 件：列在快到期清單；其他批不在裡面。日期照台北時間（UTC+8）算。
    * def nearExpiry = new Date(Date.now() + (10 * 24 + 8) * 3600000).toISOString().substring(0, 10)
    * call read('support/receive-stock-expiring.feature') { expiryDate: '#(nearExpiry)', quantity: 2 }
    Given url inventoryUrl
    And path 'short-dated-stock'
    And param ownerId = ownerId
    When method get
    Then status 200
    * def listed = karate.filter(response, function(stock){ return stock.sku == sku })
    And match listed == '#[1]'
    And match listed[0] contains { expiryDate: '#(nearExpiry)', remainingDays: 10, minRemainingDays: 30, onHandQuantity: 2, reservedQuantity: 0 }

    # 第一張照商品設定，要剩 30 天：等貨。第二張自己指定 0 天：不用等第一張。
    * def strict = call read('support/place-order-with-remaining-days.feature') { line: { skuCode: '#(sku)', quantity: 4 }, operationState: 'CONFIRMED' }
    And match strict.placed.lines == [{ lineNo: 1, skuCode: '#(sku)', quantity: 4, minRemainingDays: 30, status: 'PENDING' }]
    * def loose = call read('support/place-order-with-remaining-days.feature') { line: { skuCode: '#(sku)', quantity: 3, minRemainingDays: 0 }, operationState: 'RESERVED' }
    And match loose.placed.lines[0].minRemainingDays == 0

    # 之後改商品設定，已經收下的訂單不變；修改留下紀錄。
    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', productCode
    And request { name: '鮮奶', temperatureZone: 'AMBIENT', hasExpiryDate: true, minRemainingDays: 7, reason: '通路改要求' }
    When method put
    Then status 200
    Given url logisticsDataUrl
    And path 'owners', ownerId, 'products', productCode, 'records'
    When method get
    Then status 200
    And match response[0] contains { reason: '通路改要求', changes: [{ field: 'MIN_REMAINING_DAYS', before: '30', after: '7' }] }
    Given url fulfillmentUrl
    And path 'demo', 'orders', strict.orderId, 'fulfillment'
    When method get
    Then status 200
    And match response.order.lines[0].minRemainingDays == 30
    And match response.stockOperation.operation.state == 'CONFIRMED'
    And match response.stockOperation.moves[0].minRemainingDays == 30

    # 到了夠新鮮的貨，第一張才保留；決定儲位時拿的是新鮮的那一批。
    * call read('support/receive-stock-expiring.feature') { expiryDate: '2099-06-30', quantity: 4 }
    Given url fulfillmentUrl
    And path 'demo', 'orders', strict.orderId, 'fulfillment'
    And retry until response.shipments.length == 1 && response.shipments[0].status == 'CREATED' && response.stockOperation.operation.state == 'RESERVED'
    When method get
    Then status 200
    * def waveId = newId()
    Given url outboundUrl
    And path 'waves'
    And request { waveId: '#(waveId)', facilityId: '#(facilityId)', shipmentIds: ['#(response.shipments[0].shipmentId)'] }
    When method post
    Then status 200
    * def released = call read('support/await-shipment.feature') { orderId: '#(strict.orderId)', shipmentStatus: 'RELEASED', waveId: '#(waveId)', operationState: 'ASSIGNED' }
    And match released.response.stockOperation.moves[0].batches == '#[1]'
    And match released.response.stockOperation.moves[0].batches[0] contains { expiryDate: '2099-06-30', quantity: 4 }

    * call read('support/cancel-order.feature') { orderId: '#(strict.orderId)' }
    * call read('support/cancel-order.feature') { orderId: '#(loose.orderId)' }
