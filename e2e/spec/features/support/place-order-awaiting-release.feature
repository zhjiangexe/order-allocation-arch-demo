@ignore
Feature: 下一張訂單並等到它的出貨單待放行

  Scenario:
    * def buildOrderRequest = read('build-order-request.js')
    * def order = buildOrderRequest({ ownerId: ownerId, facilityId: facilityId, externalOrderNo: 'KARATE-DISPATCH-' + newId(), lines: [{ skuCode: sku, quantity: quantity }] })
    Given url orderingUrl
    And path 'orders'
    And request order
    When method post
    Then status 200
    * def orderId = response.orderId
    * def externalOrderNo = order.externalOrderNo

    Given url fulfillmentUrl
    And path 'demo', 'orders', orderId, 'fulfillment'
    And retry until response.shipments.length == 1 && response.shipments[0].status == 'CREATED' && response.stockOperation.operation.state == 'RESERVED'
    When method get
    Then status 200
    * def shipmentId = response.shipments[0].shipmentId
