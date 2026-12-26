@ignore
Feature: 建立預告 100 件的入庫單

  Scenario:
    * def inboundOrderId = newId()
    Given url inboundUrl
    And path 'inbound-orders'
    And request { inboundOrderId: '#(inboundOrderId)', ownerId: '#(ownerId)', facilityId: '#(facilityId)', externalOrderNo: '#("KARATE-INB-" + inboundOrderId)', expectedArrivalDate: '#(expectedArrivalDate)', lines: [{ skuCode: '#(sku)', expectedQuantity: 100 }] }
    When method post
    Then status 200
    And match response.status == 'AWAITING_ARRIVAL'
