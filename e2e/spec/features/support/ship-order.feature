@ignore
Feature: 由倉庫人員把一張已保留庫存的訂單從放行做到確認交接
  呼叫時寫成 `* def shipped = call read(...)`；直接 `* call` 會讓這裡的 facilityId、orderId 蓋掉呼叫端的值。

  Scenario:
    * def buildCartonLines = read('build-carton-lines.js')
    # 沒有人放行之前，出貨單一直停在 CREATED。
    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.shipments.length == 1 && response.shipments[0].status == 'CREATED' && response.stockOperation.operation.state == 'RESERVED'
    When method get
    Then status 200
    * def shipmentId = response.shipments[0].shipmentId
    * def cartonLines = buildCartonLines(response.shipments[0].lines)

    * call read('pick-shipment.feature') { shipmentId: '#(shipmentId)' }
    * def load = call read('open-load.feature')
    * call read('add-to-load.feature') { loadId: '#(load.loadId)', shipmentId: '#(shipmentId)' }

    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'start'
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: 1, lines: '#(cartonLines)', weightGrams: 800 }
    When method post
    Then status 200
    And match response.problems == []
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response contains { status: 'COMPLETED', shipmentStatus: 'PACKED' }
    * def cartonNo = response.cartons[0].cartonNo

    * call read('stage-carton.feature') { cartonNo: '#(cartonNo)', dockDoorId: '#(load.dockDoorId)' }
    * call read('load-carton.feature') { loadId: '#(load.loadId)', cartonNo: '#(cartonNo)' }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'close'
    When method post
    Then status 200
    And match response == { completed: true, shipments: [] }
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', load.loadId, 'handover'
    And request { receiverName: '測試司機' }
    When method post
    Then status 200
    And match response == { completed: true, shipments: [] }
