@ignore
Feature: 把一張待放行的出貨單放行，並由情境整張揀完

  Scenario:
    * def started = call read('start-picking.feature') { shipmentId: '#(shipmentId)' }
    * def confirmations = started.work.pickTasks.map(x => ({ pickTaskId: x.pickTaskId, body: { scannedLocationId: x.sourceLocationId, scannedSkuCode: x.skuCode, quantity: x.requestedQuantity, expiryConfirmed: true, confirmedExpiryDate: x.expiryDate } }))
    * call read('confirm-pick.feature') confirmations

    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.filter(x => x.shipmentId == shipmentId && x.status == 'PICKED').length == 1
    When method get
    Then status 200
