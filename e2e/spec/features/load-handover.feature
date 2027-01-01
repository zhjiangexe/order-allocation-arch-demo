# 業務規格：e2e/biz-bdd/features/load-handover.feature
@handover
Feature: 兩種模式的上車與交接
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  倉庫模擬預設關閉，由情境放行、揀貨、包裝、集貨、上車與交接。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-HANDOVER' : 'E2E-EVT-HANDOVER'

  # case-id: LOAD-003
  Scenario: 少一箱的單整張等下一班，另一張正常交接；確認交接後庫存才減少，重送不會扣兩次
    * def load = call read('support/open-load.feature')
    * def nextLoad = call read('support/open-load.feature')
    * def complete = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 2 }
    * def incomplete = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 2 }
    * call read('support/add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(complete.shipmentId)' }
    * call read('support/add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(incomplete.shipmentId)' }
    * def completeCartons = call read('support/pack-in-cartons.feature') { shipmentId: '#(complete.shipmentId)', cartonCount: 2 }
    * def incompleteCartons = call read('support/pack-in-cartons.feature') { shipmentId: '#(incomplete.shipmentId)', cartonCount: 2 }
    * def staged = [{ cartonNo: '#(completeCartons.cartons[0].cartonNo)', dockDoorId: '#(load.dockDoorId)' }, { cartonNo: '#(completeCartons.cartons[1].cartonNo)', dockDoorId: '#(load.dockDoorId)' }, { cartonNo: '#(incompleteCartons.cartons[0].cartonNo)', dockDoorId: '#(load.dockDoorId)' }]
    * call read('support/stage-carton.feature') staged

    # 少一箱的單，到了的那一箱也不能先上車。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'loaded-cartons'
    And request { cartonNo: '#(incompleteCartons.cartons[0].cartonNo)' }
    When method post
    Then status 200
    And match response contains { loaded: false, cartonsLoaded: 0, cartonCount: 2 }
    And match response.problems == '#[1]'
    And match response.problems[0] contains { type: 'CARTONS_NOT_AT_DOOR', expected: 2, actual: 1 }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', nextLoad.loadId, 'loaded-cartons'
    And request { cartonNo: '#(completeCartons.cartons[0].cartonNo)' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_LOADING_CARTON_NOT_ON_LOAD'

    * def loaded = completeCartons.cartons.map(x => ({ loadId: load.loadId, cartonNo: x.cartonNo }))
    * call read('support/load-carton.feature') loaded
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'close'
    When method post
    Then status 200
    And match response.completed == false
    And match response.shipments[*].shipmentId == ['#(incomplete.shipmentId)']
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover-manifest'
    When method get
    Then status 409
    And match response.code == 'OUTBOUND_LOADING_MANIFEST_NOT_READY'

    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request { shipmentId: '#(incomplete.shipmentId)', reason: '少一箱，等下一班' }
    When method post
    Then status 200
    * call read('support/add-to-load.feature') { loadId: '#(nextLoad.loadId)', shipmentId: '#(incomplete.shipmentId)' }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'close'
    When method post
    Then status 200
    And match response == { completed: true, shipments: [] }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'loaded-cartons'
    And request { cartonNo: '#(completeCartons.cartons[0].cartonNo)' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_LOAD_LOADING_CLOSED'

    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover-manifest'
    When method get
    Then status 200
    And match response contains { cartonCount: 2, handedOverAt: null, receiverName: null }
    And match response.shipments == '#[1]'
    And match response.shipments[0].externalOrderNo == complete.externalOrderNo
    And match response.shipments[0].cartons[*].cartonNo contains only ['#(completeCartons.cartons[0].cartonNo)', '#(completeCartons.cartons[1].cartonNo)']

    # 還沒確認交接，庫存仍然在手，只是保留給這兩張單。
    * call read('support/assert-stock-balance.feature') { onHand: 10, reserved: 4, available: 6 }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover'
    And request { receiverName: '王司機' }
    When method post
    Then status 200
    And match response == { completed: true, shipments: [] }
    Given url fulfillmentUrl
    And path 'demo', 'orders', complete.orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED'
    When method get
    Then status 200
    And match response.shipments[0].status == 'HANDED_OVER_TO_CARRIER'
    And match response.shipments[0].load contains { loadId: '#(load.loadId)', status: 'HANDED_OVER', dockDoorCode: '#(load.dockDoorCode)', handedOverAt: '#string', receiverName: '王司機' }
    * call read('support/assert-stock-balance.feature') { onHand: 8, reserved: 2, available: 6 }

    # 重送同一個確認，結果相同。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover'
    And request { receiverName: '王司機' }
    When method post
    Then status 200
    And match response == { completed: true, shipments: [] }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'records'
    When method get
    Then status 200
    And match response[*].type == ['HANDED_OVER', 'LOADING_CLOSED', 'SHIPMENT_REMOVED', 'SHIPMENT_ADDED', 'SHIPMENT_ADDED', 'OPENED']
    And match response[0].receiverName == '王司機'
    * assert (response[0].userId != null) == signedIn
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    And match response[*].loadId !contains load.loadId
    * def waiting = response.filter(x => x.loadId == nextLoad.loadId)[0].shipments
    And match waiting[*].shipmentId == ['#(incomplete.shipmentId)']

    # 訂單取消後保留的數量回來，在手的數量不變；重送的交接沒有多扣。
    * call read('support/cancel-picked-order.feature') { orderId: '#(incomplete.orderId)' }
    * call read('support/assert-stock-balance.feature') { onHand: 8, reserved: 0, available: 8 }

  # case-id: LOAD-004
  Scenario: 上車後才取消的單，確認交接時整班車擋下；移出後其他單照常交接
    * def load = call read('support/open-load.feature')
    * def kept = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 1 }
    * def cancelled = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 1 }
    * call read('support/add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(kept.shipmentId)' }
    * call read('support/add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(cancelled.shipmentId)' }
    * def keptCarton = call read('support/pack-in-cartons.feature') { shipmentId: '#(kept.shipmentId)', cartonCount: 1 }
    * def cancelledCarton = call read('support/pack-in-cartons.feature') { shipmentId: '#(cancelled.shipmentId)', cartonCount: 1 }
    * def cartons = [{ cartonNo: '#(keptCarton.cartons[0].cartonNo)', dockDoorId: '#(load.dockDoorId)', loadId: '#(load.loadId)' }, { cartonNo: '#(cancelledCarton.cartons[0].cartonNo)', dockDoorId: '#(load.dockDoorId)', loadId: '#(load.loadId)' }]
    * call read('support/stage-carton.feature') cartons
    * call read('support/load-carton.feature') cartons
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'close'
    When method post
    Then status 200
    And match response.completed == true
    * call read('support/cancel-picked-order.feature') { orderId: '#(cancelled.orderId)' }

    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover'
    And request { receiverName: null }
    When method post
    Then status 200
    And match response.completed == false
    And match response.shipments == '#[1]'
    And match response.shipments[0] contains { shipmentId: '#(cancelled.shipmentId)', externalOrderNo: '#(cancelled.externalOrderNo)' }
    And match response.shipments[0].problems[*].type == ['CANCELLED']

    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request { shipmentId: '#(cancelled.shipmentId)', reason: '訂單取消，箱子已搬下車' }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'cartons', cancelledCarton.cartons[0].cartonId, 'records'
    When method get
    Then status 200
    * def moves = response.filter(x => x.type == 'LOADED' || x.type == 'UNLOADED')
    And match moves[*].type == ['LOADED', 'UNLOADED']
    And match moves[1].reason == '訂單取消，箱子已搬下車'

    # 物流商的車可以不記司機。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover'
    And request { receiverName: null }
    When method post
    Then status 200
    And match response.completed == true
    Given url fulfillmentUrl
    And path 'demo', 'orders', kept.orderId, 'fulfillment'
    And retry until response.order.status == 'FULFILLED'
    When method get
    Then status 200
    * call read('support/assert-stock-balance.feature') { onHand: 7, reserved: 0, available: 7 }

  # case-id: LOAD-005
  Scenario: 沒有用到的班車可以取消，要寫原因，排好的單回到還沒排班車
    * def load = call read('support/open-load.feature')
    * def planned = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 1 }
    * call read('support/add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(planned.shipmentId)' }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'cancellation'
    And request { reason: ' ' }
    When method post
    Then status 400
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'cancellation'
    And request { reason: '司機沒來' }
    When method post
    Then status 200
    And match response == { loadId: '#(load.loadId)', changed: true }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    And match response[*].loadId !contains load.loadId
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    When method get
    Then status 200
    And match response.filter(x => x.shipmentId == planned.shipmentId)[0].loadId == null
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'records'
    When method get
    Then status 200
    And match response[*].type == ['CANCELLED', 'SHIPMENT_REMOVED', 'SHIPMENT_ADDED', 'OPENED']
    And match response[0].reason == '司機沒來'
    * call read('support/cancel-picked-order.feature') { orderId: '#(planned.orderId)' }
