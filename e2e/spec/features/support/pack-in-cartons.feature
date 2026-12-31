@ignore
Feature: 把一張揀完的出貨單每件裝一箱並完成包裝，回傳箱號

  Scenario:
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'start'
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'cartons'
    And request { requestId: '#(newId())', cartonCount: '#(cartonCount)', lines: [{ skuCode: '#(sku)', quantity: 1 }], weightGrams: 800 }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments', shipmentId, 'packing', 'complete'
    When method post
    Then status 200
    And match response contains { status: 'COMPLETED', shipmentStatus: 'PACKED' }
    * def cartons = response.cartons
