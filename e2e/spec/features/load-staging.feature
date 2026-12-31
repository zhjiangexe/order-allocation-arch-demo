# 業務規格：e2e/biz-bdd/features/load-staging.feature
@staging
Feature: 兩種模式的班車與集貨掃描
  同一份情境在 Events 與 Temporal 各跑一次，結果必須相同。
  runner 以關閉倉庫模擬的設定啟動，由情境放行、揀貨、包裝與集貨。

  Background:
    * configure retry = { count: 90, interval: 1000 }
    # 兩種模式共用資料庫，使用各自的 SKU，避免互相影響庫存。
    * def sku = orchestrationMode == 'temporal' ? 'E2E-TMP-LOAD' : 'E2E-EVT-LOAD'

  # case-id: LOAD-001
  Scenario: 箱子只能放到班車現在的門口；整張單的箱子都到了才算已集貨
    * def load = call read('support/open-load.feature')
    * def otherDoor = call read('support/open-load.feature')
    # 重送同一班車不會再開一班。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    And request { loadId: '#(load.loadId)', deliveryMethod: 'CARRIER', carrierId: '#(carrierId)', dockDoorId: '#(load.dockDoorId)', plannedDepartureAt: '2099-01-01T10:00:00Z' }
    When method post
    Then status 200
    And match response.changed == false

    * def placed = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 2 }
    * def packed = call read('support/pack-in-cartons.feature') { shipmentId: '#(placed.shipmentId)', cartonCount: 2 }
    * def first = packed.cartons[0]
    * def second = packed.cartons[1]
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', first.cartonNo, 'staging'
    When method get
    Then status 409
    And match response.code == 'OUTBOUND_STAGING_SHIPMENT_NOT_ON_LOAD'

    # 自己的車不能載指定物流商的單。
    * def ownFleetLoadId = newId()
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    And request { loadId: '#(ownFleetLoadId)', deliveryMethod: 'OWN_FLEET', dockDoorId: '#(load.dockDoorId)', plannedDepartureAt: '2099-01-01T10:00:00Z' }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', ownFleetLoadId, 'shipments'
    And request { shipmentIds: ['#(placed.shipmentId)'] }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_LOAD_DELIVERY_MISMATCH'
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipments'
    And request { shipmentIds: ['#(placed.shipmentId)'] }
    When method post
    Then status 200
    And match response == { addedShipmentIds: ['#(placed.shipmentId)'], skippedShipmentIds: [] }

    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', first.cartonNo, 'staging'
    And request { scannedDockDoorId: '#(otherDoor.dockDoorId)' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_STAGING_WRONG_DOCK_DOOR'
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', first.cartonNo, 'staging'
    And request { scannedDockDoorId: '#(load.dockDoorId)' }
    When method post
    Then status 200
    And match response contains { cartonsAtDoor: 1, cartonCount: 2, allAtDoor: false }

    # 換門口要寫原因；換了之後，後面的箱子只能放到新的門口。
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId
    And request { dockDoorId: '#(otherDoor.dockDoorId)', plannedDepartureAt: '2099-01-01T10:00:00Z', reason: ' ' }
    When method put
    Then status 400
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId
    And request { dockDoorId: '#(otherDoor.dockDoorId)', plannedDepartureAt: '2099-01-01T10:00:00Z', reason: '鐵捲門故障' }
    When method put
    Then status 200
    And match response.changed == true
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', second.cartonNo, 'staging'
    And request { scannedDockDoorId: '#(load.dockDoorId)' }
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_STAGING_WRONG_DOCK_DOOR'
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', second.cartonNo, 'staging'
    And request { scannedDockDoorId: '#(otherDoor.dockDoorId)' }
    When method post
    Then status 200
    And match response contains { cartonsAtDoor: 1, allAtDoor: false }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    * def shipment = response.filter(x => x.loadId == load.loadId)[0].shipments[0]
    And match shipment contains { shipmentId: '#(placed.shipmentId)', status: 'PACKED', progress: 'NOT_AT_DOOR', cartonCount: 2, cartonsAtDoor: 1 }
    And match shipment.occupiedDockDoorCodes contains only ['#(load.dockDoorCode)', '#(otherDoor.dockDoorCode)']

    # 把留在舊門口的那一箱搬過去，整張單才到齊。
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', first.cartonNo, 'staging'
    And request { scannedDockDoorId: '#(otherDoor.dockDoorId)' }
    When method post
    Then status 200
    And match response contains { cartonsAtDoor: 2, allAtDoor: true }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    And match response.filter(x => x.loadId == load.loadId)[0].shipments[0] contains { status: 'STAGED', progress: 'AT_DOOR', cartonsAtDoor: 2 }

    Given url outboundUrl
    And path 'cartons', first.cartonId, 'records'
    When method get
    Then status 200
    * def moves = response.filter(x => x.type == 'STAGED')
    And match moves == '#[2]'
    And match moves[0] contains { dockDoorCodeBefore: null, dockDoorCode: '#(load.dockDoorCode)' }
    And match moves[1] contains { dockDoorCodeBefore: '#(load.dockDoorCode)', dockDoorCode: '#(otherDoor.dockDoorCode)' }
    * assert (moves[0].userId != null) == signedIn
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'records'
    When method get
    Then status 200
    And match response[*].type == ['CHANGED', 'SHIPMENT_ADDED', 'OPENED']
    And match response[0] contains { dockDoorCodeBefore: '#(load.dockDoorCode)', dockDoorCode: '#(otherDoor.dockDoorCode)', reason: '鐵捲門故障' }
    And match response[1].externalOrderNo == placed.externalOrderNo
    Given url fulfillmentUrl
    And path 'orders', placed.orderId, 'records'
    And retry until response.filter(x => x.source == 'SHIPMENT' && x.type == 'STAGED').length == 1
    When method get
    Then status 200
    * assert (response.filter(x => x.source == 'SHIPMENT' && x.type == 'STAGED')[0].userId != null) == signedIn
    * call read('support/cancel-order.feature') { orderId: '#(placed.orderId)' }

  # case-id: LOAD-002
  Scenario: 排錯的單可以移出班車；已經有箱子到門口的不行，除非訂單取消
    * def load = call read('support/open-load.feature')
    * def stays = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 1 }
    * def misplaced = call read('support/place-order-and-pick.feature') { sku: '#(sku)', quantity: 1 }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipments'
    And request { shipmentIds: ['#(stays.shipmentId)', '#(misplaced.shipmentId)'] }
    When method post
    Then status 200
    And match response.addedShipmentIds == '#[2]'

    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request { shipmentId: '#(misplaced.shipmentId)', reason: '' }
    When method post
    Then status 400
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request { shipmentId: '#(misplaced.shipmentId)', reason: '排錯車' }
    When method post
    Then status 200

    * def packed = call read('support/pack-in-cartons.feature') { shipmentId: '#(stays.shipmentId)', cartonCount: 1 }
    Given url outboundUrl
    And path 'facilities', facilityId, 'cartons', packed.cartons[0].cartonNo, 'staging'
    And request { scannedDockDoorId: '#(load.dockDoorId)' }
    When method post
    Then status 200
    And match response.allAtDoor == true
    * def removal = { shipmentId: '#(stays.shipmentId)', reason: '箱子已經拿走' }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request removal
    When method post
    Then status 409
    And match response.code == 'OUTBOUND_LOAD_SHIPMENT_HAS_STAGED_CARTONS'

    # 訂單取消後，箱子還在門口的單留在班車上提醒現場，拿走後才移出。
    * call read('support/cancel-order.feature') { orderId: '#(stays.orderId)' }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    * def remaining = response.filter(x => x.loadId == load.loadId)[0].shipments
    And match remaining == '#[1]'
    And match remaining[0] contains { shipmentId: '#(stays.shipmentId)', progress: 'CANCELLED', occupiedDockDoorCodes: ['#(load.dockDoorCode)'] }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'shipment-removals'
    And request removal
    When method post
    Then status 200
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads'
    When method get
    Then status 200
    And match response.filter(x => x.loadId == load.loadId)[0].shipments == []
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'records'
    When method get
    Then status 200
    And match response[*].type == ['SHIPMENT_REMOVED', 'SHIPMENT_REMOVED', 'SHIPMENT_ADDED', 'SHIPMENT_ADDED', 'OPENED']
    And match response[1] contains { externalOrderNo: '#(misplaced.externalOrderNo)', reason: '排錯車' }
    * call read('support/cancel-order.feature') { orderId: '#(misplaced.orderId)' }
