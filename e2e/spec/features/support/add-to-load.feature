@ignore
Feature: 把一張出貨單排進班車

  Scenario:
    Given url outboundUrl
    And path 'facilities', facilityId, 'outbound-loads', loadId, 'shipments'
    And request { shipmentIds: ['#(shipmentId)'] }
    When method post
    Then status 200
    And match response == { addedShipmentIds: ['#(shipmentId)'], skippedShipmentIds: [] }
