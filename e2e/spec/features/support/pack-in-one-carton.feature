@ignore
Feature: 把一張揀完的出貨單裝成一箱並完成包裝

  Scenario:
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'start'
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: 1, lines: [{ skuCode: '#(sku)', quantity: '#(quantity)' }], weightGrams: 800 }
    When method post
    Then status 200
    And match response.problems == []
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response contains { status: 'COMPLETED', shipmentStatus: '#(shipmentStatus)' }
