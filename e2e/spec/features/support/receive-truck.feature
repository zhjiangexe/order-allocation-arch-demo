@ignore
Feature: 一車到倉並完成驗收

  Scenario:
    * def arrivalId = newId()
    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals'
    And request { arrivalId: '#(arrivalId)' }
    When method post
    Then status 200
    And match response.overdue == false

    Given url inboundUrl
    And path 'inbound-orders', inboundOrderId, 'arrivals', arrivalId, 'inspection'
    And request { lines: [{ skuCode: '#(sku)', acceptedQuantity: '#(accepted)', damagedQuantity: '#(damaged)' }], moreExpected: '#(moreExpected)' }
    When method post
    Then status 200
