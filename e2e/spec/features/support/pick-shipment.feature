@ignore
Feature: 把一張待放行的出貨單放行，並由情境整張揀完

  Scenario:
    # 調到最前面，按開始時領到的就是這一張。
    Given url outboundUrl
    And path 'shipments', shipmentId, 'expedite'
    And request { reason: '測試情境' }
    When method post
    Then status 200
    * def waveId = newId()
    Given url outboundUrl
    And path 'waves'
    And request { waveId: '#(waveId)', facilityId: '#(facilityId)', shipmentIds: ['#(shipmentId)'] }
    When method post
    Then status 200
    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.filter(x => x.shipmentId == shipmentId && x.status == 'RELEASED' && x.pickingWorkReady).length == 1
    When method get
    Then status 200

    Given url outboundUrl
    And path 'picking-works', 'start'
    And request { facilityId: '#(facilityId)' }
    When method post
    Then status 200
    And match response.work.shipmentId == shipmentId
    * def confirmations = response.work.pickTasks.map(x => ({ pickTaskId: x.pickTaskId, body: { scannedLocationId: x.sourceLocationId, scannedSkuCode: x.skuCode, quantity: x.requestedQuantity, expiryConfirmed: true, confirmedExpiryDate: x.expiryDate } }))
    * call read('confirm-pick.feature') confirmations

    Given url outboundUrl
    And path 'shipments'
    And param facilityId = facilityId
    And retry until response.filter(x => x.shipmentId == shipmentId && x.status == 'PICKED').length == 1
    When method get
    Then status 200
